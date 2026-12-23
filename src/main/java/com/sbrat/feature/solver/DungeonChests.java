package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.solver.ChestRanking.Chest;
import com.sbrat.feature.solver.ContainerSolver.Board;
import com.sbrat.feature.solver.ContainerSolver.Cell;
import com.sbrat.feature.solver.ContainerSolver.Overlay;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon chest profit: what each reward chest is worth minus what it costs to open (coins + a Dungeon
 * Chest Key when needed). Chests are listed next to the menu with the best one marked; in Croesus it's also
 * outlined green, and a second one yellow if it's worth a key. Kuudra's
 * Free / Paid Chest shows its profit too, counting what the Kuudra key costs to make.
 */
public final class DungeonChests {
	private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence(?: x(\\d+))?$");
	private static final Pattern AMOUNT = Pattern.compile("^(.+?) x(\\d+)$");
	private static final Pattern BOOK = Pattern.compile("^(?:Enchanted Book \\()?(.+?) ([IVX]+)\\)?$");
	private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
	private static final Pattern CHEST_NAME = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$");

	private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+)$");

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
		Matcher pet = PET.matcher(line);
		if (pet.matches()) {
			// The lore's text doesn't say the rarity: count the cheaper of epic and legendary.
			String type = pet.group(1).toUpperCase(Locale.ROOT).replace(' ', '_');
			double epic = Prices.lowestBin(type + ";3"), legendary = Prices.lowestBin(type + ";4");
			return Double.isNaN(epic) ? legendary : Double.isNaN(legendary) ? epic : Math.min(epic, legendary);
		}
		Matcher b = BOOK.matcher(line);
		if (b.matches()) {
			int level = Numbers.roman(b.group(2));
			String base = b.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("-", "_").replace("'", "");
			if (base.equals("DUPLEX")) base = "ULTIMATE_REITERATE"; // its old name, still used by the bazaar
			for (String candidate : new String[]{"ENCHANTMENT_" + base + "_" + level, "ENCHANTMENT_ULTIMATE_" + base + "_" + level}) {
				double v = Prices.value(candidate);
				if (!Double.isNaN(v)) return v * amount;
			}
		}
		return Double.NaN;
	}

	/** What a chest holds: its total value, and how many of its items have no known price. */
	public record Contents(double value, int unpriced) {}

	/** Value of a Croesus chest from its lore's "Contents" section. */
	public static Contents contents(List<String> lore) {
		double total = 0;
		int unpriced = 0;
		boolean in = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Contents")) { in = true; continue; }
			if (!in) continue;
			if (line.isEmpty() || line.equals("Cost")) break;
			double v = lineValue(line);
			if (Double.isNaN(v)) unpriced++;
			else total += v;
		}
		return new Contents(total, unpriced);
	}

	/** Whether a Croesus chest was opened already. Public for the self-test. */
	public static boolean opened(List<String> lore) {
		return lore.stream().anyMatch(l -> l.trim().toLowerCase(Locale.ROOT).startsWith("already opened"));
	}

	/** Without prices every chest would look like a loss, so nothing is shown until they're here. */
	private static boolean pricesReady() {
		return Prices.bazaarCount() > 0 && Prices.binCount() > 0;
	}

	/** "Catacombs - Floor VII" style menus: one chest head per reward chest. */
	public static final class Croesus extends ContainerSolver {
		private ChestRanking ranking;

		public Croesus() { super("Croesus chests", "^(?:Master Mode )?(?:The )?Catacombs - Flo.*$"); }

		@Override public boolean enabled() { return on(); }

		@Override public void reset() { ranking = null; }

		@Override
		public void tick(Board board) {
			ranking = null;
			if (!pricesReady()) return;
			List<Chest> chests = new ArrayList<>();
			for (int i = 0; i < board.size(); i++) {
				Cell s = board.get(i);
				if (s.isEmpty()) continue;
				Matcher name = CHEST_NAME.matcher(s.name());
				if (!name.matches()) continue;
				List<String> lore = s.lore();
				if (lore.stream().noneMatch(l -> l.trim().equals("Contents"))) continue;
				Contents c = contents(lore);
				chests.add(new Chest(name.group(1), i, c.value(), cost(lore), c.unpriced(), opened(lore)));
			}
			ranking = new ChestRanking(chests, keyPrice());
		}

		@Override
		public void draw(Board board, Overlay out) {
			ChestRanking r = ranking;
			if (r == null || r.chests.isEmpty()) return;
			for (Chest c : r.chests) {
				if (c.opened()) continue;
				double p = c.profit();
				out.smallLabel(c.slot(), (p >= 0 ? "+" : "-") + Numbers.coins(Math.abs(p)), p >= 0 ? 0xFF55FF55 : 0xFFFF5555);
			}
			if (r.best != null) out.mark(r.best.slot(), 0x8055FF55);
			if (r.second != null) out.mark(r.second.slot(), 0x60FFFF55);
			out.panel("§6Chest profit", r.lines());
		}
	}

	/** What one item in a reward chest menu is worth (NaN if unknown). `id` is its price ID, "" if it has none. */
	public static double itemValue(String id, String name, int count) {
		if (id.isEmpty() || name.contains("Essence")) {
			// "Wither Essence x20" has the amount in its name, otherwise it's the stack's size
			return lineValue(name) * (AMOUNT.matcher(name).matches() ? 1 : count);
		}
		return Prices.value(id) * count;
	}

	/** What the items shown in a reward chest menu are worth (everything except the buttons and glass). */
	static Contents items(Board board) {
		double value = 0;
		int unpriced = 0;
		for (int i = 0; i < board.size(); i++) {
			Cell s = board.get(i);
			if (s.isEmpty() || ContainerSolver.path(s).endsWith("_stained_glass_pane")) continue;
			String name = s.name();
			if (name.equals("Open Reward Chest") || name.equals("Close") || name.equals("Go Back")
					|| name.startsWith("Reroll")) continue;
			String id = s.stack().isEmpty() ? "" : SkyblockItems.priceId(s.stack());
			double v = itemValue(id, name, s.count());
			if (!Double.isNaN(v)) value += v;
			else if (!id.isEmpty()) unpriced++;
		}
		return new Contents(value, unpriced);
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

	/**
	 * The chests at the end of a run: profit shown on the "Open Reward Chest" button, and a list of every chest
	 * you've looked at this run with the best one marked.
	 */
	public static final class RewardChest extends ContainerSolver {
		private final Map<String, Chest> seen = new LinkedHashMap<>();
		/** The dungeon the seen chests belong to: a new world means a new run. */
		private WeakReference<Object> world = new WeakReference<>(null);
		/** The chest whose open button you pressed. */
		private String pressed = "";

		public RewardChest() { super("Reward chest", "^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock) Chest$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void start() {
			pressed = "";
			Object level = Minecraft.getInstance().level;
			if (world.get() != level) {
				seen.clear();
				world = new WeakReference<>(level);
			}
		}

		@Override
		public void clicked(int slot, int mouseButton, Board board) {
			int open = button(board);
			if (open >= 0 && slot == open) pressed = groups[0];
		}

		@Override
		public void tick(Board board) {
			int button = button(board);
			if (button < 0 || !pricesReady()) return;
			Contents c = items(board);
			seen.put(groups[0], new Chest(groups[0], -1, c.value(), cost(board.get(button).lore()), c.unpriced(), pressed.equals(groups[0])));
		}

		@Override
		public void draw(Board board, Overlay out) {
			int button = button(board);
			Chest here = seen.get(groups[0]);
			if (button < 0 || here == null) return;
			showProfit(out, button, here.profit());
			if (seen.size() > 1) {
				out.panel("§6Chests you've checked", new ChestRanking(List.copyOf(seen.values()), keyPrice()).lines());
			}
		}
	}

	// ---------------------------------------------------------------- Kuudra

	/** Kuudra key names in the chest's "Cost" lore -> {coins Elle charges, red sand / mycelium needed}. */
	private static final Map<String, int[]> KUUDRA_KEYS = Map.of(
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
			if (!pricesReady()) return;
			showProfit(out, button, items(board).value() - kuudraCost(board.get(button).lore()));
		}
	}
}
