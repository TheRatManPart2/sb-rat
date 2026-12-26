package com.sbrat.feature.slayer;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
	/** A new tag this close to where the same kind of miniboss was left is that miniboss. */
	static final double SAME_RANGE = 10;
	/** Back at the spot, how long the server gets to send the miniboss again before it counts as dead. */
	static final long RELOAD_MS = 2000;
	/** Somebody else may have killed it by now. */
	static final long FORGET_MS = 3 * 60_000;
	private static final int SERVERS = 8;

	private final Map<String, Set<Integer>> alerted = new LinkedHashMap<>();
	private final Map<Integer, Spot> spots = new HashMap<>();

	private static final class Spot {
		final String name;
		Vec3 at;
		/** The sidebar area you were in when you were closest to it: the best guess for the area it's in. */
		String area;
		double closest = Double.MAX_VALUE;
		long seenAt;
		/** You went out of range while it was alive. */
		boolean left;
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

	/** A miniboss that's loaded right now. */
	public void see(int id, String name, Vec3 at, Vec3 player, String area, long now) {
		Spot s = spots.computeIfAbsent(id, i -> new Spot(name));
		double distance = player.distanceTo(at);
		if (distance <= s.closest) {
			s.closest = distance;
			s.area = area;
		}
		s.at = at;
		s.seenAt = now;
		s.left = false;
		s.backAt = 0;
	}

	/** After every loaded miniboss went through {@link #see}: sorts the others into dead and out of range. */
	public void update(Set<Integer> loaded, Vec3 player, long now) {
		spots.entrySet().removeIf(e -> {
			Spot s = e.getValue();
			if (loaded.contains(e.getKey())) return false;
			if (now - s.seenAt > FORGET_MS) return true;
			if (player.distanceTo(s.at) > GONE_RANGE) {
				s.left = true;
				s.backAt = 0;
				return false;
			}
			if (!s.left) return true;
			if (s.backAt == 0) s.backAt = now;
			return now - s.backAt > RELOAD_MS;
		});
	}

	/** The minibosses out of sight in this area. */
	public List<LastSeen> lastSeen(String area) {
		List<LastSeen> out = new ArrayList<>();
		for (Spot s : spots.values()) {
			if (s.left && s.backAt == 0 && s.area.equals(area)) out.add(new LastSeen(s.name, s.at));
		}
		return out;
	}

	/** Another world: the spots are somewhere else, but the tags already seen stay known. */
	public void newWorld() {
		spots.clear();
	}
}
