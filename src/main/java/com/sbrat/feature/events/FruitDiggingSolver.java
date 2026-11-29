package com.sbrat.feature.events;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The Carnival's Fruit Digging game as a probability puzzle. A 7×7 patch of sand hides a fixed bag of 49
 * things (fruits, bombs, rum). Every dig gives one clue about the 8 squares around it, depending on the
 * shovel's mode: how many bombs (Mines), the best fruit (Treasure) or the worst fruit, whose square it marks
 * (Anchor).
 * <p>
 * This works out how likely each square is to hold each thing, then suggests the dig worth the most points.
 * It samples layouts that fit every clue with a swap chain: start from one layout that fits, then keep
 * swapping two squares' contents and keep each swap that still fits every clue. Each clue remembers which
 * squares it covered when it was given, so later digs don't change what it means. Pure logic, no game access.
 */
public final class FruitDiggingSolver {
	public static final int SIZE = 7, CELLS = SIZE * SIZE, MAX_DIGS = 15;

	public enum Fruit {
		BOMB("Bomb", 0, 10, false), RUM("Rum", 0, 5, false),
		MANGO("Mango", 300, 10, true), APPLE("Apple", 100, 8, true), WATERMELON("Watermelon", 100, 4, true),
		POMEGRANATE("Pomegranate", 200, 4, true), COCONUT("Coconut", 200, 3, true), CHERRY("Cherry", 200, 2, true),
		DURIAN("Durian", 800, 2, true), DRAGONFRUIT("Dragonfruit", 1200, 1, true),
		/** Padding when SB-Rat missed something and the bag doesn't add up. */
		NOTHING("Nothing", 0, 0, false);

		public final String label;
		public final int points, count;
		public final boolean edible;

		Fruit(String label, int points, int count, boolean edible) {
			this.label = label;
			this.points = points;
			this.count = count;
			this.edible = edible;
		}

		/** How Treasure and Anchor order fruits: by points, with Apple lowest. */
		public int rank() {
			return this == APPLE ? 0 : points;
		}

		public static Fruit byName(String name) {
			String n = name.trim().replace(" ", "").toLowerCase(Locale.ROOT);
			for (Fruit f : values()) if (f != NOTHING && f.label.toLowerCase(Locale.ROOT).equals(n)) return f;
			return null;
		}
	}

	/** A clue about the squares {@code cells} (the ones still sand when it was given). */
	public sealed interface Clue permits Bombs, Best, Worst, NoFruit {
		int[] cells();
	}

	/** Mines: exactly this many bombs. */
	public record Bombs(int[] cells, int count) implements Clue {}
	/** Treasure: this is the best fruit (nothing ranks higher). */
	public record Best(int[] cells, Fruit fruit) implements Clue {}
	/** Anchor: this is the worst fruit (nothing ranks lower). */
	public record Worst(int[] cells, Fruit fruit) implements Clue {}
	/** Treasure or Anchor: no fruit at all. */
	public record NoFruit(int[] cells) implements Clue {}

	/**
	 * The game so far. {@code known[i]}: what square i holds if known (dug, shown, or marked by an anchor),
	 * else null. {@code sand[i]}: still diggable. {@code blownUp[i]}: destroyed by a bomb (so it held a fruit).
	 */
	public record Board(Fruit[] known, boolean[] sand, boolean[] blownUp, List<Clue> clues,
						int applesDug, int cherriesDug, double multiplier, boolean coconut, int digsLeft) {}

	public record Advice(int cell, String shovel, double bombChance, double expected, double[] bomb, int samples, boolean clash) {}

	private FruitDiggingSolver() {}

	public static int[] neighbours(int cell) {
		int r = cell / SIZE, c = cell % SIZE;
		int[] out = new int[8];
		int n = 0;
		for (int dr = -1; dr <= 1; dr++) {
			for (int dc = -1; dc <= 1; dc++) {
				if (dr == 0 && dc == 0) continue;
				int rr = r + dr, cc = c + dc;
				if (rr >= 0 && rr < SIZE && cc >= 0 && cc < SIZE) out[n++] = rr * SIZE + cc;
			}
		}
		return Arrays.copyOf(out, n);
	}

