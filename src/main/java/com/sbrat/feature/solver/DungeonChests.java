package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.solver.ContainerSolver.Board;
import com.sbrat.feature.solver.ContainerSolver.Cell;
import com.sbrat.feature.solver.ContainerSolver.Overlay;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon chest profit: what each reward chest is worth minus what it costs to open (coins + a Dungeon
 * Chest Key when needed). In Croesus the best chest is outlined green and the next one yellow. Kuudra's
 * Free / Paid Chest shows its profit too, counting what the Kuudra key costs to make.
 */
public final class DungeonChests {
	private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence(?: x(\\d+))?$");
	private static final Pattern AMOUNT = Pattern.compile("^(.+?) x(\\d+)$");
	private static final Pattern BOOK = Pattern.compile("^(?:Enchanted Book \\()?(.+?) ([IVX]+)\\)?$");
	private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
	private static final Pattern CHEST_NAME = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$");

	private DungeonChests() {}

	static boolean on() {
		return SkyToolsConfig.get().solvers.chestProfit;
	}

	/** Coins to open a chest, from its "Cost" lore (coins and/or a Dungeon Chest Key). Public for the self-test. */
	public static double cost(List<String> lore) {
		double total = 0;
		boolean inCost = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Cost")) { inCost = true; continue; }
			if (!inCost) continue;
			if (line.isEmpty()) break;
			Matcher m = COINS.matcher(line);
			if (m.find()) total += Numbers.parse(m.group(1));
			else if (line.startsWith("Dungeon Chest Key")) total += keyPrice();
		}
		return total;
	}

	static double keyPrice() {
		var bz = Prices.bazaar("DUNGEON_CHEST_KEY");
		return bz != null && bz.instaBuy() > 0 ? bz.instaBuy() : 0;
	}

	/** What one line of a chest's "Contents" is worth (NaN if unknown). Public for the self-test. */
	public static double lineValue(String line) {
		line = line.trim();
		Matcher e = ESSENCE.matcher(line);
		if (e.matches()) {
			int n = e.group(2) == null ? 1 : Integer.parseInt(e.group(2));
			double each = Prices.value("ESSENCE_" + e.group(1).toUpperCase(Locale.ROOT));
			return Double.isNaN(each) ? Double.NaN : each * n;
		}
		int amount = 1;
		Matcher a = AMOUNT.matcher(line);
		if (a.matches()) {
			line = a.group(1);
			amount = Integer.parseInt(a.group(2));
		}
		String id = ItemRepo.idByName(line);
		if (!id.isEmpty()) {
			double v = Prices.value(id);
			if (!Double.isNaN(v)) return v * amount;
		}
		Matcher b = BOOK.matcher(line);
		if (b.matches()) {
			int level = Numbers.roman(b.group(2));
			String base = b.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("-", "_").replace("'", "");
			for (String candidate : new String[]{"ENCHANTMENT_" + base + "_" + level, "ENCHANTMENT_ULTIMATE_" + base + "_" + level}) {
				double v = Prices.value(candidate);
				if (!Double.isNaN(v)) return v * amount;
			}
		}
		return Double.NaN;
	}

	/** Value of a Croesus chest from its lore's "Contents" section. */
	public static double contentsValue(List<String> lore) {
		double total = 0;
		boolean in = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Contents")) { in = true; continue; }
			if (!in) continue;
			if (line.isEmpty()) break;
			double v = lineValue(line);
			if (!Double.isNaN(v)) total += v;
		}
		return total;
	}

	/** "Catacombs - Floor VII" style menus: one chest head per reward chest. */
	public static final class Croesus extends ContainerSolver {
		public Croesus() { super("Croesus chests", "^(?:Master Mode )?(?:The )?Catacombs - Flo.*$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			int best = -1, second = -1;
			double bestP = 0, secondP = 0;
			double[] profit = new double[board.size()];
			boolean[] chest = new boolean[board.size()];
			for (int i = 0; i < board.size(); i++) {
				Cell s = board.get(i);
				if (s.isEmpty() || !CHEST_NAME.matcher(s.name()).matches()) continue;
				List<String> lore = s.lore();
				if (lore.stream().noneMatch(l -> l.trim().equals("Contents"))) continue;
				chest[i] = true;
				profit[i] = contentsValue(lore) - cost(lore);
				if (profit[i] > bestP) {
					second = best; secondP = bestP;
					best = i; bestP = profit[i];
				} else if (profit[i] > secondP) {
					second = i; secondP = profit[i];
				}
			}
			for (int i = 0; i < board.size(); i++) {
				if (!chest[i]) continue;
				String p = (profit[i] >= 0 ? "+" : "-") + Numbers.coins(Math.abs(profit[i]));
				out.label(i, p, profit[i] >= 0 ? 0xFF55FF55 : 0xFFFF5555);
			}
			if (best >= 0) out.mark(best, 0x8055FF55);
			// A second chest only pays off if it's worth more than the key it costs.
			if (second >= 0 && secondP > keyPrice()) out.mark(second, 0x60FFFF55);
		}
	}

	/** What the items shown in a reward chest menu are worth (everything except the buttons and glass). */
	static double itemsValue(Board board) {
		double value = 0;
		for (int i = 0; i < board.size(); i++) {
			Cell s = board.get(i);
			if (s.isEmpty() || ContainerSolver.path(s).endsWith("_stained_glass_pane")) continue;
			String name = s.name();
			if (name.equals("Open Reward Chest") || name.equals("Close") || name.equals("Go Back")
					|| name.startsWith("Reroll")) continue;
			String id = s.stack().isEmpty() ? "" : SkyblockItems.priceId(s.stack());
			double v = id.isEmpty() || name.contains("Essence") ? lineValue(name) : Prices.value(id) * s.count();
			if (!Double.isNaN(v)) value += v;
		}
		return value;
	}

	static int button(Board board) {
		for (int i = 0; i < board.size(); i++) {
			if (board.get(i).name().equals("Open Reward Chest")) return i;
		}
		return -1;
	}

	static void showProfit(Overlay out, int button, double profit) {
		out.mark(button, profit >= 0 ? 0x6055FF55 : 0x60FF5555);
		out.label(button, (profit >= 0 ? "+" : "-") + Numbers.coins(Math.abs(profit)), profit >= 0 ? 0xFF55FF55 : 0xFFFF5555);
	}

	/** The chest you open at the end of a run: profit shown on the "Open Reward Chest" button. */
	public static final class RewardChest extends ContainerSolver {
		public RewardChest() { super("Reward chest", "^(?:Wood|Gold|Diamond|Emerald|Obsidian|Bedrock) Chest$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			int button = button(board);
			if (button < 0) return;
			showProfit(out, button, itemsValue(board) - cost(board.get(button).lore()));
		}
	}

	// ---------------------------------------------------------------- Kuudra

	/** Kuudra key names in the chest's "Cost" lore -> {coins Elle charges, red sand / mycelium needed}. */
	private static final java.util.Map<String, int[]> KUUDRA_KEYS = java.util.Map.of(
			"Kuudra Key", new int[]{200_000, 2},
			"Hot Kuudra Key", new int[]{400_000, 4},
			"Burning Kuudra Key", new int[]{750_000, 16},
			"Fiery Kuudra Key", new int[]{1_500_000, 40},
			"Infernal Kuudra Key", new int[]{3_000_000, 80});

	/**
	 * What a Kuudra key costs to make: Elle's coins, 2 Corrupted Nether Stars and Enchanted Red Sand or Mycelium
	 * (whichever is cheaper). 0 if the name isn't a key. Public for the self-test.
	 */
	public static double kuudraKeyPrice(String name) {
		int[] k = KUUDRA_KEYS.get(name.trim());
		if (k == null) return 0;
		double star = Prices.value("CORRUPTED_NETHER_STAR");
		double sand = Prices.value("ENCHANTED_RED_SAND"), myc = Prices.value("ENCHANTED_MYCELIUM");
		double ingredient = Double.isNaN(sand) ? myc : Double.isNaN(myc) ? sand : Math.min(sand, myc);
		return k[0] + (Double.isNaN(star) ? 0 : 2 * star) + (Double.isNaN(ingredient) ? 0 : k[1] * ingredient);
	}

	/** Coins to open a Kuudra chest: its key (from the "Cost" lore), plus any coins listed. Public for the self-test. */
	public static double kuudraCost(List<String> lore) {
		double total = cost(lore);
		boolean inCost = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Cost")) { inCost = true; continue; }
			if (!inCost) continue;
			if (line.isEmpty()) break;
			total += kuudraKeyPrice(line);
		}
		return total;
	}

	/** Kuudra's Free / Paid Chest (Hypixel sometimes writes "Paid Chest Chest"): profit on the open button. */
	public static final class KuudraChest extends ContainerSolver {
		public KuudraChest() { super("Kuudra chest", "^(?:Paid|Free) Chest(?: Chest)?$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			int button = button(board);
			if (button < 0) return;
			showProfit(out, button, itemsValue(board) - kuudraCost(board.get(button).lore()));
		}
	}
}
