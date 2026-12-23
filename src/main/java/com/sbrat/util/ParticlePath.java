package com.sbrat.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Guesses where a curved particle trail is heading. Hypixel's locator items (the Egglocator, the Garden vacuum,
 * the Ancestral Spade) draw their trail as a cubic Bézier curve from you to the target, but stop it early. This fits
 * a cubic to the particles we saw (one per axis, least squares, the particle's index as the curve parameter) and
 * follows it out to where the full curve would end. The way the end point is found — from the start direction's
 * pitch — is the method SkyHanni worked out (LGPL-2.1, see THIRD_PARTY_NOTICES.md); this is our own code.
 * Particles that got lost on the way (a low /particlequality) or don't belong to the trail are worked out first.
 * Pure maths, no game access.
 */
public final class ParticlePath {
	/** Hypixel repeats particle positions; a repeat would stall the curve, so points this close are skipped. */
	private static final double REPEAT_SQ = 0.0001;
	/** How many points in a row must sit on one cubic before the rest are matched to it. */
	private static final int SEED = 6;
	private static final int MAX_LOST = 6;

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

	/** Whether a particle at this spot is already part of the trail. */
	public boolean has(double x, double y, double z) {
		for (double[] p : points) if (distSq(p, x, y, z) < REPEAT_SQ) return true;
		return false;
	}

	@Override
	public String toString() {
		StringBuilder sb = new StringBuilder();
		for (double[] p : points) sb.append(String.format(java.util.Locale.ROOT, "%.4f,%.4f,%.4f ", p[0], p[1], p[2]));
		return sb.toString().trim();
	}

	/** Adds a particle if it continues the trail. Returns whether it was added. */
	public boolean add(double x, double y, double z) {
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return false;
		if (!points.isEmpty()) {
			// near any of the last few, so one stray particle can't cut the trail off
			boolean near = false;
			for (int i = Math.max(0, points.size() - 3); i < points.size(); i++) near |= distSq(points.get(i), x, y, z) <= maxStep * maxStep;
			if (!near) return false;
			if (has(x, y, z)) return false;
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
		double[][] c = curve();
		if (c == null) return null;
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

	/** One cubic per axis through the trail, or null. */
	private double[][] curve() {
		double[] t = new double[points.size()];
		for (int i = 0; i < t.length; i++) t[i] = i;
		double[][] plain = fit(points, t);
		// a trail that is merely a bit noisy is best served by the plain fit; matching must be clearly better to count
		double off = plain == null ? Double.MAX_VALUE : rms(plain, points, t);
		if (off < 1e-6) return plain;
		double[][] matched = matchedCurve(off / 5);
		return matched != null ? matched : plain;
	}

	private static double rms(double[][] c, List<double[]> points, double[] t) {
		double sum = 0;
		for (int i = 0; i < t.length; i++) sum += distSq(points.get(i), at(c, t[i]));
		return Math.sqrt(sum / t.length);
	}

	/**
	 * The curve with lost and stray particles accounted for: finds a run of points that sit exactly on a cubic, then
	 * walks outwards from it, giving each point the step number where the curve passes through it. Points it never
	 * passes through are left out. Null if there's no such run, it explains too little of the trail, or it's off by more than maxOff.
	 */
	private double[][] matchedCurve(double maxOff) {
		int n = points.size();
		for (int s = 0; s + SEED <= n; s++) {
			List<double[]> on = new ArrayList<>(points.subList(s, s + SEED));
			List<Double> at = new ArrayList<>();
			for (int i = 0; i < SEED; i++) at.add((double) i);
			double[][] c = fit(on, toArray(at));
			if (c == null || !onCurve(c, on, at)) continue;
			for (int i = s + SEED; i < n && c != null; i++) c = extend(c, on, at, points.get(i), 1);
			for (int i = s - 1; i >= 0 && c != null; i--) c = extend(c, on, at, points.get(i), -1);
			if (c == null || on.size() < n * 0.6) continue;
			if (on.size() == n && at.getLast() - at.getFirst() == n - 1) return null; // nothing lost or stray: same as the plain fit
			double first = at.getFirst(); // count steps from the first particle: that's where the trail starts
			double[] t = toArray(at);
			for (int i = 0; i < t.length; i++) t[i] -= first;
			c = fit(on, t);
			if (c != null && rms(c, on, t) <= maxOff) return c;
		}
		return null;
	}

	private static boolean onCurve(double[][] c, List<double[]> on, List<Double> at) {
		for (int i = 0; i < on.size(); i++) {
			double step = Math.sqrt(distSq(on.get(i), on.get(i == 0 ? 1 : i - 1)));
			if (Math.sqrt(distSq(on.get(i), at(c, at.get(i)))) > Math.min(0.02, 0.05 * step)) return false;
		}
		return true;
	}

	/** Adds a point after (dir 1) or before (dir -1) the matched ones if the curve goes through it. Returns the refitted curve. */
	private static double[][] extend(double[][] c, List<double[]> on, List<Double> at, double[] p, int dir) {
		double from = dir > 0 ? at.getLast() : at.getFirst();
		double best = Double.MAX_VALUE, bestT = 0;
		for (int k = 1; k <= MAX_LOST; k++) {
			double d = distSq(p, at(c, from + dir * k));
			if (d < best) {
				best = d;
				bestT = from + dir * k;
			}
		}
		double step = Math.sqrt(distSq(at(c, bestT), at(c, bestT - dir)));
		if (Math.sqrt(best) > Math.max(0.01, 0.1 * step)) return c;
		if (dir > 0) {
			on.add(p);
			at.add(bestT);
		} else {
			on.addFirst(p);
			at.addFirst(bestT);
		}
		return fit(on, toArray(at));
	}

	private static double[] toArray(List<Double> list) {
		return list.stream().mapToDouble(Double::doubleValue).toArray();
	}

	private static double distSq(double[] a, double[] b) {
		return distSq(a, b[0], b[1], b[2]);
	}

	private static double[] at(double[][] c, double t) {
		return new double[]{eval(c[0], t), eval(c[1], t), eval(c[2], t)};
	}

	private static double[][] fit(List<double[]> points, double[] t) {
		double[][] c = new double[3][];
		for (int axis = 0; axis < 3; axis++) {
			c[axis] = fitCubic(points, t, axis);
			if (c[axis] == null) return null;
		}
		return c;
	}

	/** Least-squares cubic through (t[i], points[i][axis]): coefficients {c0, c1, c2, c3}, or null. Public for the self-test. */
	public static double[] fitCubic(List<double[]> points, double[] t, int axis) {
		// scaled to about -1..1, or the sixth powers of a long trail eat up the precision
		double scale = 1;
		for (double v : t) scale = Math.max(scale, Math.abs(v));
		int n = 4;
		double[][] a = new double[n][n + 1];
		for (int i = 0; i < points.size(); i++) {
			double u = t[i] / scale;
			double[] pow = {1, u, u * u, u * u * u};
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
		for (int i = 0; i < n; i++) out[i] = a[i][n] / a[i][i] / Math.pow(scale, i);
		return out;
	}

	private static double eval(double[] c, double t) {
		return c[0] + t * (c[1] + t * (c[2] + t * c[3]));
	}
}
