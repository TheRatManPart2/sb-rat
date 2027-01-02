package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Saved waypoints (per island), plus drawing for every kind of waypoint. Chat waypoints live in
 * {@link ChatWaypoints}. Drawn every tick with Minecraft's gizmo renderer, optionally through walls.
 */
public final class Waypoints {
	private Waypoints() {}

	public static String islandKey() {
		String area = SkyblockState.area();
		return area.isEmpty() ? "unknown" : area.toLowerCase(Locale.ROOT);
	}

	public static List<SkyToolsConfig.Waypoint> forCurrentIsland() {
		return SkyToolsConfig.get().waypoints.computeIfAbsent(islandKey(), k -> new ArrayList<>());
	}

	public static void add(String name, BlockPos pos, int color) {
		add(islandKey(), name, pos, color);
	}

	/** Saves a waypoint on any island ({@code island} as {@link #islandKey} writes it). */
	public static void add(String island, String name, BlockPos pos, int color) {
		SkyToolsConfig.get().waypoints.computeIfAbsent(island, k -> new ArrayList<>()).add(new SkyToolsConfig.Waypoint(name, pos.getX(), pos.getY(), pos.getZ(), color));
		SkyToolsConfig.save();
	}

	public static boolean remove(String name) {
		boolean removed = forCurrentIsland().removeIf(w -> w.name.equalsIgnoreCase(name));
		if (removed) SkyToolsConfig.save();
		return removed;
	}

	public static void clear() {
		forCurrentIsland().clear();
		SkyToolsConfig.save();
	}

	public static void removeAt(int index) {
		List<SkyToolsConfig.Waypoint> list = forCurrentIsland();
		if (index >= 0 && index < list.size()) {
			list.remove(index);
			SkyToolsConfig.save();
		}
	}

	/** Saves a waypoint where you're standing. A blank name becomes "Waypoint 3". */
	public static void addHere(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		if (!SkyblockState.inSkyblock()) {
			Notify.chat("Waypoints only work on SkyBlock.");
			return;
		}
		BlockPos p = mc.player.blockPosition();
		String n = name.isBlank() ? nextName() : name.strip();
		add(n, p, WaypointText.DEFAULT_COLOR);
		Notify.chat("Saved " + n + " at " + p.getX() + ", " + p.getY() + ", " + p.getZ() + ".");
	}

	/** The first free "Waypoint N" on this island. */
	public static String nextName() {
		List<SkyToolsConfig.Waypoint> list = forCurrentIsland();
		int n = list.size() + 1;
		while (true) {
			String name = "Waypoint " + n;
			if (list.stream().noneMatch(w -> name.equalsIgnoreCase(w.name))) return name;
			n++;
		}
	}

	/** This island's waypoints as text, one per line. */
	public static String copyText() {
		StringBuilder sb = new StringBuilder();
		for (SkyToolsConfig.Waypoint w : forCurrentIsland()) {
			sb.append(WaypointText.line(new WaypointText.Spot(w.name, w.x, w.y, w.z, w.color))).append('\n');
		}
		return sb.toString().stripTrailing();
	}

	/** Adds every waypoint in {@code text} to this island, skipping ones already there. {added, found}. */
	public static int[] paste(String text) {
		List<WaypointText.Spot> spots = WaypointText.parse(text);
		List<SkyToolsConfig.Waypoint> list = forCurrentIsland();
		int added = 0;
		for (WaypointText.Spot s : spots) {
			if (list.stream().anyMatch(w -> w.x == s.x() && w.y == s.y() && w.z == s.z()
					&& (s.name().isEmpty() || s.name().equalsIgnoreCase(w.name)))) continue;
			list.add(new SkyToolsConfig.Waypoint(s.name().isEmpty() ? nextName() : s.name(), s.x(), s.y(), s.z(), s.color()));
			added++;
		}
		if (added > 0) SkyToolsConfig.save();
		return new int[]{added, spots.size()};
	}

	/** Partial tick of the frame being drawn, so moving entities are outlined where they're drawn. */
	private static float partialTick = 1f;

	public static void setPartialTick(float pt) {
		partialTick = pt;
	}

	public static float partialTick() {
		return partialTick;
	}

	/** Where the camera is this frame (behind you in third person). */
	private static Vec3 eye = Vec3.ZERO;

	public static void setEye(Vec3 position) {
		eye = position;
	}