	/** "A1".."G7": row letter, column number. */
	public static String label(int cell) {
		return (char) ('A' + cell / SIZE) + Integer.toString(cell % SIZE + 1);
	}

	/** Chance of each thing in each square: probs[cell][fruit.ordinal()]. Known squares are certain. */
	public static double[][] beliefs(Board b, long seed, int[] samplesOut, boolean[] clashOut) {
		double[][] probs = new double[CELLS][Fruit.values().length];
		int[] slotOf = new int[CELLS];
		Arrays.fill(slotOf, -1);
		List<Integer> open = new ArrayList<>();
		for (int i = 0; i < CELLS; i++) {
			if (b.known()[i] != null) probs[i][b.known()[i].ordinal()] = 1;
			else if (b.sand()[i] || b.blownUp()[i]) {
				slotOf[i] = open.size();
				open.add(i);
			}
		}
		if (open.isEmpty()) return probs;

		Map<Fruit, Integer> left = new EnumMap<>(Fruit.class);
		for (Fruit f : Fruit.values()) left.put(f, f.count);
		for (Fruit k : b.known()) if (k != null) left.merge(k, -1, Integer::sum);
		List<Fruit> bag = new ArrayList<>();
		for (Map.Entry<Fruit, Integer> e : left.entrySet()) for (int i = 0; i < e.getValue(); i++) bag.add(e.getKey());
		while (bag.size() < open.size()) bag.add(Fruit.NOTHING);
		Fruit[] deal = bag.toArray(new Fruit[0]);
		int nOpen = open.size();

		// which clues each open square takes part in, so a swap only rechecks those
		List<List<Clue>> cluesOf = new ArrayList<>();
		for (int i = 0; i < nOpen; i++) cluesOf.add(new ArrayList<>());
		for (Clue c : b.clues()) {
			for (int cell : c.cells()) if (slotOf[cell] >= 0) cluesOf.get(slotOf[cell]).add(c);
		}
		Sampler s = new Sampler(b, slotOf, deal, nOpen, new Random(seed));

		boolean fits = false;
		for (int i = 0; i < 400 && !fits; i++) {
			s.shuffle();
			fits = s.violations() == 0;
		}
		if (!fits) fits = s.anneal(30_000);
		if (!fits) {
			// the clues contradict each other (a missed message?): fall back to the bag's odds
			clashOut[0] = true;
			for (int i : open) {
				for (Fruit f : bag) if (!b.blownUp()[i] || f.edible) probs[i][f.ordinal()] += 1.0 / bag.size();
			}
			samplesOut[0] = 0;
			return probs;
		}
		int samples = 0;
		int[][] counts = new int[nOpen][Fruit.values().length];
		for (int step = 0; step < 8_000; step++) {
			s.trySwap(cluesOf);
			if (step >= 1_000 && step % 10 == 0) {
				samples++;
				for (int k = 0; k < nOpen; k++) counts[k][deal[k].ordinal()]++;
			}
		}
		for (int k = 0; k < nOpen; k++) {
			for (int f = 0; f < counts[k].length; f++) probs[open.get(k)][f] = counts[k][f] / (double) samples;
		}
		samplesOut[0] = samples;
		return probs;
	}

	/** Layout sampler: deal[slot] is what open square number slot holds (extra entries are spare). */
	private static final class Sampler {
		final Board b;
		final int[] slotOf;
		final Fruit[] deal;
		final int nOpen;
		final Random rnd;
		final int[] cellOf;

