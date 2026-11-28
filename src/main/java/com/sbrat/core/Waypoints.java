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
import java.util.Iterator;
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
		forCurrentIsland().add(new SkyToolsConfig.Waypoint(name, pos.getX(), pos.getY(), pos.getZ(), color));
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

	/** Partial tick of the frame being drawn, so moving entities are outlined where they're drawn. */
	private static float partialTick = 1f;

	public static void setPartialTick(float pt) {
		partialTick = pt;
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
		for (SkyToolsConfig.Waypoint w : forCurrentIsland()) {
			draw(mc, w.name, new BlockPos(w.x, w.y, w.z), w.color);
		}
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

	/** Outlines an entity (an NPC, a mob) with a label just above its head. */
	public static void drawEntity(Minecraft mc, String label, net.minecraft.world.entity.Entity e, int rgb) {
		AABB box = lerpedBox(e);
		var outline = Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF000000 | rgb, 2.0f, 0x30000000 | rgb));
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) outline.setAlwaysOnTop();
		label(mc, label, box.getCenter(), box.maxY, rgb);
	}

	/**
	 * Name + distance, centred over {@code at} with its bottom edge a little above {@code topY}. Gizmo text
	 * hangs down from its anchor (height = 9 px × scale / 16), so the anchor is raised by the text's height —
	 * that keeps the label right above the box at every distance instead of drifting away from it.
	 */
	private static void label(Minecraft mc, String text, Vec3 at, double topY, int rgb) {
		if (mc.player == null) return;
		double dist = mc.player.position().distanceTo(at);
		float scale = labelScale(dist, SkyToolsConfig.get().misc.waypointTextScale);
		Vec3 anchor = new Vec3(at.x, labelAnchorY(topY, scale), at.z);
		var gizmo = Gizmos.billboardText(text + " (" + (int) dist + "m)", anchor,
				TextGizmo.Style.forColorAndCentered(0xFF000000 | rgb).withScale(scale));
		if (SkyToolsConfig.get().misc.waypointsThroughWalls) gizmo.setAlwaysOnTop();
	}

	/** Where a label's anchor goes for a box whose top is at {@code topY}. Public for the self-test. */
	public static double labelAnchorY(double topY, float scale) {
		return topY + 0.25 + 9.0 * scale / 16.0;
	}

	/** Full on-screen label size (far away), relative to the old fixed size. */
	private static final double LABEL_SIZE = 1.5;
	/** Closer than this many blocks, the label starts to shrink... */
	private static final double SHRINK_FROM = 16.0;
	/** ...down to this fraction of its full size right next to the waypoint. */
	private static final double SHRINK_MIN = 0.45;

	/**
	 * World scale for a waypoint label. Far away the label keeps the same on-screen size (scale grows with
	 * distance); within {@value #SHRINK_FROM} blocks it shrinks as you walk up to it, so it never covers the
	 * screen. {@code sizePercent} is the player's "Waypoint text size" setting. Public for the self-test.
	 */
	public static float labelScale(double dist, int sizePercent) {
		double d = Math.max(1.5, dist);
		double size = Math.max(50, Math.min(200, sizePercent)) / 100.0;
		double perBlock = TextGizmo.Style.DEFAULT_SCALE / 12.0 * LABEL_SIZE * size;
		double shrink = Math.max(SHRINK_MIN, Math.min(1.0, d / SHRINK_FROM));
		return (float) (perBlock * d * shrink);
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
