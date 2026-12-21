package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Waypoints;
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
 * Quest helper: your current SkyBlock objective (the sidebar's "Objective" lines) in a HUD box, and when it asks
 * you to talk to / bring something to an NPC, that NPC gets a waypoint as soon as it's loaded nearby. The NPC is
 * found by its name tag, so no coordinate list is needed and it works on every island.
 */
public final class QuestHelper extends HudWidget {
	private static final int COLOR = 0x55FFFF;
	/** Header line in the sidebar, above the objective itself. */
	private static final Pattern HEADER = Pattern.compile("^Objectives?:?$");
	/**
	 * Objective wordings that name an NPC: "Talk to the Carpenter", "Speak with Jacob", "Give 10 Wheat to Farmer
	 * John", "Return to the Lumber Merchant", "Visit Elle". Group 1 is the NPC.
	 */
	private static final Pattern NPC = Pattern.compile(
			"(?i)^(?:(?:talk|speak) (?:to|with)|visit|meet|find|return to|go back to"
					+ "|(?:give|bring|deliver|show|sell|take|return) .+? (?:back )?to) (?:the )?([A-Za-z][A-Za-z' .\\-]*?)"
					+ "(?: in (?:the )?[A-Z][A-Za-z' ]*)?(?: \\(\\d+/\\d+\\))?[.!]?$");
	/** Sidebar lines that start the next block, in case Hypixel leaves out the blank line after the objective. */
	private static final Pattern NEXT_BLOCK = Pattern.compile("(?i)^(?:www\\.hypixel\\.net|purse:|piggy:|bits:|⏣|ф|.*\\d{1,2}:\\d{2}(?:am|pm)).*");

	/** The NPC entity (its name tag) we found for the current objective, re-searched twice a second. */
	private static Entity target;
	private static String targetName = "";
	private static int tick;

	public QuestHelper() {
		super("quest_helper", "Quest helper", 4, 250);
	}

	public static void init() {
		HudManager.add(new QuestHelper());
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
		String joined = String.join(" ", objective).replaceAll("\\s+", " ").trim();
		String npc = npcIn(joined);
		if (!npc.isEmpty()) return npc;
		for (String line : objective) {
			npc = npcIn(line);
			if (!npc.isEmpty()) return npc;
		}
		return "";
	}

	private static String npcIn(String text) {
		Matcher m = NPC.matcher(text);
		return m.matches() ? m.group(1).trim() : "";
	}

	/** Whether a name tag belongs to this NPC: same name, ignoring colors, case and a leading rank/level tag. Public for the self-test. */
	public static boolean nameMatches(String tag, String npc) {
		if (npc.isEmpty()) return false;
		String t = tag.replaceAll("^\\[[^]]*] ", "").trim().toLowerCase(Locale.ROOT);
		return t.equals(npc.toLowerCase(Locale.ROOT));
	}

	private static List<String> current() {
		return SkyblockState.inSkyblock() ? parse(SkyblockState.sidebar()) : List.of();
	}

	/** Twice a second: work out which NPC the objective needs and look for its name tag among loaded entities. */
	public static void tick(Minecraft mc) {
		if (++tick % 10 != 0) return;
		var c = SkyToolsConfig.get().misc;
		if (!c.questHelper || mc.level == null || mc.player == null) {
			target = null;
			targetName = "";
			return;
		}
		targetName = npcFor(current());
		if (targetName.isEmpty()) {
			target = null;
			return;
		}
		Entity best = null;
		double bestDist = Double.MAX_VALUE;
		for (Entity e : mc.level.entitiesForRendering()) {
			// NPC names sit on an armor stand above the NPC (some NPCs carry the name themselves).
			if (!e.hasCustomName() || !nameMatches(Text.strip(e.getCustomName()), targetName)) continue;
			double d = e.distanceToSqr(mc.player);
			if (d < bestDist) {
				bestDist = d;
				best = e;
			}
		}
		target = best;
	}

	/** Draws the NPC's waypoint every frame. Called from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		var c = SkyToolsConfig.get().misc;
		if (!c.questHelper || !c.questHelperWaypoint || target == null || mc.player == null) return;
		if (target.isRemoved()) {
			target = null;
			return;
		}
		Vec3 at = target.getPosition(Waypoints.partialTick());
		Waypoints.drawMarker(mc, targetName, at, COLOR);
		if (c.waypointBeacons) Waypoints.beam(BlockPos.containing(at.x, at.y + 0.5, at.z), COLOR);
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().misc.questHelper;
	}

	@Override
	public boolean visible() {
		return !current().isEmpty();
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		Entity t = target;
		String dist = t == null || mc.player == null ? "" : (int) Math.sqrt(t.distanceToSqr(mc.player)) + "m";
		return build(current(), targetName, dist);
	}

	@Override
	public List<Component> exampleLines() {
		return build(List.of("Talk to the Carpenter"), "Carpenter", "24m");
	}

	/** {@code dist} is "" when the NPC isn't loaded nearby. */
	static List<Component> build(List<String> objective, String npc, String dist) {
		List<Component> out = new ArrayList<>();
		out.add(title("Quest", ChatFormatting.AQUA));
		for (String line : objective) out.add(Component.literal(line).withStyle(ChatFormatting.WHITE));
		if (!npc.isEmpty()) {
			out.add(Component.literal("→ " + npc + ": ").withStyle(ChatFormatting.GRAY)
					.append(dist.isEmpty()
							? Component.literal("not nearby").withStyle(ChatFormatting.DARK_GRAY)
							: Component.literal(dist).withStyle(ChatFormatting.GREEN)));
		}
		return out;
	}
}
