package com.sbrat.feature.slayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which Voidgloom beacons (Yang Glyphs) are from your own boss. A beacon goes through three steps: the boss holds it, it
 * flies as an item on an invisible armor stand, and it lands as a block. Yours is the one that starts flying at your boss
 * at the moment your boss's hands are empty again, and then the block it lands as. With nobody else's Voidgloom around,
 * every beacon is yours.
 */
final class BeaconTracker {
	/** A landed beacon that doesn't get broken goes off after this. */
	static final long FUSE_MS = 5000;
	/** A flying beacon can show up a little before or after the boss's hands are seen to be empty. */
	private static final int EARLY_TICKS = 5, LATE_TICKS = 20;
	private static final double THROW_RANGE = 6;
	/** The flying beacon is drawn a few ticks late, so it can be a bit away from the block it became. */
	private static final double LAND_RANGE = 5;
	private static final int KEEP_TICKS = 20, UNKNOWN_TICKS = 10;

	/** A beacon block from your boss, and when it landed. */
	record Landed(BlockPos pos, long at) {
		long left(long now) {
			return Math.max(0, FUSE_MS - (now - at));
		}
	}

	private static final class Unknown {
		final BlockPos pos;
		final long at;
		final int tick;
		/** The flying beacon that became this block, null if none was seen. */
		Flying from;

		Unknown(BlockPos pos, long at, int tick) {
			this.pos = pos;
			this.at = at;
			this.tick = tick;
		}
	}

	private static final class Flying {
		final int firstTick;
		final Vec3 first;
		int lastTick;
		Vec3 last;
		boolean mine, landed;

		Flying(int tick, Vec3 at) {
			firstTick = tick;
			first = at;
		}
	}

	private final Map<Integer, Flying> flying = new HashMap<>();
	private final List<Landed> landed = new ArrayList<>();
	private final List<Unknown> unknown = new ArrayList<>();
	private boolean holding;
	/** Where and when your boss was last seen with a beacon it hasn't been seen to throw, null for none. */
	private Vec3 heldAt;
	private int heldTick;
	/** When and where your boss last threw one that hasn't been matched to a flying beacon yet. */
	private int thrownTick;
	private Vec3 thrownAt;
	private int tick;
	private boolean fresh;

	/** Your boss this tick: where it is, and whether it has a beacon in its hands. */
	void boss(int tick, Vec3 at, boolean holdsBeacon) {
		holding = holdsBeacon;
		if (holdsBeacon) {
			heldAt = at;
			heldTick = tick;
		} else if (heldAt != null) {
			if (tick - heldTick <= LATE_TICKS) { // also when the boss was out of sight for a moment in between
				thrownTick = heldTick + 1;
				thrownAt = heldAt;
			}
			heldAt = null;
		}
	}

	/** Your boss can't be seen, so nothing is known about its hands. */
	void bossGone() {
		holding = false;
	}

	/** A flying beacon, anyone's, each tick it's there. */
	void fly(int tick, int id, Vec3 at) {
		Flying f = flying.computeIfAbsent(id, i -> new Flying(tick, at));
		f.lastTick = tick;
		f.last = at;
	}

	/** A block turned into a beacon. */
	void land(int tick, BlockPos pos, long now) {
		if (landed.stream().anyMatch(l -> l.pos.equals(pos)) || unknown.stream().anyMatch(u -> u.pos.equals(pos))) return;
		unknown.add(new Unknown(pos, now, tick));
	}

	/** The beacon blocks being followed, yours or not decided yet. */
	List<BlockPos> blocks() {
		List<BlockPos> out = new ArrayList<>();
		for (Landed l : landed) out.add(l.pos);
		for (Unknown u : unknown) out.add(u.pos);
		return out;
	}

	/** A beacon block is gone: broken, or it went off. */
	void gone(BlockPos pos) {
		landed.removeIf(l -> l.pos.equals(pos));
		unknown.removeIf(u -> u.pos.equals(pos));
	}

	/**
	 * Works out whose beacons this tick's are.
	 *
	 * @param alone nobody else's Voidgloom is around
	 */
	void update(int tick, boolean alone) {
		this.tick = tick;
		flying.values().removeIf(f -> tick - f.lastTick > KEEP_TICKS);
		if (thrownAt != null) {
			Flying best = null;
			for (Flying f : flying.values()) {
				if (f.mine || f.firstTick < thrownTick - EARLY_TICKS || f.first.distanceTo(thrownAt) > THROW_RANGE) continue;
				if (best == null || f.first.distanceTo(thrownAt) < best.first.distanceTo(thrownAt)) best = f;
			}
			if (best != null) claim(best);
			if (best != null || tick - thrownTick > LATE_TICKS) thrownAt = null;
		}
		if (alone) for (Flying f : flying.values()) if (!f.mine) claim(f);
		unknown.removeIf(u -> {
			if (u.from == null) {
				Vec3 at = Vec3.atCenterOf(u.pos);
				for (Flying f : flying.values()) {
					if (f.landed || f.last.distanceTo(at) > LAND_RANGE) continue;
					if (u.from == null || f.last.distanceTo(at) < u.from.last.distanceTo(at)) u.from = f;
				}
				if (u.from != null) u.from.landed = true; // anyone's: it can't become a second block
			}
			if (u.from != null && u.from.mine) {
				// its alert was for the throw
			} else if (alone) {
				fresh = true; // never seen flying
			} else {
				return tick - u.tick > UNKNOWN_TICKS;
			}
			landed.add(new Landed(u.pos, u.at));
			return true;
		});
	}

	private void claim(Flying f) {
		f.mine = true;
		fresh = true;
	}

	boolean holding() {
		return holding;
	}

	/** Entity ids of your beacons that are in the air right now. */
	List<Integer> inAir() {
		List<Integer> out = new ArrayList<>();
		flying.forEach((id, f) -> {
			if (f.mine && !f.landed && f.lastTick == tick) out.add(id);
		});
		return out;
	}

	List<Landed> landed() {
		return landed;
	}

	/** Whether any beacon of yours is new since the last call. */
	boolean takeNew() {
		boolean was = fresh;
		fresh = false;
		return was;
	}
}
