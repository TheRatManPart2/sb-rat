package com.sbrat.core;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The edges of a box you'd see if it were solid. */
public final class BoxEdges {
	public record Edge(Vec3 from, Vec3 to) {}

	private BoxEdges() {}

	/**
	 * The edges on the sides of {@code box} that face {@code eye}: 4, 7 or 9 of the 12. The ones left out are behind
	 * whatever is in the box, and drawing them on top of it makes it look see-through. All 12 from inside the box.
	 */
	public static List<Edge> facing(AABB box, Vec3 eye) {
		double[] lo = {box.minX, box.minY, box.minZ}, hi = {box.maxX, box.maxY, box.maxZ}, at = {eye.x, eye.y, eye.z};
		boolean inside = true;
		for (int i = 0; i < 3; i++) inside &= at[i] >= lo[i] && at[i] <= hi[i];
		List<Edge> out = new ArrayList<>(12);
		for (int axis = 0; axis < 3; axis++) { // the way the edge runs; u and v are the two sides it joins
			int u = (axis + 1) % 3, v = (axis + 2) % 3;
			for (int corner = 0; corner < 4; corner++) {
				boolean highU = (corner & 1) != 0, highV = (corner & 2) != 0;
				boolean seen = (highU ? at[u] > hi[u] : at[u] < lo[u]) || (highV ? at[v] > hi[v] : at[v] < lo[v]);
				if (!seen && !inside) continue;
				double[] from = new double[3], to = new double[3];
				from[u] = to[u] = highU ? hi[u] : lo[u];
				from[v] = to[v] = highV ? hi[v] : lo[v];
				from[axis] = lo[axis];
				to[axis] = hi[axis];
				out.add(new Edge(new Vec3(from[0], from[1], from[2]), new Vec3(to[0], to[1], to[2])));
			}
		}
		return out;
	}
}
