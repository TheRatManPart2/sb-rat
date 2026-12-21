package com.sbrat.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Guesses where a curved particle trail is heading. Hypixel's locator items (the Egglocator, the Garden vacuum,
 * the Ancestral Spade) draw their trail as a cubic Bézier curve from you to the target, but stop it early. This fits
 * a cubic to the particles we saw (one per axis, least squares, the particle's index as the curve parameter) and
 * follows it out to where the full curve would end. The way the end point is found — from the start direction's
 * pitch — is the method SkyHanni worked out (LGPL-2.1, see THIRD_PARTY_NOTICES.md); this is our own code.
 * Pure maths, no game access.
 */
public final class ParticlePath {
	/** Hypixel repeats particle positions; a repeat would stall the curve, so points this close are skipped. */
	private static final double REPEAT_SQ = 0.0001;

	private final List<double[]> points = new ArrayList<>();
	private final double maxStep;

	/** @param maxStep a particle further than this from the last one isn't part of the trail */
	public ParticlePath(double maxStep) {
		this.maxStep = maxStep;
	}

	public void reset() {
		points.clear();
	}

	public int size() {
		return points.size();
	}

	public boolean isEmpty() {
		return points.isEmpty();
	}

	public double[] first() {
		return points.isEmpty() ? null : points.getFirst();
	}

	/** Adds a particle if it continues the trail. Returns whether it was added. */
	public boolean add(double x, double y, double z) {
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
		if (!points.isEmpty()) {
			double[] last = points.getLast();
			if (distSq(last, x, y, z) > maxStep * maxStep) return false;
			for (double[] p : points) {
				if (distSq(p, x, y, z) < REPEAT_SQ) return false;
			}
		}
		points.add(new double[]{x, y, z});
		return true;
	}

	private static double distSq(double[] p, double x, double y, double z) {
		double dx = p[0] - x, dy = p[1] - y, dz = p[2] - z;
		return dx * dx + dy * dy + dz * dz;
	}

	/** Where the trail ends, {x, y, z}, or null with fewer than 4 points (or a bad fit). */
	public double[] guess() {
		if (points.size() < 4) return null;
		double[][] c = new double[3][];
		for (int axis = 0; axis < 3; axis++) {
			c[axis] = fitCubic(points, axis);
			if (c[axis] == null) return null;
		}
		// The curve's direction at the start (t = 0) is the linear coefficient.
		double dx = c[0][1], dy = c[1][1], dz = c[2][1];
		double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (speed < 1e-6) return null;
		double t = 3 * pitchWeight(dx, dy, dz) / speed;
		double[] out = new double[3];
		for (int axis = 0; axis < 3; axis++) out[axis] = eval(c[axis], t);
		return Double.isFinite(out[0]) && Double.isFinite(out[1]) && Double.isFinite(out[2]) ? out : null;
	}

	/**
	 * How far (in blocks) the curve's first control point sits from the start, from the pitch the trail starts at.
	 * The trail's start direction is bent 0.75 upwards from where you look; this undoes that bend, then uses
	 * sqrt(25 - 24 sin(pitch)). Public for the self-test.
	 */
	public static double pitchWeight(double dx, double dy, double dz) {
		double seen = -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz));
		// find the look pitch p with atan2(sin p - 0.75, cos p) == seen (it rises with p, so bisect)
		double lo = -Math.PI / 2, hi = Math.PI / 2, p = seen;
		for (int i = 0; i < 100; i++) {
			p = (lo + hi) / 2;
			double r = Math.atan2(Math.sin(p) - 0.75, Math.cos(p));
			if (r < seen) lo = p;
			else hi = p;
		}
		return Math.sqrt(24 * Math.sin(p - Math.PI) + 25);
	}

	/** Least-squares cubic through (i, points[i][axis]): coefficients {c0, c1, c2, c3}, or null. Public for the self-test. */
	public static double[] fitCubic(List<double[]> points, int axis) {
		int n = 4;
		double[][] a = new double[n][n + 1];
		for (int i = 0; i < points.size(); i++) {
			double[] pow = {1, i, (double) i * i, (double) i * i * i};
			double v = points.get(i)[axis];
			for (int r = 0; r < n; r++) {
				for (int col = 0; col < n; col++) a[r][col] += pow[r] * pow[col];
				a[r][n] += pow[r] * v;
			}
		}
		// Gaussian elimination with partial pivoting
		for (int col = 0; col < n; col++) {
			int best = col;
			for (int r = col + 1; r < n; r++) if (Math.abs(a[r][col]) > Math.abs(a[best][col])) best = r;
			if (Math.abs(a[best][col]) < 1e-12) return null;
			double[] tmp = a[col]; a[col] = a[best]; a[best] = tmp;
			for (int r = 0; r < n; r++) {
				if (r == col) continue;
				double f = a[r][col] / a[col][col];
				for (int k = col; k <= n; k++) a[r][k] -= f * a[col][k];
			}
		}
		double[] out = new double[n];
		for (int i = 0; i < n; i++) out[i] = a[i][n] / a[i][i];
		return out;
	}

	private static double eval(double[] c, double t) {
		return c[0] + t * (c[1] + t * (c[2] + t * c[3]));
	}
}
