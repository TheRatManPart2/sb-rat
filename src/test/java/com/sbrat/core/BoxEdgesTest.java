package com.sbrat.core;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BoxEdgesTest {
	private static final AABB BOSS = new AABB(0, 0, 0, 1, 3, 1);

	private static List<BoxEdges.Edge> from(double x, double y, double z) {
		return BoxEdges.facing(BOSS, new Vec3(x, y, z));
	}

	/** Straight in front only the front side is drawn, so no line crosses the boss. */
	@Test
	void straightOn() {
		List<BoxEdges.Edge> edges = from(0.5, 1.6, -4);
		assertEquals(4, edges.size());
		assertTrue(edges.stream().allMatch(e -> e.from().z == 0 && e.to().z == 0));
	}

	@Test
	void neverTheFarCorner() {
		assertEquals(7, from(-3, 1.6, -4).size());
		List<BoxEdges.Edge> above = from(-3, 9, -4);
		assertEquals(9, above.size());
		Vec3 far = new Vec3(1, 0, 1);
		assertTrue(above.stream().noneMatch(e -> e.from().equals(far) || e.to().equals(far)));
	}

	@Test
	void wholeBoxFromInside() {
		assertEquals(12, from(0.5, 1.6, 0.5).size());
	}
}