		Sampler(Board b, int[] slotOf, Fruit[] deal, int nOpen, Random rnd) {
			this.b = b;
			this.slotOf = slotOf;
			this.deal = deal;
			this.nOpen = nOpen;
			this.rnd = rnd;
			cellOf = new int[nOpen];
			for (int i = 0; i < CELLS; i++) if (slotOf[i] >= 0) cellOf[slotOf[i]] = i;
		}

		Fruit at(int cell) {
			Fruit k = b.known()[cell];
			if (k != null) return k;
			int slot = slotOf[cell];
			return slot >= 0 ? deal[slot] : Fruit.NOTHING;
		}

		void shuffle() {
			for (int i = deal.length - 1; i > 0; i--) swap(i, rnd.nextInt(i + 1));
		}

		void swap(int i, int j) {
			Fruit t = deal[i];
			deal[i] = deal[j];
			deal[j] = t;
		}

		boolean ok(Clue c) {
			return switch (c) {
				case Bombs m -> {
					int n = 0;
					for (int cell : m.cells()) if (at(cell) == Fruit.BOMB) n++;
					yield n == m.count();
				}
				case NoFruit nf -> {
					for (int cell : nf.cells()) if (at(cell).edible) yield false;
					yield true;
				}
				case Best t -> {
					boolean seen = false;
					for (int cell : t.cells()) {
						Fruit f = at(cell);
						if (!f.edible) continue;
						if (f.rank() > t.fruit().rank()) yield false;
						seen |= f == t.fruit();
					}
					yield seen;
				}
				case Worst a -> {
					boolean seen = false;
					for (int cell : a.cells()) {
						Fruit f = at(cell);
						if (!f.edible) continue;
						if (f.rank() < a.fruit().rank()) yield false;
						seen |= f == a.fruit();
					}
					yield seen;
				}
			};
		}

		boolean slotOk(int slot) {
			return slot >= nOpen || !b.blownUp()[cellOf[slot]] || deal[slot].edible;
		}

		int violations() {
			int v = 0;
			for (Clue c : b.clues()) if (!ok(c)) v++;
			for (int i = 0; i < CELLS; i++) {
				if (slotOf[i] >= 0 && b.blownUp()[i] && !deal[slotOf[i]].edible) v++;
			}
			return v;
		}

		/** Swaps two contents and keeps the swap only if every clue still fits. */
		void trySwap(List<List<Clue>> cluesOf) {
			int i = rnd.nextInt(deal.length), j = rnd.nextInt(deal.length);
			if (i == j || i >= nOpen && j >= nOpen || deal[i] == deal[j]) return;
			swap(i, j);
			if (!slotOk(i) || !slotOk(j) || !cluesOk(cluesOf, i) || !cluesOk(cluesOf, j)) swap(i, j);
		}

		boolean cluesOk(List<List<Clue>> cluesOf, int slot) {
			if (slot >= nOpen) return true;
			for (Clue c : cluesOf.get(slot)) if (!ok(c)) return false;
			return true;
		}

		/** Looks for one layout that fits by swapping towards fewer broken clues. */
		boolean anneal(int steps) {
			int v = violations();
			double temp = 2.0;
			for (int step = 0; step < steps && v > 0; step++) {
				int i = rnd.nextInt(deal.length), j = rnd.nextInt(deal.length);
				if (i == j || deal[i] == deal[j] || i >= nOpen && j >= nOpen) continue;
				swap(i, j);
				int nv = violations();
				if (nv <= v || rnd.nextDouble() < Math.exp((v - nv) / temp)) v = nv;
				else swap(i, j);
				temp = Math.max(0.05, temp * 0.9997);
			}
			return v == 0;
		}
	}

	/** Points a thing is worth if dug now (before the next-dig multiplier). */
	static double value(Fruit f, Board b, double[][] probs, int cell) {
		return switch (f) {
			case APPLE -> 100.0 * (b.applesDug() + 1);
			case CHERRY -> 200.0 + 300.0 * b.cherriesDug();
			case WATERMELON -> 100.0 + 0.5 * nearbyFruitValue(b, probs, cell);
			case BOMB, RUM, NOTHING -> 0;
			default -> f.points;
		};
	}

