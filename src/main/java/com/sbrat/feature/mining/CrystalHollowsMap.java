package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.ChatWaypoints;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Theme;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Crystal Hollows mini-map: the five zones, where you are and which way you're facing, plus the places
 * you've found in this lobby (Jungle Temple, Mines of Divan, Goblin Queen's Den, Lost Precursor City,
 * Khazad-dûm, Fairy Grotto, Dragon's Lair, Odawa, King Yolkar...) and your chat / saved waypoints.
 *
 * Places are learned as you play: when the sidebar location changes to one of them, or one of their NPCs
 * talks to you, your position is recorded for the current lobby. Each Hollows lobby is laid out
 * differently, so finds are kept per server.
 */
public final class CrystalHollowsMap extends HudWidget {
	/** The Hollows' playable square, in block coordinates (both x and z). */
	public static final int MIN = 202, MAX = 823;
	private static final int MID = (MIN + MAX) / 2;
	private static final int SIZE = 100;
	private static final int TITLE = 11;

	public record Place(String name, int color) {}

	/** Sidebar locations worth remembering, and their colors. */
	private static final Map<String, Place> PLACES = new LinkedHashMap<>();
	/** NPC chat lines that mean you're at a place. */
	private static final Map<String, String> NPC_HINTS = new LinkedHashMap<>();

	static {
		place("Jungle Temple", 0xB04DFF);
		place("Mines of Divan", 0x55FF55);
		place("Goblin Queen's Den", 0xFFAA00);
		place("Lost Precursor City", 0x55FFFF);
		place("Khazad-dûm", 0xFFFF55);
		place("Fairy Grotto", 0xFF77E0);
		place("Dragon's Lair", 0xFFB000);
		place("Odawa", 0xFF55FF);
		place("King Yolkar", 0xFF5555);
		NPC_HINTS.put("[NPC] Kalhuiki Door Guardian:", "Jungle Temple");
		NPC_HINTS.put("[NPC] Odawa:", "Odawa");
		NPC_HINTS.put("[NPC] King Yolkar:", "King Yolkar");
		NPC_HINTS.put("[NPC] Professor Robot:", "Lost Precursor City");
		NPC_HINTS.put("[NPC] Golden Dragon:", "Dragon's Lair");
	}

	private static void place(String name, int color) {
		PLACES.put(name.toLowerCase(Locale.ROOT), new Place(name, color));
	}

	/** server id -> (place name -> where it was found). */
	private static final Map<String, Map<String, BlockPos>> found = new HashMap<>();
	private static String lastLocation = "";

	private CrystalHollowsMap() {
		super("crystal_hollows_map", "Crystal Hollows map", 0, 0);
	}

	public static void init() {
		HudManager.add(new CrystalHollowsMap());
		ChatBus.onChat((message, plain) -> {
			if (!inHollows()) return;
			for (Map.Entry<String, String> e : NPC_HINTS.entrySet()) {
				if (plain.startsWith(e.getKey())) record(e.getValue());
			}
		});
	}