	/** An entity's hitbox at its on-screen (interpolated) position this frame, not its last-tick position. */
	public static AABB lerpedBox(net.minecraft.world.entity.Entity e) {
		Vec3 drawn = e.getPosition(partialTick);
		return e.getBoundingBox().move(drawn.subtract(e.position()));
	}

	/** Draws saved and chat waypoints. Called every frame from {@link WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (mc.player == null || !SkyToolsConfig.get().misc.waypoints) return;
		ChatWaypoints.tick(mc);
		if (!SkyblockState.inSkyblock()) return;
		var look = SkyToolsConfig.get().look;
		int max = SkyToolsConfig.get().misc.waypointMaxDistance;
		for (SkyToolsConfig.Waypoint w : forCurrentIsland()) {
			if (w.hidden) continue;
			BlockPos pos = new BlockPos(w.x, w.y, w.z);
			if (max > 0 && mc.player.position().distanceToSqr(Vec3.atCenterOf(pos)) > (double) max * max) continue;
			draw(mc, w.name, pos, w.color);
			if (SkyToolsConfig.get().misc.waypointBeacons) beam(pos, look.beaconSaved);
		}
	}

	/** A beacon-style beam going up from a waypoint, so it's easy to spot from far away. */
	public static void beam(BlockPos pos, int rgb) {
		double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
		AABB column = new AABB(cx - 0.2, pos.getY() + 1, cz - 0.2, cx + 0.2, Math.max(pos.getY() + 2, 319), cz + 0.2);
		var g = Gizmos.cuboid(column, GizmoStyle.fill(0x55000000 | (rgb & 0xFFFFFF)));
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) g.setAlwaysOnTop();
	}

	/** Draws a highlighted block with a name and distance label sitting just above it. */
	public static void draw(Minecraft mc, String label, BlockPos pos, int rgb) {
		boolean onTop = SkyToolsConfig.get().misc.waypointsThroughWalls;
		int stroke = 0xFF000000 | rgb;
		var box = Gizmos.cuboid(pos, GizmoStyle.strokeAndFill(stroke, 2.0f, 0x50000000 | rgb));
		if (onTop) box.setAlwaysOnTop();
		label(mc, label, Vec3.atCenterOf(pos), pos.getY() + 1.0, rgb);
	}

	/**
	 * A spot that's only roughly known (an area, a gemstone patch): a dot and a label, no block box, so
	 * it doesn't pretend to be one exact block.
	 */
	public static void drawMarker(Minecraft mc, String label, Vec3 at, int rgb) {
		var dot = Gizmos.point(at, 0xFF000000 | rgb, 8.0f);
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) dot.setAlwaysOnTop();
		label(mc, label, at, at.y + 0.3, rgb);
	}

	/** A box of any size (a door, an area) with its own outline/fill color and a separate label color. */
	public static void drawBox(Minecraft mc, String label, AABB box, int boxRgb, int labelRgb) {
		var g = Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | boxRgb, 3.0f, 0x70000000 | boxRgb));
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) g.setAlwaysOnTop();
		label(mc, label, box.getCenter(), box.maxY, labelRgb);
	}

	/**
	 * Like {@link #drawBox} but the label is just the text, without the distance, raised by {@code row} lines
	 * (for rows of things side by side: alternate 0 and 1 so neighbours' labels don't overlap). Never drawn
	 * through walls, whatever the "through walls" setting says.
	 */
	public static void drawBoxNoDistance(Minecraft mc, String label, AABB box, int boxRgb, int labelRgb, int row) {
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | boxRgb, 3.0f, 0x70000000 | boxRgb));
		labelText(mc, label, box.getCenter(), box.maxY, labelRgb, row, false);
	}

	/** Just a dot (no label), for far-away or less important spots. */
	public static void drawDot(Vec3 at, int rgb) {
		var dot = Gizmos.point(at, 0xFF000000 | rgb, 6.0f);
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) dot.setAlwaysOnTop();
	}

	/** Outlines an entity (a boss) with a label just above its head. */
	public static void drawEntity(Minecraft mc, String label, net.minecraft.world.entity.Entity e, int rgb) {
		AABB box = lerpedBox(e);
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) outlineMob(box, rgb);
		else outline(box, rgb, false);
		label(mc, label, box.getCenter(), box.maxY, rgb);
	}

	/**
	 * Name + distance, centred over {@code at} with its bottom edge a little above {@code topY}. Gizmo text
	 * hangs down from its anchor (height = 9 px × scale / 16), so the anchor is raised by the text's height —
	 * that keeps the label right above the box at every distance instead of drifting away from it.
	 */
	private static void label(Minecraft mc, String text, Vec3 at, double topY, int rgb) {
		if (mc.player == null) return;
		labelText(mc, text + " (" + (int) mc.player.position().distanceTo(at) + "m)", at, topY, rgb, 0,
				SkyToolsConfig.get().misc.waypointsThroughWalls);
	}

	private static void labelText(Minecraft mc, String text, Vec3 at, double topY, int rgb, int row, boolean throughWalls) {
		if (mc.player == null) return;
		double dist = mc.player.position().distanceTo(at);
		float scale = labelScale(dist, SkyToolsConfig.get().misc.waypointTextScale);
		Vec3 anchor = new Vec3(at.x, labelAnchorY(topY, scale) + row * 11.0 * scale / 16.0, at.z);
		var gizmo = Gizmos.billboardText(text, anchor, TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale));
		if (throughWalls) gizmo.setAlwaysOnTop();
	}

	/** Where a label's anchor goes for a box whose top is at {@code topY}. Public for the self-test. */
	public static double labelAnchorY(double topY, float scale) {
		return topY + 0.25 + 9.0 * scale / 16.0;
	}

	/**
	 * Label scale per block of distance. Gizmo text is scale/16 blocks per pixel, so 0.06 per block makes a
	 * label look exactly like a player name tag seen from ~6.7 blocks away — at every distance.
	 */
	private static final double PER_BLOCK = 0.06;

	/**
	 * World scale for a waypoint label: grows with distance so the label is always the same, easy-to-read
	 * size on screen, near or far. {@code sizePercent} is the "Waypoint text size" setting. Public for the self-test.
	 */
	public static float labelScale(double dist, int sizePercent) {
		double d = Math.max(1.5, dist);
		double size = Math.max(50, Math.min(200, sizePercent)) / 100.0;
		return (float) (PER_BLOCK * size * d);
	}

	/** A line between two points, always on top (puzzle beams, "next" arrows). */
	public static void line(Vec3 a, Vec3 b, int rgb, float width) {
		Gizmos.line(a, b, 0xFF000000 | rgb, width).setAlwaysOnTop();
	}

	/** A filled and outlined box (a solver's answer). */
	public static void solid(AABB box, int rgb, boolean throughWalls) {
		var g = Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | rgb, 3.0f, 0x60000000 | rgb));
		if (throughWalls) g.setAlwaysOnTop();
	}

	/** One big symbol standing on a point, the same size on screen near or far and always on top (fishing's ? and !). */
	public static void mark(Minecraft mc, String symbol, Vec3 at, int rgb) {
		if (mc.player == null) return;
		float scale = 3 * labelScale(mc.player.position().distanceTo(at), 100);
		Vec3 anchor = new Vec3(at.x, labelAnchorY(at.y, scale), at.z);
		Gizmos.billboardText(symbol, anchor, TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale)).setAlwaysOnTop();
	}

	/** A text label at a point, without the distance (a number on a puzzle piece, a boss name). */
	public static void text(Minecraft mc, String text, Vec3 at, int rgb) {
		if (mc.player == null) return;
		float scale = labelScale(mc.player.position().distanceTo(at), SkyToolsConfig.get().misc.waypointTextScale);
		Gizmos.billboardText(text, new Vec3(at.x, labelAnchorY(at.y, scale) - 0.25, at.z),
				TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale)).setAlwaysOnTop();
	}

	/** A faint see-through block (a placement preview). */
	public static void ghost(AABB box, int rgb) {
		Gizmos.cuboid(box.deflate(0.002), GizmoStyle.strokeAndFill(0x90000000 | rgb, 1.0f, 0x30000000 | rgb));
	}

	/**
	 * A box around a boss or miniboss that shows through walls but not through the mob itself: only the edges on your
	 * side are drawn, and there's no fill, so the mob inside keeps looking solid.
	 */
	public static void outlineMob(AABB box, int rgb) {
		for (BoxEdges.Edge e : BoxEdges.facing(box, eye)) line(e.from(), e.to(), rgb, 2.5f);
	}

	/** Outline box around an entity-sized area (used for marked players). */
	public static void outline(AABB box, int rgb) {
		outline(box, rgb, true);
	}

	public static void outline(AABB box, int rgb, boolean throughWalls) {
		var g = Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | rgb, 2.5f));
		if (throughWalls) g.setAlwaysOnTop();
	}
}
