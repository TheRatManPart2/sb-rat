package com.sbrat.feature.slayer;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Remembers the slayer minibosses you've come across. Minecraft forgets a mob that's too far away and loads it again as
 * if it were new when you come back, so without this the same miniboss would alert every time.
 *
 * <p>Name tags already seen are kept per server, so warping away and back doesn't forget them. Where each miniboss was
 * last seen is only kept for the world you're in.
 */
public final class MinibossMemory {
	/** A miniboss that vanishes this close to you died: the server only stops sending mobs further away than this. */
	static final double GONE_RANGE = 24;
	/**
	 * Hypixel sends mobs up to about 48-64 blocks away, so only one that vanishes at least this far out can have gone out of
	 * range. Closer than that, somebody killed it (or you did, from a distance) and it gets no marker.
	 */
	static final double LEAVE_RANGE = 40;
	/** How long a miniboss out of sight keeps its marker. Most are dead by then, and nothing tells us when. */
	static final long MARK_MS = 45_000;
	/** Further away than this a marker is only clutter. */
	static final double MARK_RANGE = 100;
	/** A new tag this close to where the same kind of miniboss was left is that miniboss. */
	static final double SAME_RANGE = 10;
	/** Back at the spot, how long the server gets to send the miniboss again before it counts as dead. */
	static final long RELOAD_MS = 2000;
	/** How long it's remembered so it doesn't alert again: somebody else may have killed it by now. */
	static final long FORGET_MS = 3 * 60_000;
	private static final int SERVERS = 8;
	private static final Pattern NO_HEALTH = Pattern.compile("(?<![\\d.,])0(?:/[\\d.,]+[kMB]?)?❤");

	private final Map<String, Set<Integer>> alerted = new LinkedHashMap<>();
	private final Map<Integer, Spot> spots = new HashMap<>();

	private static final class Spot {
		final String name;
		Vec3 at;
		/** The sidebar area you were in when you were closest to it: the best guess for the area it's in. */
		String area;
		double closest = Double.MAX_VALUE;
		long seenAt;
		/** It was dying when you last saw it. */
		boolean dying;
		/** It's gone, and not because it died next to you. */
		boolean left;
		/** It vanished so far away that it may well still be alive. */
		boolean marked;
		/** When you came back to the spot without it being there, or 0. */
		long backAt;

		Spot(String name) {
			this.name = name;
		}
	}

	/** A miniboss out of sight, at the place you last saw it. */
	public record LastSeen(String name, Vec3 at) { }

	/** Notes a name tag. True the first time, false for a miniboss you already came across on this server. */
	public boolean isNew(String server, int id, String name, Vec3 at) {
		boolean returned = forgetLeft(id, name, at);
		return seenOn(server).add(id) && !returned;
	}

	private Set<Integer> seenOn(String server) {
		Set<Integer> ids = alerted.remove(server);
		if (ids == null) ids = new HashSet<>();
		alerted.put(server, ids); // back in as the newest
		if (alerted.size() > SERVERS) alerted.remove(alerted.keySet().iterator().next());
		return ids;
	}

	/** Whether this tag is a miniboss you left behind that came back under another id. Its old spot is dropped. */
	private boolean forgetLeft(int id, String name, Vec3 at) {
		return spots.entrySet().removeIf(e -> {
			Spot s = e.getValue();
			return e.getKey() != id && s.left && s.name.equals(name) && s.at.distanceTo(at) <= SAME_RANGE;
		});
	}

	/** A miniboss that's loaded right now. {@code dying}: its health is at 0, so once it's gone it's dead. */
	public void see(int id, String name, Vec3 at, boolean dying, Vec3 player, String area, long now) {
		Spot s = spots.computeIfAbsent(id, i -> new Spot(name));
		double distance = player.distanceTo(at);
		if (distance <= s.closest) {
			s.closest = distance;
			s.area = area;
		}
		s.at = at;
		s.seenAt = now;
		s.dying = dying;
		s.left = false;
		s.marked = false;
		s.backAt = 0;
	}

	/** After every loaded miniboss went through {@link #see}: sorts the others into dead and out of range. */
	public void update(Set<Integer> loaded, Vec3 player, long now) {
		spots.entrySet().removeIf(e -> {
			Spot s = e.getValue();
			if (loaded.contains(e.getKey())) return false;
			if (s.dying || now - s.seenAt > FORGET_MS) return true;
			double distance = player.distanceTo(s.at);
			if (distance > GONE_RANGE) {
				if (!s.left) s.marked = distance >= LEAVE_RANGE;
				s.left = true;
				s.backAt = 0;
				return false;
			}
			if (!s.left) return true;
			if (s.backAt == 0) s.backAt = now;
			return now - s.backAt > RELOAD_MS;
		});
	}

	/** The minibosses to mark: out of sight in this area, seen a moment ago and not too far away. */
	public List<LastSeen> lastSeen(String area, Vec3 player, long now) {
		List<LastSeen> out = new ArrayList<>();
		for (Spot s : spots.values()) {
			if (s.marked && s.backAt == 0 && s.area.equals(area) && now - s.seenAt <= MARK_MS
					&& player.distanceTo(s.at) <= MARK_RANGE) out.add(new LastSeen(s.name, s.at));
		}
		return out;
	}

	/** "Voidling Devotee 0❤", but not "10❤" or "12,000❤". */
	static boolean noHealth(String tag) {
		return NO_HEALTH.matcher(tag).find();
	}

	/** Another world: the spots are somewhere else, but the tags already seen stay known. */
	public void newWorld() {
		spots.clear();
	}
}
