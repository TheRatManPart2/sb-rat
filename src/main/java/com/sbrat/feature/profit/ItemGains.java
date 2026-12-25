package com.sbrat.feature.profit;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Works out what you picked up by comparing your inventory with a moment ago. Two things look like a pickup but
 * aren't: picking up something you just dropped, and a compactor turning 160 of an item into an enchanted one.
 */
public final class ItemGains {
	private static final long DROPPED_MS = 15_000;
	/** The fewest items a compactor turns into one enchanted item. */
	private static final int LEAST_COMPACTED = 32;

	private record Lost(int amount, long at) {}

	/** Null until there's something to compare with. */
	private Map<String, Integer> before;
	private final Map<String, Lost> lost = new HashMap<>();

	/** The next look at the inventory only sets the starting point (after a menu or a world change). */
	public void forget() {
		before = null;
	}

	/** What's new since the last call, as item ID and amount. */
	public Map<String, Integer> update(Map<String, Integer> inventory, long now) {
		Map<String, Integer> old = before;
		before = Map.copyOf(inventory);
		if (old == null) return Map.of();
		Map<String, Integer> less = new HashMap<>(), more = new LinkedHashMap<>();
		int most = 0;
		for (Map.Entry<String, Integer> e : old.entrySet()) {
			int gone = e.getValue() - inventory.getOrDefault(e.getKey(), 0);
			if (gone > 0) less.put(e.getKey(), gone);
			most = Math.max(most, gone);
		}
		boolean compacted = false;
		for (Map.Entry<String, Integer> e : inventory.entrySet()) {
			int got = e.getValue() - old.getOrDefault(e.getKey(), 0);
			if (got <= 0) continue;
			if (e.getKey().startsWith("ENCHANTED_") && most >= LEAST_COMPACTED * got) {
				compacted = true; // what it was made from already counted
				continue;
			}
			int fresh = withoutDropped(e.getKey(), got, now);
			if (fresh > 0) more.put(e.getKey(), fresh);
		}
		if (!compacted) less.forEach((id, n) -> lost.merge(id, new Lost(n, now),
				(a, b) -> now - a.at() > DROPPED_MS ? b : new Lost(a.amount() + b.amount(), now)));
		return more;
	}

	/** {@code amount} minus what left your inventory moments ago: that's the same item coming back. */
	public int withoutDropped(String id, int amount, long now) {
		Lost l = lost.remove(id);
		if (l == null || now - l.at() > DROPPED_MS) return amount;
		if (l.amount() > amount) lost.put(id, new Lost(l.amount() - amount, l.at()));
		return Math.max(0, amount - l.amount());
	}
}
