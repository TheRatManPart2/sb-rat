package com.sbrat.feature.profit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** What one activity (say, fishing) brought in since the tracker started: items, coins, costs and the time it took. */
public final class ProfitSession {
	/** With nothing happening for longer than this the clock stops, so a break doesn't pull coins per hour down. */
	public static final long IDLE_MS = 2 * 60_000L;
	/** Coins per hour jump around too much before this. */
	public static final long MIN_RATE_MS = 60_000L;

	/** One kind of item; {@code value} is for all of them, NaN when there's no price. */
	public record Row(String id, long count, double value) {}

	private final Map<String, Long> items = new LinkedHashMap<>();
	private double coins, cost;
	private int count;
	private long activeMs, lastAt;

	/** You're still at it: keeps the clock running. */
	public void touch(long now) {
		if (lastAt > 0) activeMs += Math.max(0, Math.min(now - lastAt, IDLE_MS));
		lastAt = now;
	}

	public void addItem(String id, long amount, long now) {
		touch(now);
		items.merge(id, amount, Long::sum);
	}

	public void addCoins(double amount, long now) {
		touch(now);
		coins += amount;
	}

	/** Coins you paid, like a slayer quest. */
	public void addCost(double amount, long now) {
		touch(now);
		cost += amount;
	}

	/** One more boss, catch, burrow or pest. */
	public void addCount(long now) {
		touch(now);
		count++;
	}

	public void clear() {
		items.clear();
		coins = cost = 0;
		count = 0;
		activeMs = lastAt = 0;
	}

	/** Nothing gained, paid or counted yet. */
	public boolean isEmpty() {
		return items.isEmpty() && coins == 0 && cost == 0 && count == 0;
	}

	public double coins() { return coins; }

	public double cost() { return cost; }

	public int count() { return count; }

	/** When something last happened, 0 for never. */
	public long lastAt() { return lastAt; }

	public long amount(String id) {
		return items.getOrDefault(id, 0L);
	}

	public long activeMs(long now) {
		return lastAt == 0 ? 0 : activeMs + Math.max(0, Math.min(now - lastAt, IDLE_MS));
	}

	/** Every item, the most valuable first and the ones without a price last. */
	public List<Row> rows(ToDoubleFunction<String> price) {
		List<Row> out = new ArrayList<>(items.size());
		items.forEach((id, n) -> out.add(new Row(id, n, price.applyAsDouble(id) * n)));
		out.sort(Comparator.comparingDouble((Row r) -> Double.isNaN(r.value()) ? -1 : r.value()).reversed());
		return out;
	}

	/** Items and coins minus what you paid. Items without a price count as nothing. */
	public double total(ToDoubleFunction<String> price) {
		double sum = coins - cost;
		for (Row r : rows(price)) if (!Double.isNaN(r.value())) sum += r.value();
		return sum;
	}

	/** NaN in the first minute. */
	public double perHour(double total, long now) {
		long ms = activeMs(now);
		return ms < MIN_RATE_MS ? Double.NaN : total * 3_600_000.0 / ms;
	}
}
