package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quest helper: tells you what to do next and where to go. In order of priority it follows:
 * <ol>
 *   <li>an NPC you asked for with {@code /sbr npc <name>},</li>
 *   <li>the step you're on in a quest guide ({@link QuestGuides}, {@code /sbr quest}),</li>
 *   <li>your current SkyBlock objective (the sidebar's "Objective" lines).</li>
 * </ol>
 * The NPC gets a waypoint from its known spot ({@link NpcLocations}), moved onto the NPC itself once its name tag is
 * loaded. If it's on another island the box says which one.
 */
public final class QuestHelper extends HudWidget {
	private static final int COLOR = 0x55FFFF;
	/** Header line in the sidebar, above the objective itself. */
	private static final Pattern HEADER = Pattern.compile("^Objectives?:?$");
	/**
	 * Objective wordings that name an NPC: "Talk to the Carpenter", "Speak with Jacob", "Give 10 Wheat to Farmer
	 * John", "Return to the Lumber Merchant", "Visit Elle". Group 1 is the NPC. Used when the NPC isn't in the list.
	 */
	private static final Pattern NPC = Pattern.compile(
			"(?i)^(?:(?:talk|speak) (?:to|with)|visit|meet|find|return to|go back to"
					+ "|(?:give|bring|deliver|show|sell|take|return) .+? (?:back )?to) (?:the )?([A-Za-z][A-Za-z' .\\-]*?)"
					+ "(?: in (?:the )?[A-Z][A-Za-z' ]*)?(?: \\(\\d+/\\d+\\))?[.!]?$");
	/** Sidebar lines that start the next block, in case Hypixel leaves out the blank line after the objective. */
	private static final Pattern NEXT_BLOCK = Pattern.compile("(?i)^(?:www\\.hypixel\\.net|purse:|piggy:|bits:|⏣|ф|.*\\d{1,2}:\\d{2}(?:am|pm)).*");
	/** A manual NPC target clears itself once you're this close (blocks). */
	private static final double ARRIVED = 4;

	/**
	 * Where to go. {@code npc} is the name to look for on name tags ("" for a plain spot), {@code pos} its known spot
	 * (null if unknown), {@code island} the /locraw mode it's on ("" if unknown).
	 */
	public record Target(String label, String npc, String island, BlockPos pos) {}

	/** Set by /sbr npc. Cleared on arrival or by /sbr npc with no name. */
	private static Target manual;
	private static Target target;
	/** The NPC's name-tag entity when loaded, re-searched twice a second. */
	private static Entity live;
	private static int tick;

	public QuestHelper() {
		super("quest_helper", "Quest helper", 4, 4);
	}

	public static void init() {
		HudManager.add(new QuestHelper());
		QuestGuides.init();
	}

	/** The objective lines under "Objective" in the sidebar (plain text, top to bottom). Public for the self-test. */
	public static List<String> parse(List<String> sidebar) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (String raw : sidebar) {
			String line = raw.trim();
			if (!in) {
				if (HEADER.matcher(line).matches()) in = true;
				continue;
			}
			if (line.isEmpty() || NEXT_BLOCK.matcher(line).matches() || out.size() >= 3) break;
			out.add(line);
		}
		return out;
	}

	/** The NPC an objective wants you to go to ("Talk to the Carpenter" = "Carpenter"), or "" if none. Public for the self-test. */
	public static String npcFor(List<String> objective) {
		// Objectives can wrap over two sidebar lines, so try the joined text first.
		String npc = npcIn(joined(objective));
		if (!npc.isEmpty()) return npc;
		for (String line : objective) {
			npc = npcIn(line);
			if (!npc.isEmpty()) return npc;
		}
		return "";
	}

	private static String joined(List<String> lines) {
		return String.join(" ", lines).replaceAll("\\s+", " ").trim();
	}

	private static String npcIn(String text) {
		Matcher m = NPC.matcher(text);
		return m.matches() ? m.group(1).trim() : "";
	}

	/** Whether a name tag belongs to this NPC: same name, ignoring colors, case and a leading rank/level tag. Public for the self-test. */
	public static boolean nameMatches(String tag, String npc) {
		if (npc.isEmpty()) return false;
		// "[NPC] Jerry" and "[Lv5] Jerry" count too
		int end = tag.startsWith("[") ? tag.indexOf("] ") : -1;
		return (end < 0 ? tag : tag.substring(end + 2)).trim().equalsIgnoreCase(npc);
	}

	private static List<String> objective() {
		return SkyblockState.inSkyblock() ? parse(SkyblockState.sidebar()) : List.of();
	}

	/** Where a guide step points, or null for a step with nowhere to go. Public for the self-test. */
	public static Target forStep(QuestGuides.Step s) {
		if (s == null) return null;
		if (s.at() != null) return new Target(s.label().isEmpty() ? s.npc() : s.label(), s.npc(), s.island(), s.at());
		if (s.npc().isEmpty()) return null;
		NpcLocations.Npc known = NpcLocations.find(s.island(), s.npc());
		return new Target(s.npc(), s.npc(), s.island(), known == null ? null : known.pos());
	}

	private static Target forObjective(List<String> objective, String island) {
		if (objective.isEmpty()) return null;
		NpcLocations.Npc known = NpcLocations.mentionedIn(joined(objective), island);
		if (known != null) return new Target(known.name(), known.name(), island, known.pos());
		String name = npcFor(objective);
		return name.isEmpty() ? null : new Target(name, name, "", null);
	}

	/** /sbr npc <name>: point at that NPC (on this island if it's here, otherwise says where it is). */
	public static void findNpc(String name) {
		String island = Locraw.mode();
		List<NpcLocations.Npc> found = NpcLocations.everywhere(name, island);
		if (found.isEmpty()) {
			// Not in the list: still look for its name tag around you.
			manual = new Target(name.trim(), name.trim(), "", null);
			Notify.chat("SB-Rat doesn't know where " + name.trim() + " stands, but they'll be marked when you get near.");
			return;
		}
		NpcLocations.Npc n = found.get(0);
		manual = new Target(n.name(), n.name(), n.island(), n.pos());
		if (!island.isEmpty() && !n.island().equalsIgnoreCase(island)) {
			Notify.chat(n.name() + " is in " + NpcLocations.islandName(n.island()) + " (" + coords(n.pos()) + "). The waypoint shows when you get there.");
		} else {
			Notify.chat("Marked " + n.name() + " (" + coords(n.pos()) + ").");
		}
	}

	public static void clearNpc() {
		manual = null;
		Notify.chat("NPC waypoint cleared.");
	}

	private static String coords(BlockPos p) {
		return p.getX() + ", " + p.getY() + ", " + p.getZ();
	}

	/** Twice a second: work out the target and look for the NPC's name tag among loaded entities. */
	/** Where the objective in the sidebar points, and which objective and island that was worked out for. */
	private static Target fromObjective;
	private static List<String> lastObjective = List.of();
	private static String lastIsland = "";

	public static void tick(Minecraft mc) {
		if (++tick % 10 != 0) return;
		var c = SkyToolsConfig.get().misc;
		if (!c.questHelper || mc.level == null || mc.player == null || !SkyblockState.inSkyblock()) {
			target = null;
			live = null;
			return;
		}
		Target t = manual;
		if (t == null) t = forStep(QuestGuides.step());
		if (t == null) {
			List<String> objective = objective();
			String island = Locraw.mode();
			if (!objective.equals(lastObjective) || !island.equals(lastIsland)) {
				fromObjective = forObjective(objective, island);
				lastObjective = objective;
				lastIsland = island;
			}
			t = fromObjective;
		}
		Entity found = null;
		if (t != null && here(t) && !t.npc().isEmpty()) {
			// NPC names sit on an armor stand above the NPC (some NPCs carry the name themselves).
			java.util.List<Entity> named = new java.util.ArrayList<>();
			for (com.sbrat.util.NameTags.Tag tag : com.sbrat.util.NameTags.all(mc)) if (nameMatches(tag.text(), t.npc())) named.add(tag.stand());
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof net.minecraft.world.entity.decoration.ArmorStand) && e.hasCustomName()
						&& nameMatches(Text.strip(e.getCustomName()), t.npc())) named.add(e);
			}
			double bestDist = Double.MAX_VALUE;
			for (Entity e : named) {
				double d = e.distanceToSqr(mc.player);
				if (d < bestDist) {
					bestDist = d;
					found = e;
				}
			}
		}
		target = t;
		live = found;
		if (t != null && t == manual && here(t)) {
			Vec3 at = found != null ? found.position() : t.pos() == null ? null : Vec3.atCenterOf(t.pos());
			if (at != null && at.distanceTo(mc.player.position()) < ARRIVED) {
				manual = null;
				Notify.chat("You found " + t.label() + ".");
			}
		}
	}

	/** Whether the target is on the island you're on (an unknown island counts as here). */
	private static boolean here(Target t) {
		String island = Locraw.mode();
		return t.island().isEmpty() || island.isEmpty() || t.island().equalsIgnoreCase(island);
	}

	/** Draws the waypoint every frame. Called from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		var c = SkyToolsConfig.get().misc;
		Target t = target;
		if (!c.questHelper || !c.questHelperWaypoint || t == null || mc.player == null || !here(t)) return;
		Entity e = live;
		Vec3 at;
		if (e != null && !e.isRemoved()) at = e.getPosition(Waypoints.partialTick());
		else if (t.pos() != null) at = Vec3.atCenterOf(t.pos()).add(0, 1.5, 0);
		else return;
		Waypoints.drawMarker(mc, t.label().isEmpty() ? "Quest" : t.label(), at, COLOR);
		if (c.waypointBeacons) Waypoints.beam(BlockPos.containing(at.x, at.y + 0.5, at.z), COLOR);
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().misc.questHelper;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && (manual != null || QuestGuides.active() != null || !objective().isEmpty());
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		Target t = target;
		String where = where(mc, t);
		Target m = manual;
		if (m != null) {
			List<Component> out = new ArrayList<>();
			out.add(title("Finding " + m.label(), ChatFormatting.AQUA));
			out.add(targetLine(m, t == m ? where : ""));
			return out;
		}
		QuestGuides.Guide g = QuestGuides.active();
		QuestGuides.Step s = QuestGuides.step();
		if (g != null && s != null) {
			String stepWhere = s.npc().isEmpty() && s.at() == null && !s.island().isEmpty() && !Locraw.mode().isEmpty()
					&& !s.island().equalsIgnoreCase(Locraw.mode()) ? "in " + NpcLocations.islandName(s.island()) : where;
			return buildGuide(g.name(), QuestGuides.stepIndex() + 1, g.steps().size(), s.text(), t, stepWhere);
		}
		return build(objective(), t == null ? "" : t.label(), where);
	}

	/** "24m", "in the Crimson Isle", "not nearby", or "" with no target. */
	private static String where(Minecraft mc, Target t) {
		if (t == null || mc.player == null) return "";
		if (!here(t)) return "in " + NpcLocations.islandName(t.island());
		Entity e = live;
		if (e != null) return (int) Math.sqrt(e.distanceToSqr(mc.player)) + "m";
		if (t.pos() != null) return (int) Vec3.atCenterOf(t.pos()).distanceTo(mc.player.position()) + "m";
		return "not nearby";
	}

	@Override
	public List<Component> exampleLines() {
		return buildGuide("Mage questline (Dean)", 2, 12, "Take Dean's Letter of Recommendation to Queen Nyx.",
				new Target("Queen Nyx", "Queen Nyx", "crimson_isle", null), "38m");
	}

	static List<Component> buildGuide(String name, int step, int steps, String text, Target t, String where) {
		List<Component> out = new ArrayList<>();
		out.add(title(name + " " + step + "/" + steps, ChatFormatting.AQUA));
		for (String line : wrap(text, 38)) out.add(Component.literal(line).withStyle(ChatFormatting.WHITE));
		if (t != null) out.add(targetLine(t, where));
		else if (where.startsWith("in ")) out.add(Component.literal("→ Go to " + where.substring(3)).withStyle(ChatFormatting.YELLOW));
		out.add(Component.literal("/sbr quest next · back · stop").withStyle(ChatFormatting.DARK_GRAY));
		return out;
	}

	private static Component targetLine(Target t, String where) {
		String label = t.label().isEmpty() ? "Go" : t.label();
		boolean unknown = where.isEmpty() || where.equals("not nearby");
		return Component.literal("→ " + label + ": ").withStyle(ChatFormatting.GRAY)
				.append(unknown
						? Component.literal("not nearby").withStyle(ChatFormatting.DARK_GRAY)
						: Component.literal(where).withStyle(where.startsWith("in ") ? ChatFormatting.YELLOW : ChatFormatting.GREEN));
	}

	/** {@code where} is "" when the NPC isn't loaded or known. */
	static List<Component> build(List<String> objective, String npc, String where) {
		List<Component> out = new ArrayList<>();
		out.add(title("Quest", ChatFormatting.AQUA));
		for (String line : objective) out.add(Component.literal(line).withStyle(ChatFormatting.WHITE));
		if (!npc.isEmpty()) out.add(targetLine(new Target(npc, npc, "", null), where));
		return out;
	}

	/** Splits text into lines of at most {@code width} characters at spaces. Public for the self-test. */
	public static List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() > 0 && line.length() + 1 + word.length() > width) {
				out.add(line.toString());
				line.setLength(0);
			}
			if (line.length() > 0) line.append(' ');
			line.append(word);
		}
		if (line.length() > 0) out.add(line.toString());
		return out;
	}
}
