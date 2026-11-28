package com.skytools.core;

import com.skytools.config.SkyToolsConfig;
import com.skytools.util.SkyblockState;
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
 * Saved waypoints (per island) plus temporary ones (from coordinates in chat).
 * Drawn every tick with Minecraft's gizmo renderer, through walls.
 */
public final class Waypoints {
	public record Temporary(String name, BlockPos pos, int color, long expiresAt) {}

	private static final List<Temporary> temporary = new ArrayList<>();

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

	public static void addTemporary(String name, BlockPos pos, int color, int seconds) {
		temporary.removeIf(t -> t.name().equals(name));
		temporary.add(new Temporary(name, pos, color, System.currentTimeMillis() + seconds * 1000L));
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !SkyToolsConfig.get().misc.waypoints) return;
		long now = System.currentTimeMillis();
		for (Iterator<Temporary> it = temporary.iterator(); it.hasNext(); ) {
			Temporary t = it.next();
			if (t.expiresAt() < now) it.remove();
			else draw(mc, t.name(), t.pos(), t.color());
		}
		if (!SkyblockState.inSkyblock()) return;
		for (SkyToolsConfig.Waypoint w : forCurrentIsland()) {
			draw(mc, w.name, new BlockPos(w.x, w.y, w.z), w.color);
		}
	}

	/** Draws a highlighted block with a name and distance label. */
	public static void draw(Minecraft mc, String label, BlockPos pos, int rgb) {
		boolean onTop = SkyToolsConfig.get().misc.waypointsThroughWalls;
		int stroke = 0xFF000000 | rgb;
		int fill = 0x50000000 | rgb;
		var box = Gizmos.cuboid(pos, GizmoStyle.strokeAndFill(stroke, 2.0f, fill));
		if (onTop) box.setAlwaysOnTop();

		double dist = mc.player.position().distanceTo(Vec3.atCenterOf(pos));
		float scale = (float) Math.max(TextGizmo.Style.DEFAULT_SCALE, TextGizmo.Style.DEFAULT_SCALE * dist / 12.0);
		Vec3 textPos = Vec3.atCenterOf(pos).add(0, 1.2 + Math.min(dist / 40.0, 2.0), 0);
		var text = Gizmos.billboardText(label + " (" + (int) dist + "m)", textPos,
				TextGizmo.Style.forColorAndCentered(stroke).withScale(scale));
		if (onTop) text.setAlwaysOnTop();
	}

	/** Outline box around an entity-sized area (used for marked players). */
	public static void outline(AABB box, int rgb) {
		Gizmos.cuboid(box, GizmoStyle.stroke(0xFF000000 | rgb, 2.0f)).setAlwaysOnTop();
	}
}
