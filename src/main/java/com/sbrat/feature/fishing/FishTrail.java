package com.sbrat.feature.fishing;

/**
 * Follows the trail of particles a fish leaves while it swims to your bobber (wake in water, smoke or flame in lava).
 *
 * <p>The server sends each step as particles that fly off sideways, at a right angle to the line from the fish to the
 * bobber it's after. So a particle belongs to your fish if the line across its direction runs through your bobber;
 * trails to other people's bobbers point elsewhere. The fish arrives, and bites, when the distance reaches zero.
 */
public final class FishTrail {
	public enum State { NONE, COMING, BITING }

	/** Without a new particle for this long, the fish is gone. */
	static final long LOST_MS = 500;
	/** Particles in a row before it counts as a fish (each step sends two). */
	private static final int NEEDED = 6;
	/** How far (blocks) the particle's line may miss the bobber. */
	private static final double MAX_MISS = 0.05;
	/** This close, a particle's direction no longer says which bobber it's for. */
	private static final double CLOSE = 0.2;
	/** Say "reel in" this many ticks before the fish arrives: less than anyone's reaction time, so never too early. */
	private static final double LEAD_TICKS = 2;

	private int count;
	private double firstDist, dist;
	private long firstAt, lastAt;

	public void reset() {
		count = 0;
	}

	/**
	 * A trail particle.
	 *
	 * @param x  how far it is from the bobber
	 * @param z  how far it is from the bobber
	 * @param dx the direction it flies
	 * @param dz the direction it flies
	 */
	public void add(double x, double z, double dx, double dz, long now) {
		double d = Math.hypot(x, z);
		double speed = Math.hypot(dx, dz);
		if (speed < 1e-4) return;
		boolean running = count > 0 && now - lastAt <= LOST_MS;
		if (d < CLOSE) {
			if (!running) return;
		} else if (Math.abs(x * dx + z * dz) / speed > MAX_MISS) {
			return;
		}
		if (running) {
			double ticks = (now - lastAt) / 50.0;
			// a fish only gets closer, at about 0.1 blocks a tick
			if (d > dist + 0.1 || d < dist - 0.3 - 0.2 * ticks) return;
		} else {
			count = 0;
			firstDist = d;
			firstAt = now;
		}
		count++;
		dist = d;
		lastAt = now;
	}

	public State state(long now) {
		if (count < NEEDED || now - lastAt > LOST_MS) return State.NONE;
		double ticksLeft = dist / perTick();
		// the last few steps may never show up (lag), so count down on our own once it's this close
		if (dist <= CLOSE) ticksLeft -= (now - lastAt) / 50.0;
		return ticksLeft <= LEAD_TICKS ? State.BITING : State.COMING;
	}

	/** How fast this fish swims, in blocks per tick: about 0.1 in water, and lava may differ. */
	private double perTick() {
		double ticks = (lastAt - firstAt) / 50.0;
		if (ticks < 5) return 0.1;
		return Math.max(0.02, Math.min(0.15, (firstDist - dist) / ticks));
	}
}
