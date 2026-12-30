package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows the total value of an open chest, backpack, ender chest, vault, minion, sack or Hunting Box. */
public final class ChestValue {
	private static final Pattern STORAGE_TITLE = Pattern.compile("(?i)(chest|backpack|vault|minion|sack|storage|hunting box)");
	private static final Pattern SACK_STORED = Pattern.compile("^Stored: ([\\d,.]+[kKmM]?)");

	/** One line of the list: everything with this name, how many there are, and which slots they're in. */
	private record Entry(String name, double value, double amount, List<Integer> slots) {}

	private static final class Group {
		double value, amount;
		final List<Integer> slots = new ArrayList<>();
	}

	private static List<Entry> cached = List.of();
	/** The menu the list was worked out for, so a newly opened chest never shows the last one's list. */
	private static java.lang.ref.WeakReference<Object> cachedMenu = new java.lang.ref.WeakReference<>(null);
	private static double cachedTotal;
	/** In a dungeon reward chest: what opening it costs (NaN anywhere else). */
	private static double cachedCost = Double.NaN;
	private static final Pattern REWARD_CHEST = Pattern.compile("^(wood|gold|diamond|emerald|obsidian|bedrock|paid|free) chest(?: chest)?$");
	private static long cachedAt;

	private ChestValue() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof InventoryScreen) return;
			if (!STORAGE_TITLE.matcher(screen.getTitle().getString()).find()) return;
			if (TradeValue.isTrade(screen.getTitle())) return; // a trade with someone called "Chest..."
			// Chest profit already says all of this for reward chests, after what they cost
			if (SkyToolsConfig.get().solvers.chestProfit && com.sbrat.feature.solver.ContainerSolvers.forTitle(
					com.sbrat.util.Text.strip(screen.getTitle()).trim()) instanceof com.sbrat.feature.solver.DungeonChests.RewardChest) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mouseX, mouseY, delta) -> draw(container, g, mouseX, mouseY));
		});
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;
		if (!c.chestValue || !SkyblockState.inSkyblock()) return;

		long now = System.currentTimeMillis();
		if (now - cachedAt > 500 || cachedMenu.get() != screen.getMenu()) {
			cachedMenu = new java.lang.ref.WeakReference<>(screen.getMenu());
			compute(screen);
			cachedAt = now;
			linesAt = -1;
		}
		if (cachedTotal <= 0) return;

		if (linesAt != c.chestValueTopItems || linesFont != com.sbrat.core.RichText.fontVersion()) write(c.chestValueTopItems);
		int width = linesWidth, firstItem = linesHead;
		List<com.sbrat.core.RichText.Line> lines = written;
		var acc = (com.sbrat.mixin.ContainerScreenAccessor) screen;
		int left = acc.sbrat$left(), right = left + acc.sbrat$imageWidth();
		// past the inventory buttons on that side; a side without any is better
		int buttonsLeft = QuickNav.reach("Left"), buttonsRight = QuickNav.reach("Right");
		boolean leftSide = buttonsRight > 0 && buttonsLeft == 0 || right + buttonsRight + 8 + width + 6 > screen.width;
		int x = leftSide ? Math.max(2, left - buttonsLeft - width - 12) : right + buttonsRight + 8;
		int y = acc.sbrat$top();
		int ph = lines.size() * 10 + 6;
		com.sbrat.core.Theme.hudBox(g, x - 4, y - 3, width + 8, ph);
		// Hovering an item's line lights up the slots it's in.
		int row = mouseX >= x - 4 && mouseX < x + width + 4 && mouseY >= y - 1 ? (mouseY - (y - 1)) / 10 : -1;
		if (row >= firstItem && row < lines.size()) {
			int rowY = y + row * 10;
			g.fill(x - 3, rowY - 1, x + width + 3, rowY + 9, 0x30FFFFFF);
			highlight(screen, g, acc, cached.get(row - firstItem).slots());
		}
		for (com.sbrat.core.RichText.Line l : lines) {
			l.drawKept(g, x, y, 0xFFFFFFFF, false);
			y += 10;
		}
	}

	/** The box's text, how wide it is and how many lines come before the items. Written again when the values, the setting or the font change. */
	private static List<com.sbrat.core.RichText.Line> written = List.of();
	/** {@code linesAt} is how many items the list was written for, -1 if it has to be written again. */
	private static int linesAt = -1, linesFont, linesWidth, linesHead;

	private static void write(int items) {
		Font font = Minecraft.getInstance().font;
		List<String> lines = new ArrayList<>();
		lines.add("§6Value: §e" + Numbers.coins(cachedTotal));
		if (!Double.isNaN(cachedCost)) { // a dungeon reward chest: what it costs to open, and what's left
			double profit = cachedTotal - cachedCost;
			lines.add("§7Cost: §f" + Numbers.coins(cachedCost));
			lines.add((profit >= 0 ? "§aProfit: +" : "§cLoss: -") + Numbers.coins(Math.abs(profit)));
		}
		linesHead = lines.size();
		for (Entry e : cached.subList(0, Math.min(items, cached.size()))) lines.add(line(e.name(), e.amount(), e.value()));
		linesWidth = 0;
		List<com.sbrat.core.RichText.Line> ready = new ArrayList<>(lines.size());
		for (String l : lines) {
			linesWidth = Math.max(linesWidth, font.width(l));
			ready.add(com.sbrat.core.RichText.line(net.minecraft.network.chat.Component.literal(l)));
		}
		written = ready;
		linesAt = items;
		linesFont = com.sbrat.core.RichText.fontVersion();
	}

	/** "Enchanted Diamond x5 1.2M": the amount only when there's more than one. Public for the self-test. */
	public static String line(String name, double amount, double value) {
		String count = amount > 1 ? " §8x" + (amount < 1_000_000 ? Numbers.full(amount) : Numbers.coins(amount)) : "";
		return "§7" + name + count + " §6" + Numbers.coins(value);
	}

	static void highlight(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, com.sbrat.mixin.ContainerScreenAccessor acc, List<Integer> slots) {
		var all = screen.getMenu().slots;
		for (int i : slots) {
			if (i < 0 || i >= all.size()) continue;
			Slot s = all.get(i);
			int sx = acc.sbrat$left() + s.x, sy = acc.sbrat$top() + s.y;
			g.fill(sx, sy, sx + 16, sy + 16, 0x6055FF55);
			com.sbrat.core.Theme.outline(g, sx - 1, sy - 1, 18, 18, 0xFF55FF55);
		}
	}

	private static void compute(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
		boolean sack = title.contains("sack");
		boolean huntingBox = title.contains("hunting box");
		boolean minion = MINION_TITLE.matcher(title).find();
		boolean reward = REWARD_CHEST.matcher(title.trim()).matches();
		cachedCost = Double.NaN;
		cached = List.of(); // never the last chest's numbers
		cachedTotal = 0;
		if (huntingBox && !SkyToolsConfig.get().hunting.shardPrices) return;
		Map<String, Group> byName = new HashMap<>();
		double total = 0;
		List<Slot> menuSlots = screen.getMenu().slots;
		for (int index = 0; index < menuSlots.size(); index++) {
			Slot slot = menuSlots.get(index);
			if (slot.container == mc.player.getInventory()) continue;
			if (minion && !minionStorage(slot.index)) continue; // only what the minion made, not its upgrades or fuel
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			if (reward) { // dungeon reward chest: essence and books are shown as plain lines, the button holds the cost
				String name = SkyblockItems.name(stack).trim();
				if (name.equals("Open Reward Chest")) {
					cachedCost = com.sbrat.feature.solver.DungeonChests.cost(SkyblockItems.lore(stack));
					continue;
				}
				if (name.equals("Close") || name.equals("Go Back") || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("stained_glass_pane")) continue;
				String id = SkyblockItems.priceId(stack);
				double v = com.sbrat.feature.solver.DungeonChests.itemValue(id, name, stack.getCount());
				if (Double.isNaN(v) || v <= 0) continue;
				total += v;
				add(byName, name, v, stack.getCount(), index);
				continue;
			}

			String priceId = SkyblockItems.priceId(stack);
			double amount = stack.getCount();
			if (huntingBox) {
				// the Hunting Box shows one of each shard; how many you own is in the lore
				var owned = com.sbrat.feature.hunting.Shards.owned(stack);
				if (owned == null) continue;
				priceId = owned.getKey();
				amount = owned.getValue();
			} else if (sack) {
				// Sack menus show display items; the real count is in the lore.
				double stored = storedAmount(stack);
				if (stored <= 0) continue;
				amount = stored;
				if (priceId.isEmpty()) priceId = idForName(SkyblockItems.name(stack));
			}
			if (priceId.isEmpty()) continue;
			double each = Prices.value(priceId);
			if (Double.isNaN(each) || each <= 0) continue;
			double value = each * amount;
			// unique gear: add what its applied upgrades are worth (enchants, stars, gems, scrolls…)
			if (!huntingBox && !sack && !SkyblockItems.uuid(stack).isEmpty() && SkyToolsConfig.get().items.estimatedValue) {
				value += com.sbrat.data.ItemValue.estimate(SkyblockItems.customData(stack), priceId).extras();
			}
			total += value;
			add(byName, SkyblockItems.name(stack), value, amount, index);
		}
		List<Entry> entries = new ArrayList<>();
		byName.forEach((n, gr) -> entries.add(new Entry(n, gr.value, gr.amount, List.copyOf(gr.slots))));
		entries.sort((a, b) -> Double.compare(b.value(), a.value()));
		cached = entries;
		cachedTotal = total;
	}

	private static void add(Map<String, Group> byName, String name, double value, double amount, int slot) {
		Group gr = byName.computeIfAbsent(name, n -> new Group());
		gr.value += value;
		gr.amount += amount;
		gr.slots.add(slot);
	}

	/** "Snow Minion XI", "Cobblestone Minion IV"… */
	private static final Pattern MINION_TITLE = Pattern.compile("minion [ivx]+$");

	/** A minion's storage: the 5-wide block on the right of its menu (skin, fuel and upgrades are on the left). Public for the self-test. */
	public static boolean minionStorage(int slot) {
		int row = slot / 9, col = slot % 9;
		return row >= 1 && row <= 4 && col >= 3 && col <= 7;
	}

	private static double storedAmount(ItemStack stack) {
		for (String line : SkyblockItems.lore(stack)) {
			Matcher m = SACK_STORED.matcher(line.trim());
			if (m.find()) return Numbers.parse(m.group(1));
		}
		return 0;
	}

	private static String idForName(String name) {
		return ItemRepo.idByName(name);
	}
}
