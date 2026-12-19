package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Theme;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.TabList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Commission tracker (from the tab list's "Commissions" section) plus Dwarven Mines waypoints:
 * the area each active commission needs, the Emissaries to claim at, and Glacite gemstone spots.
 */
public final class Commissions {
	/** "Mithril Miner: 45%", "Goblin Slayer: DONE", "Ice Walker Slayer: 3/10". */
	private static final Pattern LINE = Pattern.compile("^(.+?):\\s*(DONE|[\\d.]+%|\\d+/\\d+)$");
	/**
	 * Hypixel's message when you finish one: "MITHRIL MINER Commission Complete! Visit the King to claim your
	 * rewards!" (name first). The older "COMMISSION COMPLETE!" wording is accepted too.
	 */
	private static final Pattern COMPLETE = Pattern.compile("(?i)^\\s*(?:(.+?) )?commission complete!(?: visit the king.*)?$");

	public record Commission(String name, String progress, double fraction, boolean done) {}

	private record Spot(String name, BlockPos pos, int color) {}

	/**
	 * Dwarven Mines commission areas, keyed by the (lower-case) text a commission name contains. Several keys can
	 * point at one spot ("Goblin Slayer" and "Goblin Burrows" both mean the Burrows).
	 */
	private static final Map<String, Spot> AREAS = new HashMap<>();
	/** Each area once, in the order added, for drawing. */
	private static final List<Spot> AREA_SPOTS = new ArrayList<>();
	private static final List<Spot> EMISSARIES = new ArrayList<>();
	private static final List<Spot> GEMSTONES = new ArrayList<>();

	static {
		// "[Area] Mithril" / "[Area] Titanium" commissions.
		area("Lava Springs", 60, 197, -15);
		area("Cliffside Veins", 40, 128, 40);
		area("Rampart's Quarry", -100, 150, -20);
		// Treasure Hoarders only spawn in the Upper Mines.
		area("Upper Mines", -130, 174, -50, "treasure hoarder");
		area("Royal Mines", 130, 154, 30);
		// Slayer commissions with a fixed spawn area. Glacite Walkers live by the Great Ice Wall ("Ice Walker" is
		// the commission's old name); Goblin Slayer means the Goblin Burrows.
		area("Great Ice Wall", 0, 128, 150, "glacite walker", "ice walker");
		area("Goblin Burrows", -138, 143, 150, "goblin slayer");

		emissary("Emissary · Lava Springs", 58, 198, -8);
		emissary("Emissary · Cliffside Veins", 42, 134, 22);
		emissary("Emissary · Rampart's Quarry", -72, 153, -10);
		emissary("Emissary · Upper Mines", -132, 174, -50);
		emissary("Emissary · Royal Mines", 171, 150, 31);
		// Two emissaries stand in the Dwarven Village: one on the west side, one on the east side.
		emissary("Emissary · Dwarven Village (west)", -37, 200, -131);
		emissary("Emissary · Dwarven Village (east)", 89, 198, -92);
		// Lissandra, at the Dwarven Base Camp by the Glacite Tunnels.
		emissary("Emissary · Dwarven Base Camp", 2, 121, 237);

		gem("Aquamarine", 0x3E8EDE, new int[][]{{20, 136, 370}, {-14, 132, 386}, {6, 137, 411}, {50, 117, 302}});
		gem("Onyx", 0x9A9A9A, new int[][]{{4, 127, 307}, {-3, 139, 434}, {77, 118, 411}, {-68, 130, 404}});
		gem("Peridot", 0x55AA33, new int[][]{{66, 144, 284}, {94, 154, 284}, {-62, 147, 303}, {-77, 119, 283},
				{87, 122, 394}, {-73, 122, 456}});
		gem("Citrine", 0xE6C229, new int[][]{{-86, 143, 261}, {74, 150, 327}, {63, 137, 343}, {38, 119, 386},
				{55, 150, 400}, {-45, 127, 415}, {-60, 144, 424}, {-54, 132, 410}});
		GEMSTONES.add(new Spot("Base Camp", new BlockPos(-7, 126, 229), 0xFFFFFF));
	}

	/** An area waypoint, matched by its own name plus any extra commission-name keys. */
	private static void area(String name, int x, int y, int z, String... alsoMatches) {
		Spot spot = new Spot(name, new BlockPos(x, y, z), 0xFFAA00);
		AREA_SPOTS.add(spot);
		AREAS.put(name.toLowerCase(Locale.ROOT), spot);
		for (String key : alsoMatches) AREAS.put(key, spot);
	}

	private static void emissary(String name, int x, int y, int z) {
		EMISSARIES.add(new Spot(name, new BlockPos(x, y, z), 0x55FF55));
	}

	private static void gem(String name, int color, int[][] spots) {
		for (int[] s : spots) GEMSTONES.add(new Spot(name, new BlockPos(s[0], s[1], s[2]), color));
	}

	private static List<Commission> current = List.of();
	private static final Map<String, Boolean> lastDone = new HashMap<>();
	private static int completedThisSession;
	private static int tick;
	/** Commission name (lower case) -> when its completion was counted, so chat + tab never count it twice. */
	private static final Map<String, Long> countedAt = new HashMap<>();
	/** Updates in a row where a mining island's tab list had no Commissions section. */
	private static int missingReads;
	private static final java.util.Set<String> MINING_AREAS = java.util.Set.of(
			"dwarven mines", "crystal hollows", "mineshaft", "glacite mineshafts", "glacite tunnels");

	/** Exact "current/required" read from the Commissions menu, by commission name. */
	private record Exact(int current, int required, long at) {}
	private static final Map<String, Exact> exact = new HashMap<>();

	private static final Pattern COUNT = Pattern.compile("([\\d,]+)\\s*/\\s*([\\d,]+)");
	private static final Pattern REQUIREMENT = Pattern.compile(
			"(?i)\\b(?:mine|kill|slay|collect|punch|loot|find|defeat|obtain|gain|earn|break|catch|complete|open|give)\\s+(?:a total of\\s+)?([\\d,]+)\\b");

	private Commissions() {}

	public static void init() {
		HudManager.add(new Hud());
		ChatBus.onChat((message, plain) -> {
			String name = completedName(plain);
			if (name != null) onCompleted(name, true);
		});
		// Learn exact amounts whenever the Commissions menu is open (Emissary or /hotm → Commissions).
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			if (!screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("commission")) return;
			ScreenEvents.afterTick(screen).register(s -> learnFromMenu(container));
		});
	}

	/** Reads every item in the Commissions menu for "Mine 350 ..." and "157/350" style numbers. */
	private static void learnFromMenu(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		boolean changed = false;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			List<String> lines = new ArrayList<>();
			lines.add(SkyblockItems.name(stack));
			lines.addAll(SkyblockItems.lore(stack));
			changed |= learn(lines, current.stream().map(Commission::name).toList());
		}
		if (changed) SkyToolsConfig.save();
	}

	/**
	 * Finds which known commission an item's text is about, and the amount it needs (and has, if shown).
	 * Returns true if a new requirement was learned. Public for the self-test.
	 */
	public static boolean learn(List<String> itemText, List<String> knownNames) {
		String joined = String.join("\n", itemText);
		String name = null;
		for (String n : knownNames) {
			if (joined.toLowerCase(Locale.ROOT).contains(n.toLowerCase(Locale.ROOT))) {
				if (name == null || n.length() > name.length()) name = n; // most specific match
			}
		}
		if (name == null) return false;
		Integer required = null;
		Matcher m = COUNT.matcher(joined);
		if (m.find()) {
			int cur = parseInt(m.group(1));
			int req = parseInt(m.group(2));
			if (req > 0 && cur <= req) {
				required = req;
				exact.put(name, new Exact(cur, req, System.currentTimeMillis()));
			}
		}
		if (required == null && (m = REQUIREMENT.matcher(joined)).find()) required = parseInt(m.group(1));
		if (required == null || required <= 0) return false;
		Integer before = SkyToolsConfig.get().mining.commissionRequirements.put(name, required);
		return !required.equals(before);
	}

	private static int parseInt(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** How many a commission needs, if SB-Rat has seen it in the Commissions menu. */
	public static Integer requirementFor(String name) {
		return SkyToolsConfig.get().mining.commissionRequirements.get(name);
	}

	/**
	 * How a commission's progress is shown: "DONE", "45%", or — with the count setting on and the amount
	 * known — "157/350". Public for the self-test.
	 */
	public static String display(Commission c) {
		if (c.done()) return "DONE";
		if (SkyToolsConfig.get().mining.commissionAsCount) {
			if (c.progress().contains("/")) return c.progress();
			Integer req = requirementFor(c.name());
			if (req != null && req > 0) {
				int cur = (int) Math.floor(c.fraction() * req + 1e-6);
				Exact ex = exact.get(c.name());
				// The menu's exact count is better than the tab's rounded percent, while they still agree.
				if (ex != null && ex.required() == req && Math.abs(ex.current() / (double) req - c.fraction()) < 0.015) cur = ex.current();
				return Numbers.full(cur) + "/" + Numbers.full(req);
			}
		}
		if (c.progress().endsWith("%")) return c.progress();
		return Math.round(c.fraction() * 100) + "%";
	}

	public static List<Commission> current() { return current; }
	public static int completedThisSession() { return completedThisSession; }

	/** Parses tab lines (after the "Commissions:" header) into commissions. Public for the self-test. */
	public static List<Commission> parse(List<String> widget) {
		List<Commission> out = new ArrayList<>();
		for (int i = 1; i < widget.size(); i++) {
			Matcher m = LINE.matcher(widget.get(i).trim());
			if (!m.find()) continue;
			String name = m.group(1).trim();
			String prog = m.group(2);
			boolean done = prog.equals("DONE");
			double frac;
			if (done) frac = 1;
			else if (prog.endsWith("%")) frac = Double.parseDouble(prog.substring(0, prog.length() - 1)) / 100.0;
			else {
				String[] p = prog.replace(",", "").split("/");
				frac = Double.parseDouble(p[0]) / Math.max(1, Double.parseDouble(p[1]));
			}
			if (frac >= 1) done = true; // "100%" is done even before Hypixel switches it to DONE
			out.add(new Commission(name, prog, Math.max(0, Math.min(1, frac)), done));
		}
		return List.copyOf(out);
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !SkyblockState.inSkyblock()) return;
		if (++tick % 10 == 0) update();
	}

	/**
	 * The commission a chat line says you just finished ("" if the line doesn't name it), or null if the
	 * line isn't a completion. Player chat never counts. Public for the self-test.
	 */
	public static String completedName(String plain) {
		if (plain.contains(": ")) return null; // someone typing it in chat
		Matcher m = COMPLETE.matcher(plain.trim());
		if (!m.matches()) return null;
		return m.group(1) == null ? "" : m.group(1).trim();
	}

	/**
	 * A commission was finished — seen in chat (instantly) or as DONE in the tab list (a few seconds later).
	 * Counted once either way, and marked DONE right away so the box and waypoints update immediately.
	 */
	static void onCompleted(String chatOrTabName, boolean fromChat) {
		long now = System.currentTimeMillis();
		Commission match = null;
		for (Commission c : current) {
			if (!chatOrTabName.isEmpty() && c.name().equalsIgnoreCase(chatOrTabName)) match = c;
		}
		// Chat without a recognisable name: the one closest to finishing is the one that just completed.
		if (match == null && fromChat) {
			for (Commission c : current) if (!c.done() && (match == null || c.fraction() > match.fraction())) match = c;
		}
		String key = (match != null ? match.name() : chatOrTabName).toLowerCase(Locale.ROOT);
		Long last = countedAt.get(key);
		if (last != null && now - last < 60_000) return; // already counted from the other source
		countedAt.put(key, now);
		completedThisSession++;
		if (match != null) {
			String doneName = match.name();
			List<Commission> updated = new ArrayList<>();
			for (Commission c : current) {
				updated.add(c.name().equals(doneName) ? new Commission(c.name(), "DONE", 1, true) : c);
			}
			current = List.copyOf(updated);
			lastDone.put(doneName, true);
		}
		if (SkyToolsConfig.get().mining.commissionDoneAlert) {
			String shown = match != null ? match.name() : chatOrTabName.isEmpty() ? "Commission" : chatOrTabName;
			Notify.title(Component.literal("Commission done!").withStyle(ChatFormatting.GREEN),
					Component.literal(shown + " · claim it at an Emissary").withStyle(ChatFormatting.GRAY), 50);
			Notify.sound(SoundEvents.PLAYER_LEVELUP, 1.6f);
		}
	}

	/** True on islands where commissions exist (and the tab list should show them). */
	static boolean inMiningArea() {
		return SkyblockState.inSkyblock() && MINING_AREAS.contains(SkyblockState.area().toLowerCase(Locale.ROOT));
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (!SkyblockState.inSkyblock() || !SkyToolsConfig.get().misc.waypoints || !SkyblockState.areaIs("Dwarven Mines")) return;
		drawWaypoints(mc);
	}

	private static void update() {
		apply(parse(TabList.widget("Commissions")), inMiningArea());
	}

	/** Takes a fresh read of the tab list's commissions. Public for the self-test. */
	public static void apply(List<Commission> parsed, boolean onMiningIsland) {
		if (parsed.isEmpty()) {
			// A missing section for ~3 s on a mining island means nothing to show: drop the old list instead of
			// showing stale numbers. Elsewhere the list is just kept for when you come back.
			if (onMiningIsland && ++missingReads >= 6) current = List.of();
			return;
		}
		missingReads = 0;
		long now = System.currentTimeMillis();
		boolean firstRead = lastDone.isEmpty();
		List<Commission> merged = new ArrayList<>();
		for (Commission c : parsed) {
			Boolean was = lastDone.get(c.name());
			if (!firstRead && c.done() && Boolean.FALSE.equals(was)) onCompleted(c.name(), false); // counted once, chat or tab
			// Chat already said it's done but the tab list hasn't caught up: keep showing DONE.
			Long counted = countedAt.get(c.name().toLowerCase(Locale.ROOT));
			if (!c.done() && Boolean.TRUE.equals(was) && counted != null && now - counted < 60_000 && c.fraction() >= 0.9) {
				c = new Commission(c.name(), "DONE", 1, true);
			}
			lastDone.put(c.name(), c.done());
			merged.add(c);
		}
		lastDone.keySet().retainAll(merged.stream().map(Commission::name).toList());
		current = List.copyOf(merged);
	}

	/** Self-test only: start from a clean slate. */
	public static void resetForTest() {
		current = List.of();
		lastDone.clear();
		countedAt.clear();
		completedThisSession = 0;
		missingReads = 0;
	}

	/** Area markers: red with no commission there, green where an active commission is, gold where the current
	 *  mining event is. The Emissary to claim at is gold too. */
	public static final int IDLE_COLOR = 0xFF5555;
	public static final int ACTIVE_COLOR = 0x55FF55;
	public static final int EVENT_COLOR = 0xFFAA00;
	public static final int EMISSARY_COLOR = EVENT_COLOR;

	/**
	 * Where the current mining event is, from the tab list's event lines ("Event: GOBLIN RAID", "Zone: Rampart's
	 * Quarry"), or "" when there's no event or it doesn't name a zone. Public for the self-test.
	 */
	public static String eventZone(List<String> tab) {
		boolean inEvent = false;
		for (String raw : tab) {
			String l = raw.trim();
			if (l.startsWith("Event: ")) inEvent = true;
			else if (inEvent && l.startsWith("Zone: ")) return l.substring(6).trim();
		}
		return "";
	}

	/** Marker color for an area: gold for the event's zone, then green for an active commission, else red.
	 *  Public for the self-test. */
	public static int areaColor(String area, boolean hasCommission, String eventZone) {
		if (!eventZone.isEmpty() && eventZone.equalsIgnoreCase(area)) return EVENT_COLOR;
		return hasCommission ? ACTIVE_COLOR : IDLE_COLOR;
	}

	/** The Emissary closest to {@code from} (by its known spot). */
	private static Spot closestEmissary(Vec3 from) {
		return EMISSARIES.stream().min(Comparator.comparingDouble(e -> Vec3.atCenterOf(e.pos()).distanceToSqr(from))).orElseThrow();
	}

	/** Name of the Emissary closest to {@code from}. Public for the self-test. */
	public static String closestEmissaryName(Vec3 from) {
		return closestEmissary(from).name();
	}

	/**
	 * Area waypoint label for each area that has an active (not done) commission, by area name. With two active
	 * commissions in one area (say Upper Mines Mithril and Treasure Hoarder Puncher) both are listed. Public for the
	 * self-test.
	 */
	public static Map<String, String> activeAreaLabels(List<Commission> commissions) {
		Map<String, String> out = new java.util.LinkedHashMap<>();
		for (Commission c : commissions) {
			if (c.done()) continue;
			Spot s = areaFor(c.name());
			if (s == null) continue;
			String part = commissions.stream().filter(o -> !o.done() && areaFor(o.name()) == s).count() > 1
					? c.name() + " " + display(c) : display(c);
			out.merge(s.name(), s.name() + " · " + part, (a, b) -> a + ", " + part);
		}
		return out;
	}

	private static void drawWaypoints(Minecraft mc) {
		SkyToolsConfig.Mining cfg = SkyToolsConfig.get().mining;
		boolean anyDone = current.stream().anyMatch(Commission::done);
		// Areas and gemstone patches are only roughly known, so they get a marker, not a block box.
		if (cfg.commissionWaypoints) {
			Map<String, String> labels = activeAreaLabels(current);
			List<String> tab = SkyblockState.tabLines();
			String zone = eventZone(tab);
			String event = PowderTracker.miningEvent(tab);
			for (Spot s : AREA_SPOTS) {
				String label = labels.get(s.name());
				int color = areaColor(s.name(), label != null, zone);
				if (label == null) label = s.name();
				if (color == EVENT_COLOR && !event.isEmpty()) label += " · " + event;
				Waypoints.drawMarker(mc, label, Vec3.atCenterOf(s.pos()), color);
			}
		}
		// Only once a commission is done: the nearest Emissary, in a gold box, so you know where to claim.
		if (cfg.emissaryWaypoints && anyDone && mc.player != null) {
			drawEmissary(mc, closestEmissary(mc.player.position()), EMISSARY_COLOR);
		}
		if (cfg.gemstoneWaypoints) {
			for (Spot s : GEMSTONES) Waypoints.drawMarker(mc, s.name(), Vec3.atCenterOf(s.pos()), s.color());
		}
	}

	/**
	 * An Emissary in a gold box: around the NPC itself when it's loaded nearby (found by its "Emissary ..." name tag,
	 * labelled with its real name), otherwise a two-block box at its known spot.
	 */
	private static void drawEmissary(Minecraft mc, Spot s, int color) {
		if (mc.level != null) {
			AABB search = new AABB(s.pos()).inflate(12);
			List<ArmorStand> tags = mc.level.getEntitiesOfClass(ArmorStand.class, search,
					a -> a.hasCustomName() && Text.strip(a.getCustomName()).contains("Emissary"));
			if (!tags.isEmpty()) {
				Vec3 near = Vec3.atCenterOf(s.pos());
				tags.sort(Comparator.comparingDouble(a -> a.position().distanceToSqr(near)));
				ArmorStand tag = tags.get(0);
				String name = Text.strip(tag.getCustomName()).trim();
				List<LivingEntity> bodies = mc.level.getEntitiesOfClass(LivingEntity.class,
						tag.getBoundingBox().inflate(0.8, 3.0, 0.8), b -> !(b instanceof ArmorStand) && b != mc.player);
				if (!bodies.isEmpty()) {
					bodies.sort(Comparator.comparingDouble(b -> b.position().distanceToSqr(tag.position())));
					Waypoints.drawBox(mc, name, Waypoints.lerpedBox(bodies.get(0)), color, color);
					return;
				}
			}
		}
		Waypoints.drawBox(mc, s.name(), standingBox(s.pos()), color, color);
	}

	/** A one-wide, two-tall box from the block an NPC stands in. */
	private static AABB standingBox(BlockPos feet) {
		return new AABB(feet).expandTowards(0, 1, 0);
	}

	/**
	 * The area a commission is about, from its name ("Lava Springs Mithril" -> Lava Springs, "Goblin Slayer" ->
	 * Goblin Burrows), or null when it can be done anywhere. The longest matching key wins.
	 */
	static Spot areaFor(String commission) {
		String n = commission.toLowerCase(Locale.ROOT);
		// Golden/Diamond Goblins and raid Goblins aren't tied to the Burrows.
		if (n.contains("elusive") || n.contains("raid")) return null;
		String best = null;
		for (String key : AREAS.keySet()) {
			if (n.contains(key) && (best == null || key.length() > best.length())) best = key;
		}
		return best == null ? null : AREAS.get(best);
	}

	/** Name of the area waypoint a commission points at, or null. Public for the self-test. */
	public static String areaNameFor(String commission) {
		Spot s = areaFor(commission);
		return s == null ? null : s.name();
	}

	/** HUD: each commission with a small progress bar, plus how many you've finished this session. */
	static final class Hud extends HudWidget {
		Hud() { super("commissions", "Commissions", 4, 96); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.commissions; }
		@Override public boolean visible() { return inMiningArea() && !current.isEmpty(); }

		/** Top-right corner, above the scoreboard — or under the Crystal Hollows map when that's showing. */
		@Override
		public int[] defaultPosition(int screenW, int screenH, int width, int height) {
			boolean mapAbove = CrystalHollowsMap.inHollows() && SkyToolsConfig.get().mining.crystalHollowsMap
					&& !SkyToolsConfig.get().hudPositions.containsKey("crystal_hollows_map");
			return new int[]{screenW - width - 2, mapAbove ? 2 + 117 + 4 : 2};
		}

		@Override
		public List<Component> lines() {
			return build(current, completedThisSession);
		}

		@Override
		public List<Component> exampleLines() {
			return build(List.of(new Commission("Mithril Miner", "45%", 0.45, false),
					new Commission("Goblin Slayer", "DONE", 1, true),
					new Commission("Royal Mines Titanium", "3/10", 0.3, false)), 7);
		}

		private static List<Component> build(List<Commission> list, int done) {
			List<Component> out = new ArrayList<>();
			out.add(Component.literal("Commissions").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
					.append(Component.literal("  " + done + " this session").withStyle(ChatFormatting.DARK_GRAY)));
			for (Commission c : list) {
				ChatFormatting color = c.done() ? ChatFormatting.GREEN : c.fraction() >= 0.5 ? ChatFormatting.YELLOW : ChatFormatting.RED;
				out.add(Component.literal(c.name() + " ").withStyle(ChatFormatting.WHITE)
						.append(Component.literal(display(c)).withStyle(color)));
			}
			return out;
		}

		@Override
		public int height(Font font, List<Component> lines) {
			return lines.size() * (font.lineHeight + 3) + 3;
		}

		@Override
		public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
			int w = width(font, lines);
			int h = height(font, lines);
			if (HudManager.backgrounds()) {
				Theme.hudBox(g, x, y, w, h);
				Theme.hudHeader(g, x, y, w, font.lineHeight + 3);
			}
			List<Commission> list = current;
			int ty = y + 3;
			for (int i = 0; i < lines.size(); i++) {
				g.text(font, lines.get(i), x + 4, ty, 0xFFFFFFFF, true);
				if (i > 0) {
					double f = i - 1 < list.size() ? list.get(i - 1).fraction() : 0.5;
					int barW = w - 8;
					int by = ty + font.lineHeight;
					g.fill(x + 4, by, x + 4 + barW, by + 1, 0x40FFFFFF);
					int col = f >= 1 ? Theme.GOOD : f >= 0.5 ? Theme.WARN : Theme.BAD;
					g.fill(x + 4, by, x + 4 + (int) Math.round(barW * f), by + 1, col);
				}
				ty += font.lineHeight + 3;
			}
		}
	}
}