	public static boolean inHollows() {
		return SkyblockState.inSkyblock() && SkyblockState.areaIs("Crystal Hollows");
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !inHollows()) return;
		String loc = SkyblockState.location();
		if (!loc.equals(lastLocation)) {
			lastLocation = loc;
			if (PLACES.containsKey(loc.toLowerCase(Locale.ROOT))) record(PLACES.get(loc.toLowerCase(Locale.ROOT)).name());
		}
	}

	/** Remembers the player's current spot as {@code placeName} for this lobby (first find wins). */
	static void record(String placeName) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		found.computeIfAbsent(lobby(), k -> new LinkedHashMap<>()).putIfAbsent(placeName, mc.player.blockPosition());
	}

	private static String lobby() {
		String id = SkyblockState.serverId();
		return id.isEmpty() ? "?" : id;
	}

	/** Places found in the current lobby. */
	public static Map<String, BlockPos> foundHere() {
		return found.getOrDefault(lobby(), Map.of());
	}

	/** Which zone a spot is in. Public for the self-test. */
	public static String zoneAt(double x, double y, double z) {
		if (y < 64) return "Magma Fields";
		boolean east = x >= MID, south = z >= MID;
		if (Math.abs(x - MID) < 50 && Math.abs(z - MID) < 50) return "Crystal Nucleus";
		if (!east && !south) return "Jungle";
		if (east && !south) return "Mithril Deposits";
		if (!east) return "Goblin Holdout";
		return "Precursor Remnants";
	}

	/** Block x/z to a pixel offset on the map (0..SIZE). Public for the self-test. */
	public static int toMap(double coord) {
		double f = (coord - MIN) / (double) (MAX - MIN);
		return (int) Math.round(Math.max(0, Math.min(1, f)) * SIZE);
	}

	// ---------------------------------------------------------------- HUD

	@Override public boolean enabled() { return SkyToolsConfig.get().mining.crystalHollowsMap; }
	@Override public boolean visible() { return inHollows(); }

	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{screenW - width - 2, 2};
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return List.of();
		String zone = zoneAt(mc.player.getX(), mc.player.getY(), mc.player.getZ());
		return List.of(Component.literal(zone).withStyle(ChatFormatting.WHITE));
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(Component.literal("Jungle").withStyle(ChatFormatting.WHITE));
	}

	@Override public int width(Font font, List<Component> lines) { return SIZE + 6; }
	@Override public int height(Font font, List<Component> lines) { return SIZE + 6 + TITLE; }

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines), h = height(font, lines);
		Theme.hudBox(g, x, y, w, h);
		Component title = lines.isEmpty() ? Component.literal("Crystal Hollows") : lines.get(0);
		g.text(font, title, x + (w - font.width(title)) / 2, y + 4, Theme.TEXT, false);
		int mx = x + 3, my = y + 3 + TITLE;
		int half = SIZE / 2;

		// zones (north is up)
		g.fill(mx, my, mx + half, my + half, 0xC0245C2E);              // Jungle
		g.fill(mx + half, my, mx + SIZE, my + half, 0xC01F6F6A);       // Mithril Deposits
		g.fill(mx, my + half, mx + half, my + SIZE, 0xC07A4B1A);       // Goblin Holdout
		g.fill(mx + half, my + half, mx + SIZE, my + SIZE, 0xC0303A80); // Precursor Remnants
		int n0 = toMap(MID - 50), n1 = toMap(MID + 50);
		g.fill(mx + n0, my + n0, mx + n1, my + n1, 0xD05A2A80);         // Crystal Nucleus
		g.fill(mx + half, my, mx + half + 1, my + SIZE, 0x30FFFFFF);
		g.fill(mx, my + half, mx + SIZE, my + half + 1, 0x30FFFFFF);
		Theme.outline(g, mx - 1, my - 1, SIZE + 2, SIZE + 2, 0x40FFFFFF);

		Minecraft mc = Minecraft.getInstance();
		boolean live = mc.player != null && inHollows();

		if (live) {
			// waypoints: saved for this island + chat ones posted here
			for (SkyToolsConfig.Waypoint wp : Waypoints.forCurrentIsland()) {
				if (wp.hidden) continue;
				dot(g, mx + toMap(wp.x), my + toMap(wp.z), 0xFF000000 | wp.color, 1);
			}
			for (ChatWaypoints.Entry e : ChatWaypoints.all()) {
				if (!e.hidden && ChatWaypoints.onThisIsland(e)) dot(g, mx + toMap(e.pos.getX()), my + toMap(e.pos.getZ()), 0xFF000000 | e.source.color, 1);
			}
			// found places, with a tiny label
			for (Map.Entry<String, BlockPos> f : foundHere().entrySet()) {
				Place p = PLACES.get(f.getKey().toLowerCase(Locale.ROOT));
				int color = 0xFF000000 | (p != null ? p.color() : 0xFFFFFF);
				int px = mx + toMap(f.getValue().getX()), py = my + toMap(f.getValue().getZ());
				dot(g, px, py, color, 2);
				smallText(g, font, shortName(f.getKey()), px + 3, py - 2, color);
			}
			// you: an arrow pointing where you look
			int px = mx + toMap(mc.player.getX()), py = my + toMap(mc.player.getZ());
			g.pose().pushMatrix();
			g.pose().translate(px, py);
			g.pose().rotate((float) Math.toRadians(mc.player.getYRot() + 180f));
			arrow(g);
			g.pose().popMatrix();
		} else {
			smallText(g, font, "you", mx + half - 4, my + half + 6, 0xFFFFFFFF);
			g.pose().pushMatrix();
			g.pose().translate(mx + half, my + half);
			arrow(g);
			g.pose().popMatrix();
		}
	}

	private static void dot(GuiGraphicsExtractor g, int x, int y, int color, int r) {
		g.fill(x - r - 1, y - r - 1, x + r + 1, y + r + 1, 0xC0000000);
		g.fill(x - r, y - r, x + r, y + r, color);
	}

	/** A small white arrow pointing "up" (north) in the current pose. */
	private static void arrow(GuiGraphicsExtractor g) {
		g.fill(-1, -4, 1, -3, 0xFFFFFFFF);
		g.fill(-2, -3, 2, -1, 0xFFFFFFFF);
		g.fill(-3, -1, 3, 1, 0xFFFFFFFF);
		g.fill(-3, 1, -1, 3, 0xFFFFFFFF);
		g.fill(1, 1, 3, 3, 0xFFFFFFFF);
		g.fill(-1, -2, 1, 1, 0xFF8C6CFF);
	}

	private static void smallText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.5f, 0.5f);
		g.text(font, text, 0, 0, color, true);
		g.pose().popMatrix();
	}

	private static String shortName(String place) {
		return switch (place) {
			case "Jungle Temple" -> "Temple";
			case "Mines of Divan" -> "Divan";
			case "Goblin Queen's Den" -> "Queen";
			case "Lost Precursor City" -> "City";
			case "Dragon's Lair" -> "Lair";
			case "Fairy Grotto" -> "Grotto";
			default -> place;
		};
	}

	/** World markers for the places found in this lobby. Called every frame from WorldOverlays. */
	public static void render(Minecraft mc) {
		if (!inHollows() || !SkyToolsConfig.get().mining.crystalHollowsMap || !SkyToolsConfig.get().misc.waypoints) return;
		for (Map.Entry<String, BlockPos> f : foundHere().entrySet()) {
			Place p = PLACES.get(f.getKey().toLowerCase(Locale.ROOT));
			Waypoints.drawMarker(mc, f.getKey(), Vec3.atCenterOf(f.getValue()), p != null ? p.color() : 0xFFFFFF);
		}
	}
}
