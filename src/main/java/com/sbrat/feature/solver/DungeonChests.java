package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.solver.ChestRanking.Chest;
import com.sbrat.feature.solver.ChestRanking.Item;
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
 * Reward chest profit, for dungeons and Kuudra: what each chest's contents sell for (see {@link ChestPrices}) minus
 * what it costs to open: coins, a Dungeon Chest Key, or a Kuudra key at what it costs to make. The chests are ranked
 * in a box next to the menu ({@link ChestPanel}); in Croesus the best one is also outlined green, and a second one
 * yellow if it's worth a key.
 */
public final class DungeonChests {
	private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence(?: x(\\d+))?$");
	private static final Pattern AMOUNT = Pattern.compile("^(.+?) x(\\d+)$");
	private static final Pattern BOOK = Pattern.compile("^(?:Enchanted Book \\()?(.+?) ([IVX]+)\\)?$");
	private static final Pattern COINS = Pattern.compile("^([\\d,]+) Coins$");
	private static final Pattern CHEST_NAME = Pattern.compile("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock|Free|Paid)(?: Chest){0,2}$");
	private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+)$");

	private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

	private DungeonChests() {}

	static boolean on() {
		return SkyToolsConfig.get().solvers.chestProfit;
	}

	/** Coins to open a chest, from its "Cost" lore: coins, a Dungeon Chest Key and/or a Kuudra key. Public for the self-test. */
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
			else total += kuudraKeyPrice(line);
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
			double each = ChestPrices.each("ESSENCE_" + e.group(1).toUpperCase(Locale.ROOT));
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
			double v = ChestPrices.each(id);
			if (!Double.isNaN(v)) return v * amount;
		}
		Matcher pet = PET.matcher(line);
		if (pet.matches()) {
			// The lore's text doesn't say the rarity: count the cheaper of epic and legendary.
			String type = pet.group(1).toUpperCase(Locale.ROOT).replace(' ', '_');
			double epic = ChestPrices.each(type + ";3"), legendary = ChestPrices.each(type + ";4");
			return Double.isNaN(epic) ? legendary : Double.isNaN(legendary) ? epic : Math.min(epic, legendary);
		}
		Matcher b = BOOK.matcher(line);
		if (b.matches()) {
			int level = Numbers.roman(b.group(2));
			String base = b.group(1).toUpperCase(Locale.ROOT).replace(' ', '_').replace("-", "_").replace("'", "");
			if (base.equals("DUPLEX")) base = "ULTIMATE_REITERATE"; // its old name, still used by the bazaar
			for (String candidate : new String[]{"ENCHANTMENT_" + base + "_" + level, "ENCHANTMENT_ULTIMATE_" + base + "_" + level}) {
				double v = ChestPrices.each(candidate);
				if (!Double.isNaN(v)) return v * amount;
			}
		}
		return Double.NaN;
	}

	/** Whether this isn't counted because you turned essence off. */
	private static boolean skipped(String name) {
		return !SkyToolsConfig.get().solvers.chestEssence && ESSENCE.matcher(name.trim()).matches();
	}

	/** "Enchanted Book (Soul Eater I)" -> "Soul Eater I". */
	private static String plainName(String line) {
		return line.startsWith("Enchanted Book (") && line.endsWith(")") ? line.substring(16, line.length() - 1) : line;
	}

	/** What a Croesus chest holds, from its lore's "Contents" section. Public for the self-test. */
	public static List<Item> contents(List<String> lore) {
		List<Item> items = new ArrayList<>();
		boolean in = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Contents")) { in = true; continue; }
			if (!in) continue;
			if (line.isEmpty() || line.equals("Cost")) break;
			if (!skipped(line)) items.add(new Item(plainName(line), lineValue(line)));
		}
		return items;
	}

	/** Whether a Croesus chest was opened already. Public for the self-test. */
	public static boolean opened(List<String> lore) {
		return lore.stream().anyMatch(l -> l.trim().toLowerCase(Locale.ROOT).startsWith("already opened"));
	}

	/** Without prices every chest would look like a loss, so nothing is shown until they're here. */
	private static boolean pricesReady() {
		return Prices.bazaarCount() > 0 && Prices.binCount() > 0;
	}

	/** The chests of the run you're on, or the one you opened from Croesus, as far as you've seen them. */
	private static final Map<String, Chest> RUN = new LinkedHashMap<>();
	/** The world those are from: another one means another run. */
	private static WeakReference<Object> runWorld = new WeakReference<>(null);

	/** What a run's chests make: the opened ones together, or the best one while none is open yet. */
	public record RunProfit(String chest, double profit, boolean opened) {}

	/** For the run you're on, from the chests you've looked into; null before that. */
	public static RunProfit runProfit() {
		if (runWorld.get() != Minecraft.getInstance().level) return null;
		return runProfit(List.copyOf(RUN.values()), keyPrice());
	}

	/** Public for the tests. */
	public static RunProfit runProfit(List<Chest> chests, double keyPrice) {
		if (chests.isEmpty()) return null;
		List<Chest> opened = chests.stream().filter(Chest::opened).toList();
		if (opened.isEmpty()) {
			Chest best = new ChestRanking(chests, keyPrice).chests.getFirst();
			return new RunProfit(best.name(), best.profit(), false);
		}
		return new RunProfit(String.join(" + ", opened.stream().map(Chest::name).toList()),
				opened.stream().mapToDouble(Chest::profit).sum(), true);
	}

	/** A run opened from Croesus ("Catacombs - Floor VII", "Kuudra - Infernal"): one chest head per reward chest. */
	public static final class Croesus extends ContainerSolver {
		private ChestRanking ranking;

		public Croesus() { super("Croesus chests", "^(?:Master Mode )?(?:The )?(?:Catacombs - Flo|(Kuudra) - ).*$"); }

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
				chests.add(new Chest(name.group(1), i, contents(lore), cost(lore), opened(lore)));
			}
			ranking = new ChestRanking(chests, keyPrice(), groups[0] == null ? 2 : 1);
			if (chests.isEmpty()) return;
			// Opening one of them shows its own menu: that one ranks the whole run too.
			RUN.clear();
			for (Chest c : chests) RUN.put(c.name(), new Chest(c.name(), -1, c.items(), c.cost(), c.opened()));
			runWorld = new WeakReference<>(Minecraft.getInstance().level);
		}

		@Override
		public void draw(Board board, Overlay out) {
			ChestRanking r = ranking;
			if (r == null || r.chests.isEmpty()) return;
			if (r.best != null) out.mark(r.best.slot(), 0x8055FF55);
			if (r.second != null) out.mark(r.second.slot(), 0x60FFFF55);
			out.chests = new ChestPanel.Data("Chest profit", r, "");
		}
	}

	/** Croesus's list of runs: ones with nothing opened yet are outlined, finished ones are dimmed. */
	public static final class CroesusRuns extends ContainerSolver {
		public CroesusRuns() { super("Croesus runs", "^Croesus$"); }

		@Override public boolean enabled() { return SkyToolsConfig.get().solvers.croesusRuns; }

		/** 1: no chest opened yet, -1: nothing left to open, 0: anything else. Public for the self-test. */
		public static int state(List<String> lore) {
			for (String raw : lore) {
				String line = raw.trim().toLowerCase(Locale.ROOT);
				if (line.startsWith("no chests opened")) return 1;
				if (line.startsWith("no more chests to open")) return -1;
			}
			return 0;
		}

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < board.size(); i++) {
				Cell s = board.get(i);
				if (s.isEmpty() || ContainerSolver.path(s).endsWith("_stained_glass_pane")) continue;
				int state = state(s.lore());
				if (state > 0) out.mark(i, 0x4055FF55);
				else if (state < 0) out.tint(i, 0x80101018);
			}
		}
	}

	/** What one item in a reward chest menu is worth (NaN if unknown). `id` is its price ID, "" if it has none. */
	public static double itemValue(String id, String name, int count) {
		if (id.isEmpty() || name.contains("Essence")) {
			// "Wither Essence x20" has the amount in its name, otherwise it's the stack's size
			return lineValue(name) * (AMOUNT.matcher(name).matches() ? 1 : count);
		}
		return ChestPrices.each(id) * count;
	}

	/** What a reward chest's own menu holds (everything except the buttons and glass). */
	static List<Item> items(Board board) {
		List<Item> items = new ArrayList<>();
		for (int i = 0; i < board.size(); i++) {
			Cell s = board.get(i);
			if (s.isEmpty() || ContainerSolver.path(s).endsWith("_stained_glass_pane")) continue;
			String name = s.name();
			if (name.equals("Open Reward Chest") || name.equals("Close") || name.equals("Go Back")
					|| name.startsWith("Reroll")) continue;
			String id = s.stack().isEmpty() ? "" : SkyblockItems.priceId(s.stack());
			double value = itemValue(id, name, s.count());
			if (skipped(name) || id.isEmpty() && Double.isNaN(value)) continue; // not an item
			if (name.equals("Enchanted Book")) name = bookName(id);
			boolean counted = s.count() == 1 || AMOUNT.matcher(name).matches();
			items.add(new Item(counted ? name : name + " x" + s.count(), value));
		}
		return items;
	}

	/** "ENCHANTMENT_ULTIMATE_WISE_1" -> "Ultimate Wise I": an open chest calls every book "Enchanted Book". Public for the tests. */
	public static String bookName(String id) {
		if (!id.startsWith("ENCHANTMENT_")) return "Enchanted Book";
		id = id.replace("ULTIMATE_REITERATE", "DUPLEX");
		StringBuilder out = new StringBuilder();
		for (String w : id.substring("ENCHANTMENT_".length()).split("_")) {
			if (w.isEmpty()) continue;
			if (!out.isEmpty()) out.append(' ');
			int level = w.length() == 1 ? w.charAt(0) - '0' : w.equals("10") ? 10 : 0;
			if (level >= 1 && level <= 10) out.append(ROMAN[level - 1]);
			else out.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
		}
		return out.toString();
	}

	static int button(Board board) {
		for (int i = 0; i < board.size(); i++) {
			if (board.get(i).name().equals("Open Reward Chest")) return i;
		}
		return -1;
	}

	/**
	 * A chest's own menu at the end of a run: the "Open Reward Chest" button turns green or red, with a box with what's in it
	 * and every chest you've looked at this run, the best one marked.
	 */
	public static class RewardChest extends ContainerSolver {
		/** The chest whose open button you pressed. */
		private String pressed = "";
		/** How many chests you can open. */
		private final int most;

		public RewardChest() { this("Reward chest", "^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock) Chest$", 2); }

		RewardChest(String name, String title, int most) {
			super(name, title);
			this.most = most;
		}

		@Override public boolean enabled() { return on(); }

		@Override
		public void start() {
			pressed = "";
			Object level = Minecraft.getInstance().level;
			if (runWorld.get() != level) {
				RUN.clear();
				runWorld = new WeakReference<>(level);
			}
		}

		@Override
		public void clicked(int slot, int mouseButton, Board board) {
			int open = button(board);
			if (open < 0 || slot != open) return;
			pressed = groups[0];
			// the menu closes right after, so note it now
			RUN.computeIfPresent(pressed, (name, c) -> new Chest(name, c.slot(), c.items(), c.cost(), true));
		}

		@Override
		public void tick(Board board) {
			int button = button(board);
			if (button < 0 || !pricesReady()) return;
			RUN.put(groups[0], new Chest(groups[0], -1, items(board), cost(board.get(button).lore()), pressed.equals(groups[0])));
		}

		@Override
		public void draw(Board board, Overlay out) {
			int button = button(board);
			Chest here = RUN.get(groups[0]);
			if (button < 0 || here == null) return;
			out.mark(button, here.profit() >= 0 ? 0x6055FF55 : 0x60FF5555);
			out.chests = new ChestPanel.Data(RUN.size() > 1 ? "Chests this run" : "Chest profit",
					new ChestRanking(List.copyOf(RUN.values()), keyPrice(), most), groups[0]);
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
		double star = buyPrice("CORRUPTED_NETHER_STAR");
		double sand = buyPrice("ENCHANTED_RED_SAND"), myc = buyPrice("ENCHANTED_MYCELIUM");
		double ingredient = Double.isNaN(sand) ? myc : Double.isNaN(myc) ? sand : Math.min(sand, myc);
		return k[0] + (Double.isNaN(star) ? 0 : 2 * star) + (Double.isNaN(ingredient) ? 0 : k[1] * ingredient);
	}

	private static double buyPrice(String id) {
		var bz = Prices.bazaar(id);
		return bz != null && bz.instaBuy() > 0 ? bz.instaBuy() : Prices.value(id);
	}

	/** Kuudra's Free / Paid Chest (Hypixel sometimes writes "Paid Chest Chest"). You open one of the two. */
	public static final class KuudraChest extends RewardChest {
		public KuudraChest() { super("Kuudra chest", "^(Paid|Free) Chest(?: Chest)?$", 1); }
	}
}
