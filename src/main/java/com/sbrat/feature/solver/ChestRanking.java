package com.sbrat.feature.solver;

import com.sbrat.util.Numbers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Puts dungeon reward chests in order of profit and picks the one to open (and a second one worth a key). */
public final class ChestRanking {
	/**
	 * One reward chest. `slot` is where it is in the open menu (-1 if it isn't in it), `unpriced` how many of its
	 * items have no known price and so aren't counted.
	 */
	public record Chest(String name, int slot, double value, double cost, int unpriced, boolean opened) {
		public double profit() { return value - cost; }
	}

	/** One line of the list next to the menu. */
	public record Line(String text, int slot) {}

	/** Best profit first, with chests you already opened at the end. */
	public final List<Chest> chests;
	/** The chest worth the most after its cost, or null if none makes money. */
	public final Chest best;
	/** The next one, only if it still makes money after paying for a Dungeon Chest Key. Null otherwise. */
	public final Chest second;

	public ChestRanking(List<Chest> all, double keyPrice) {
		List<Chest> sorted = new ArrayList<>(all);
		sorted.sort(Comparator.comparing(Chest::opened).thenComparing(Comparator.comparingDouble(Chest::profit).reversed()));
		chests = List.copyOf(sorted);
		List<Chest> left = chests.stream().filter(c -> !c.opened()).toList();
		int opened = chests.size() - left.size();
		// A run gives one chest, or two with a key.
		best = opened < 2 && !left.isEmpty() && left.get(0).profit() > 0 ? left.get(0) : null;
		second = opened == 0 && best != null && left.size() > 1 && left.get(1).profit() > keyPrice ? left.get(1) : null;
	}

	public List<Line> lines() {
		List<Line> out = new ArrayList<>();
		for (Chest c : chests) {
			String text;
			if (c.opened()) text = "§8" + c.name() + " (opened)";
			else {
				text = (c == best ? "§a§l" : c == second ? "§e" : "§7") + c.name() + "§r " + signed(c.profit());
				if (c == best) text += " §a← best";
				else if (c == second) text += " §e← worth a key";
				if (c.unpriced() > 0) text += " §8(" + c.unpriced() + " unpriced)";
			}
			out.add(new Line(text, c.slot()));
		}
		return out;
	}

	/** "+1.2M" in green or "-300K" in red. */
	private static String signed(double profit) {
		return (profit >= 0 ? "§a+" : "§c-") + Numbers.coins(Math.abs(profit));
	}
}
