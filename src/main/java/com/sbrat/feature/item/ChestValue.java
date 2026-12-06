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

	private record Entry(String name, double value) {}

	private static List<Entry> cached = List.of();
	private static double cachedTotal;
	/** In a dungeon reward chest: what opening it costs (NaN anywhere else). */
	private static double cachedCost = Double.NaN;
	private static final Pattern REWARD_CHEST = Pattern.compile("^(wood|gold|diamond|emerald|obsidian|bedrock) chest$");
	private static long cachedAt;

	private ChestValue() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof InventoryScreen) return;
			if (!STORAGE_TITLE.matcher(screen.getTitle().getString()).find()) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mouseX, mouseY, delta) -> draw(container, g));
		});
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;
		if (!c.chestValue || !SkyblockState.inSkyblock()) return;

		long now = System.currentTimeMillis();
		if (now - cachedAt > 500) {
			compute(screen);
			cachedAt = now;
		}
		if (cachedTotal <= 0) return;

		Font font = Minecraft.getInstance().font;
		List<String> lines = new ArrayList<>();
		lines.add("§6Value: §e" + Numbers.coins(cachedTotal));
		if (!Double.isNaN(cachedCost)) { // a dungeon reward chest: what it costs to open, and what's left
			double profit = cachedTotal - cachedCost;
			lines.add("§7Cost: §f" + Numbers.coins(cachedCost));
			lines.add((profit >= 0 ? "§aProfit: +" : "§cLoss: -") + Numbers.coins(Math.abs(profit)));
		}
		for (int i = 0; i < Math.min(c.chestValueTopItems, cached.size()); i++) {
			Entry e = cached.get(i);
			lines.add("§7" + e.name() + " §6" + Numbers.coins(e.value()));
		}
		int width = 0;
		for (String l : lines) width = Math.max(width, font.width(l));
		var acc = (com.sbrat.mixin.ContainerScreenAccessor) screen;
		int left = acc.sbrat$left(), right = left + acc.sbrat$imageWidth();
		boolean leftSide = com.sbrat.feature.item.QuickNav.onRight() || right + 8 + width + 6 > screen.width;
		int x = leftSide ? Math.max(2, left - width - 12) : right + 8;
		int y = acc.sbrat$top();
		int ph = lines.size() * 10 + 6;
		com.sbrat.core.Theme.panel(g, x - 4, y - 3, width + 8, ph, com.sbrat.core.Theme.HUD_BG);
		com.sbrat.core.Theme.outline(g, x - 4, y - 3, width + 8, ph, 0x1CFFFFFF);
		for (String l : lines) {
			g.text(font, l, x, y, 0xFFFFFFFF, false);
			y += 10;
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
		if (huntingBox && !SkyToolsConfig.get().hunting.shardPrices) return;
		Map<String, Double> byName = new HashMap<>();
		double total = 0;
		for (Slot slot : screen.getMenu().slots) {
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
				double v = id.isEmpty() ? com.sbrat.feature.solver.DungeonChests.lineValue(name) : Prices.value(id) * stack.getCount();
				if (Double.isNaN(v) || v <= 0) continue;
				total += v;
				byName.merge(name, v, Double::sum);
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
			byName.merge(SkyblockItems.name(stack), value, Double::sum);
		}
		List<Entry> entries = new ArrayList<>();
		byName.forEach((n, v) -> entries.add(new Entry(n, v)));
		entries.sort((a, b) -> Double.compare(b.value(), a.value()));
		cached = entries;
		cachedTotal = total;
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
