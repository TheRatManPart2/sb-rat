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
		double[] c = ParticlePath.fitCubic(pts, java.util.stream.IntStream.range(0, 12).asDoubleStream().toArray(), 0);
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

	private static final double[] START = {10.3, 71.6, -20.8}, END = {130.5, 80, 65.5};

	/** A trail built like the server's: a Bézier curve from START to END, cut off early. */
	private static List<double[]> trail(int count) {
		double[] dir = {0.7, 0.35, 0.5};
		double len = Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
		double w = ParticlePath.pitchWeight(dir[0], dir[1], dir[2]);
		List<double[]> out = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			double t = i / 100.0, u = 1 - t;
			double[] p = new double[3];
			for (int a = 0; a < 3; a++) {
				double c1 = START[a] + dir[a] / len * w, c2 = END[a] + (a == 1 ? 5 : 0);
				p[a] = u * u * u * START[a] + 3 * u * u * t * c1 + 3 * u * t * t * c2 + t * t * t * END[a];
			}
			out.add(p);
		}
		return out;
	}

	private static void assertFindsEnd(ParticlePath path) {
		double[] g = path.guess();
		assertNotNull(g);
		for (int a = 0; a < 3; a++) assertEquals(END[a], g[a], 0.05);
	}

	@Test
	void guessFindsTheEndOfACutOffTrail() {
		ParticlePath path = new ParticlePath(3);
		for (double[] p : trail(20)) assertTrue(path.add(p[0], p[1], p[2]));
		assertFindsEnd(path);
	}

	@Test
	void guessSurvivesLostParticles() {
		ParticlePath path = new ParticlePath(3);
		List<double[]> pts = trail(24);
		for (int i = 0; i < pts.size(); i++) {
			if (i == 3 || i == 10 || i == 14 || i == 15 || i == 20) continue;
			path.add(pts.get(i)[0], pts.get(i)[1], pts.get(i)[2]);
		}
		assertFindsEnd(path);
	}

	@Test
	void guessSurvivesStrayParticles() {
		ParticlePath path = new ParticlePath(3);
		List<double[]> pts = trail(24);
		for (int i = 0; i < pts.size(); i++) {
			double[] p = pts.get(i);
			path.add(p[0], p[1], p[2]);
			if (i % 9 == 5) path.add(p[0] - 1, p[1] + 1.5, p[2] + 0.7);
		}
		assertFindsEnd(path);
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
