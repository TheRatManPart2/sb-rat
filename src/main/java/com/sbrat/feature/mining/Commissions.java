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

import com.sbrat.util.Text;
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
	private static final Pattern COMPLETE = Pattern.compile("(?i)^\\s*COMMISSION COMPLETE!");

	public record Commission(String name, String progress, double fraction, boolean done) {}

	private record Spot(String name, BlockPos pos, int color) {}

	// Dwarven Mines commission areas.
	private static final Map<String, Spot> AREAS = new HashMap<>();
	private static final List<Spot> EMISSARIES = new ArrayList<>();
	private static final List<Spot> GEMSTONES = new ArrayList<>();

	static {
		area("Lava Springs", 60, 197, -15);
		area("Cliffside Veins", 40, 128, 40);
		area("Rampart's Quarry", -100, 150, -20);
		area("Upper Mines", -130, 174, -50);
		area("Royal Mines", 130, 154, 30);
		area("Glacite Walker", 0, 128, 150);

		emissary("Emissary · Lava Springs", 58, 198, -8);
		emissary("Emissary · Cliffside Veins", 42, 134, 22);
		emissary("Emissary · Rampart's Quarry", -72, 153, -10);
		emissary("Emissary · Upper Mines", -132, 174, -50);
		emissary("Emissary · Royal Mines", 171, 150, 31);
		// Two emissaries stand in the Dwarven Village: one on the west side, one on the east side.
		emissary("Emissary · Dwarven Village (west)", -37, 200, -131);
		emissary("Emissary · Dwarven Village (east)", 89, 198, -92);

		gem("Aquamarine", 0x3E8EDE, new int[][]{{20, 136, 370}, {-14, 132, 386}, {6, 137, 411}, {50, 117, 302}});
		gem("Onyx", 0x9A9A9A, new int[][]{{4, 127, 307}, {-3, 139, 434}, {77, 118, 411}, {-68, 130, 404}});
		gem("Peridot", 0x55AA33, new int[][]{{66, 144, 284}, {94, 154, 284}, {-62, 147, 303}, {-77, 119, 283},
				{87, 122, 394}, {-73, 122, 456}});
		gem("Citrine", 0xE6C229, new int[][]{{-86, 143, 261}, {74, 150, 327}, {63, 137, 343}, {38, 119, 386},
				{55, 150, 400}, {-45, 127, 415}, {-60, 144, 424}, {-54, 132, 410}});
		GEMSTONES.add(new Spot("Base Camp", new BlockPos(-7, 126, 229), 0xFFFFFF));
	}

	private static void area(String name, int x, int y, int z) {
		AREAS.put(name.toLowerCase(Locale.ROOT), new Spot(name, new BlockPos(x, y, z), 0xFFAA00));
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

	private Commissions() {}

	public static void init() {
		HudManager.add(new Hud());
		ChatBus.onChat((message, plain) -> {
			if (COMPLETE.matcher(plain).find()) completedThisSession++;
		});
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
				String[] p = prog.split("/");
				frac = Double.parseDouble(p[0]) / Math.max(1, Double.parseDouble(p[1]));
			}
			out.add(new Commission(name, prog, Math.max(0, Math.min(1, frac)), done));
		}
		return List.copyOf(out);
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !SkyblockState.inSkyblock()) return;
		if (++tick % 10 == 0) update();
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (!SkyblockState.inSkyblock() || !SkyToolsConfig.get().misc.waypoints || !SkyblockState.areaIs("Dwarven Mines")) return;
		drawWaypoints(mc);
	}

	private static void update() {
		List<Commission> parsed = parse(TabList.widget("Commissions"));
		if (parsed.isEmpty()) return; // keep the last known list while the tab is briefly empty
		boolean firstRead = lastDone.isEmpty();
		for (Commission c : parsed) {
			Boolean was = lastDone.put(c.name(), c.done());
			if (!firstRead && c.done() && Boolean.FALSE.equals(was) && SkyToolsConfig.get().mining.commissionDoneAlert) {
				Notify.title(Component.literal("Commission done!").withStyle(ChatFormatting.GREEN),
						Component.literal(c.name() + " · claim it at an Emissary").withStyle(ChatFormatting.GRAY), 50);
				Notify.sound(SoundEvents.PLAYER_LEVELUP, 1.6f);
			}
		}
		lastDone.keySet().retainAll(parsed.stream().map(Commission::name).toList());
		current = parsed;
	}

	private static void drawWaypoints(Minecraft mc) {
		SkyToolsConfig.Mining cfg = SkyToolsConfig.get().mining;
		boolean anyDone = false;
		// Areas and gemstone patches are only roughly known, so they get a marker, not a block box.
		if (cfg.commissionWaypoints) {
			if (cfg.onlyActiveCommissions && !current.isEmpty()) {
				for (Commission c : current) {
					if (c.done()) {
						anyDone = true;
						continue;
					}
					Spot s = areaFor(c.name());
					if (s != null) Waypoints.drawMarker(mc, s.name() + " · " + c.progress(), Vec3.atCenterOf(s.pos()), s.color());
				}
			} else {
				for (Spot s : AREAS.values()) Waypoints.drawMarker(mc, s.name(), Vec3.atCenterOf(s.pos()), s.color());
			}
		}
		if (cfg.emissaryWaypoints && (anyDone || !cfg.onlyActiveCommissions)) {
			for (Spot s : EMISSARIES) drawEmissary(mc, s);
		}
		if (cfg.gemstoneWaypoints) {
			for (Spot s : GEMSTONES) Waypoints.drawMarker(mc, s.name(), Vec3.atCenterOf(s.pos()), s.color());
		}
	}

	/**
	 * Emissaries: when the NPC is loaded nearby, outline the NPC itself (found by its "Emissary ..." name
	 * tag) and use its real name; otherwise show a marker at the known spot.
	 */
	private static void drawEmissary(Minecraft mc, Spot s) {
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
					Waypoints.drawEntity(mc, name, bodies.get(0), s.color());
				} else {
					Waypoints.drawMarker(mc, name, tag.position(), s.color());
				}
				return;
			}
		}
		Waypoints.drawMarker(mc, s.name(), Vec3.atCenterOf(s.pos()), s.color());
	}

	/** The area a commission is about, from its name ("Lava Springs Mithril" -> Lava Springs). */
	static Spot areaFor(String commission) {
		String n = commission.toLowerCase(Locale.ROOT);
		for (Map.Entry<String, Spot> e : AREAS.entrySet()) {
			if (n.contains(e.getKey())) return e.getValue();
		}
		return null;
	}

	/** HUD: each commission with a small progress bar, plus how many you've finished this session. */
	static final class Hud extends HudWidget {
		Hud() { super("commissions", "Commissions", 4, 96); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.commissions; }
		@Override public boolean visible() { return SkyblockState.inSkyblock() && !current.isEmpty(); }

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
						.append(Component.literal(c.done() ? "DONE" : c.progress()).withStyle(color)));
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
			if (HudManager.backgrounds()) Theme.hudBox(g, x, y, w, h);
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