	/** The average worth of a fruit next to this square (what a watermelon shares). */
	private static double nearbyFruitValue(Board b, double[][] probs, int cell) {
		double value = 0, weight = 0;
		for (int n : neighbours(cell)) {
			if (!b.sand()[n]) continue;
			for (Fruit f : Fruit.values()) {
				if (!f.edible || f == Fruit.WATERMELON) continue;
				double p = probs[n][f.ordinal()];
				value += p * (f == Fruit.APPLE ? 100.0 * (b.applesDug() + 1) : f == Fruit.CHERRY ? 200.0 + 300.0 * b.cherriesDug() : f.points);
				weight += p;
			}
		}
		return weight > 0 ? value / weight : 0;
	}

	private static double expected(Board b, double[][] probs, int cell) {
		double e = 0;
		for (Fruit f : Fruit.values()) {
			double p = probs[cell][f.ordinal()];
			if (p > 0) e += p * value(f, b, probs, cell);
		}
		return e * b.multiplier();
	}

	/** The best square to dig next, with the shovel mode to use, or null when nothing is left to dig. */
	public static Advice advise(Board b, long seed) {
		int[] samples = new int[1];
		boolean[] clash = new boolean[1];
		double[][] probs = beliefs(b, seed, samples, clash);
		List<Integer> candidates = new ArrayList<>();
		for (int i = 0; i < CELLS; i++) if (b.sand()[i]) candidates.add(i);
		double[] bomb = new double[CELLS];
		for (int i = 0; i < CELLS; i++) bomb[i] = probs[i][Fruit.BOMB.ordinal()];
		if (candidates.isEmpty() || b.digsLeft() <= 0) return null;

		// what a wasted dig costs: an average fruit still in the ground
		double avg = 0, weight = 0;
		for (int i : candidates) {
			for (Fruit f : Fruit.values()) {
				if (!f.edible) continue;
				avg += probs[i][f.ordinal()] * value(f, b, probs, i);
				weight += probs[i][f.ordinal()];
			}
		}
		double cost = weight > 0 ? avg / weight : 200;
		boolean more = b.digsLeft() > 1;

		int best = -1;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int i : candidates) {
			double pBomb = probs[i][Fruit.BOMB.ordinal()], pRum = probs[i][Fruit.RUM.ordinal()];
			double score = expected(b, probs, i) - (pBomb + pRum) * cost;
			if (!b.coconut()) {
				double atRisk = 0;
				for (int n : neighbours(i)) {
					if (!b.sand()[n]) continue;
					for (Fruit f : Fruit.values()) if (f.edible) atRisk += probs[n][f.ordinal()] * value(f, b, probs, n);
				}
				score -= pBomb * 0.1 * atRisk;
			}
			if (more) {
				score += (probs[i][Fruit.POMEGRANATE.ordinal()] - probs[i][Fruit.DURIAN.ordinal()]) * 0.5 * cost;
				int hidden = 0;
				for (int n : neighbours(i)) if (b.sand()[n] && b.known()[n] == null) hidden++;
				score += hidden * 12;
				// a halved dig is best spent on a cheap, safe square
				if (b.multiplier() < 1 && pBomb + pRum < 0.15) score = 1_000_000 - expected(b, probs, i);
			}
			if (score > bestScore) {
				bestScore = score;
				best = i;
			}
		}
		double fruitNearby = 0;
		for (int n : neighbours(best)) {
			if (!b.sand()[n] || b.known()[n] != null) continue;
			for (Fruit f : Fruit.values()) if (f.edible) fruitNearby += probs[n][f.ordinal()];
		}
		String shovel = fruitNearby >= 0.5 ? "Anchor" : "Mines";
		return new Advice(best, shovel, bomb[best], expected(b, probs, best), bomb, samples[0], clash[0]);
	}
}
