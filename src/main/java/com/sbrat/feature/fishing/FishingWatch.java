package com.sbrat.feature.fishing;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Works out, tick by tick, when something about your fishing needs you. {@link FishingAlerts} shows the result. */
public final class FishingWatch {
	public enum Alert { INVENTORY_FULL, BAD_CAST, HOOKED_SOMETHING, NO_BITE, HURT, MOVED }

	/**
	 * One tick.
	 *
	 * @param bobber   your bobber's entity id, or -1 when it isn't out
	 * @param inFluid  the bobber is in (or floating on) water or lava
	 * @param grabbed  the bobber is stuck to a mob or player
	 * @param steering you're pressing a movement key
	 */
	public record Tick(long now, int bobber, boolean inFluid, double bobberX, double bobberY, double bobberZ, boolean grabbed,
			boolean bite, boolean fishComing, boolean full, boolean hurt, boolean steering, double x, double y, double z) {}

	/** You're "fishing" for this long after your bobber was last in water or lava. */
	private static final long FISHING_MS = 10_000;
	/** A bad cast counts anywhere (not only next to water) for this long after you last fished. */
	private static final long RECENT_MS = 180_000;
	private static final long FULL_AGAIN_MS = 60_000;
	private static final long HURT_AGAIN_MS = 15_000;
	/** Ticks a bobber has to lie still outside water or lava (it's still for a moment at the top of its arc). */
	private static final int LANDED_TICKS = 15;
	private static final int GRABBED_TICKS = 5;
	/** You keep sliding a little after letting go of a movement key. */
	private static final long SLIDE_MS = 750;
	private static final double MOVED = 1.5;

	private int bobber = -1;
	private double lastX, lastY, lastZ;
	private int stillTicks, grabbedTicks;
	private boolean castJudged, noBiteTold;
	private long waitingSince;
	private long fishedAt, fullToldAt, hurtToldAt, steeredAt;
	private double anchorX, anchorY, anchorZ;
	private boolean anchored;

	public void reset() {
		bobber = -1;
		fishedAt = fullToldAt = hurtToldAt = steeredAt = 0;
		anchored = false;
	}

	/** @param fluidNearby whether there's water or lava around the bobber; only asked when it matters */
	public Set<Alert> tick(Tick t, int noBiteSeconds, BooleanSupplier fluidNearby) {
		EnumSet<Alert> out = EnumSet.noneOf(Alert.class);
		boolean isOut = t.bobber != -1;
		if (t.bobber != bobber) {
			bobber = t.bobber;
			stillTicks = grabbedTicks = 0;
			castJudged = noBiteTold = false;
			waitingSince = 0;
			lastX = t.bobberX;
			lastY = t.bobberY;
			lastZ = t.bobberZ;
		}
		if (isOut) bobber(t, noBiteSeconds, fluidNearby, out);

		boolean fishing = within(t.now, fishedAt, FISHING_MS);
		if (!t.full) {
			fullToldAt = 0;
		} else if (fishing && !within(t.now, fullToldAt, FULL_AGAIN_MS)) {
			fullToldAt = t.now;
			out.add(Alert.INVENTORY_FULL);
		}
		if (t.hurt && isOut && fishing && !within(t.now, hurtToldAt, HURT_AGAIN_MS)) {
			hurtToldAt = t.now;
			out.add(Alert.HURT);
		}
		moved(t, isOut && fishing, out);
		return out;
	}

	private void bobber(Tick t, int noBiteSeconds, BooleanSupplier fluidNearby, Set<Alert> out) {
		boolean still = Math.abs(t.bobberX - lastX) + Math.abs(t.bobberY - lastY) + Math.abs(t.bobberZ - lastZ) < 0.02;
		lastX = t.bobberX;
		lastY = t.bobberY;
		lastZ = t.bobberZ;
		if (t.grabbed) {
			stillTicks = 0;
			grabbedTicks++;
		} else if (t.inFluid) {
			stillTicks = grabbedTicks = 0;
			fishedAt = t.now;
			if (waitingSince == 0 || t.bite) {
				waitingSince = t.now;
				noBiteTold = false;
			}
			if (!noBiteTold && !t.fishComing && t.now - waitingSince >= noBiteSeconds * 1000L) {
				noBiteTold = true;
				out.add(Alert.NO_BITE);
			}
		} else {
			grabbedTicks = 0;
			stillTicks = still ? stillTicks + 1 : 0;
		}
		if (castJudged || (grabbedTicks < GRABBED_TICKS && stillTicks < LANDED_TICKS)) return;
		castJudged = true;
		// a rod is also used to pull mobs and the like, so only when you're actually fishing
		if (within(t.now, fishedAt, RECENT_MS) || fluidNearby.getAsBoolean()) out.add(t.grabbed ? Alert.HOOKED_SOMETHING : Alert.BAD_CAST);
	}

	private void moved(Tick t, boolean fishing, Set<Alert> out) {
		if (t.steering) steeredAt = t.now;
		if (!fishing || !anchored || within(t.now, steeredAt, SLIDE_MS)) {
			anchor(t);
			anchored = fishing;
			return;
		}
		double dx = t.x - anchorX, dy = t.y - anchorY, dz = t.z - anchorZ;
		if (dx * dx + dy * dy + dz * dz < MOVED * MOVED) return;
		anchor(t);
		out.add(Alert.MOVED);
	}

	private void anchor(Tick t) {
		anchorX = t.x;
		anchorY = t.y;
		anchorZ = t.z;
	}

	private static boolean within(long now, long then, long ms) {
		return then > 0 && now - then < ms;
	}
}
