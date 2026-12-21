package com.sbrat.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ParticlePathTest {
	@Test
	void fitRecoversACubic() {
		List<double[]> pts = new ArrayList<>();
		for (int i = 0; i < 12; i++) pts.add(new double[]{2 + 0.5 * i - 0.01 * i * i * i, 0, 0});
		double[] c = ParticlePath.fitCubic(pts, 0);
		assertNotNull(c);
		assertEquals(2, c[0], 1e-6);
		assertEquals(0.5, c[1], 1e-6);
		assertEquals(0, c[2], 1e-6);
		assertEquals(-0.01, c[3], 1e-6);
	}

	@Test
	void guessFollowsAStraightTrailForward() {
		ParticlePath path = new ParticlePath(3);
		for (int i = 0; i < 10; i++) assertTrue(path.add(10 + 0.5 * i, 70, 5));
		double[] g = path.guess();
		assertNotNull(g);
		assertTrue(g[0] > 14.5, "guess should be further along the trail than the last particle");
		assertEquals(70, g[1], 1e-6);
		assertEquals(5, g[2], 1e-6);
	}

	@Test
	void skipsRepeatsAndStrayParticles() {
		ParticlePath path = new ParticlePath(3);
		assertTrue(path.add(0, 0, 0));
		assertFalse(path.add(0, 0, 0));      // repeat
		assertFalse(path.add(50, 0, 0));     // too far from the last one
		assertTrue(path.add(1, 0, 0));
		assertEquals(2, path.size());
		assertNull(path.guess());            // not enough points yet
	}

	@Test
	void pitchWeightIsSane() {
		double flat = ParticlePath.pitchWeight(1, 0, 0);
		assertTrue(flat > 1 && flat < 7, "weight was " + flat);
		assertTrue(Double.isFinite(ParticlePath.pitchWeight(0, 1, 0)));
		assertTrue(Double.isFinite(ParticlePath.pitchWeight(0, -1, 0)));
	}
}
