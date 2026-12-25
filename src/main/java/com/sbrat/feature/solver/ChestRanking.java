package com.sbrat.feature.solver;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Puts a run's reward chests in order of profit and picks the one to open (and a second one worth a key). */
public final class ChestRanking {
	/** Something in a chest and what you'd get for it: NaN when it has no known price. */
	public record Item(String name, double value) {
		public boolean priced() { return !Double.isNaN(value); }
	}

	/** One reward chest. `slot` is where it is in the open menu (-1 if it isn't in it). */
	public record Chest(String name, int slot, List<Item> items, double cost, boolean opened) {
		/** Most valuable first, the ones without a price last. */
		public Chest {
			items = items.stream().sorted(Comparator.comparingDouble((Item i) -> i.priced() ? -i.value() : Double.MAX_VALUE)).toList();
		}

		public double value() { return items.stream().filter(Item::priced).mapToDouble(Item::value).sum(); }
		public double profit() { return value() - cost; }
		public int unpriced() { return (int) items.stream().filter(i -> !i.priced()).count(); }
	}

	/** Best profit first, with chests you already opened at the end. */
	public final List<Chest> chests;
	/** The chest worth the most after its cost, or null if none makes money. */
	public final Chest best;
	/** The next one, only if it still makes money after paying for a Dungeon Chest Key. Null otherwise. */
	public final Chest second;
	private final double keyPrice;

	/** Dungeon chests: a run gives one, or two with a key that costs `keyPrice`. */
	public ChestRanking(List<Chest> all, double keyPrice) {
		this(all, keyPrice, 2);
	}

	/** `most`: how many chests of one run you can open. */
	public ChestRanking(List<Chest> all, double keyPrice, int most) {
		this.keyPrice = keyPrice;
		List<Chest> sorted = new ArrayList<>(all);
		sorted.sort(Comparator.comparing(Chest::opened).thenComparing(Comparator.comparingDouble(Chest::profit).reversed()));
		chests = List.copyOf(sorted);
		List<Chest> left = chests.stream().filter(c -> !c.opened()).toList();
		int opened = chests.size() - left.size();
		best = opened < most && !left.isEmpty() && left.get(0).profit() > 0 ? left.get(0) : null;
		second = most > 1 && opened == 0 && best != null && left.size() > 1 && left.get(1).profit() > keyPrice ? left.get(1) : null;
	}

	/** What's left of a chest's worth if you open it: the second one also pays for the key. */
	public double shownProfit(Chest c) {
		return c.value() - shownCost(c);
	}

	/** What opening a chest costs, with the key for the second one. */
	public double shownCost(Chest c) {
		return c == second ? c.cost() + keyPrice : c.cost();
	}

	/** The chest with this name, or null. */
	public Chest named(String name) {
		return chests.stream().filter(c -> c.name().equals(name)).findFirst().orElse(null);
	}
}
