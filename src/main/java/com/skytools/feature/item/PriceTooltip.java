package com.skytools.feature.item;

import com.skytools.config.SkyToolsConfig;
import com.skytools.data.Prices;
import com.skytools.util.Numbers;
import com.skytools.util.SkyblockItems;
import com.skytools.util.SkyblockState;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds prices to item tooltips: bazaar, lowest BIN (Coflnet), NPC, SkyBlock ID,
 * and in the auction house how a listing compares to the lowest BIN.
 * Also remembers the last hovered item for hotkeys (wiki / price lookup).
 */
public final class PriceTooltip {
	private static final Pattern AH_PRICE = Pattern.compile("^(Buy it now|Starting bid|Top bid): ([\\d,]+) coins");

	private static ItemStack lastHovered = ItemStack.EMPTY;
	private static long lastHoveredAt;

	private PriceTooltip() {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			lastHovered = stack;
			lastHoveredAt = System.currentTimeMillis();
			if (SkyblockState.inSkyblock()) append(stack, lines);
		});
	}

	/** The item under the mouse in the last few frames, or EMPTY. */
	public static ItemStack hovered() {
		return System.currentTimeMillis() - lastHoveredAt < 250 ? lastHovered : ItemStack.EMPTY;
	}

	private static void append(ItemStack stack, List<Component> lines) {
		String id = SkyblockItems.skyblockId(stack);
		if (id.isEmpty()) return;
		appendPrices(id, SkyblockItems.priceId(stack), stack.getCount(), () -> SkyblockItems.lore(stack), lines);
	}

	/** Adds the price lines for an item; split out from the stack version so it can be self-tested. */
	public static void appendPrices(String id, String priceId, int count, java.util.function.Supplier<List<String>> lore,
									List<Component> lines) {
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;

		boolean addedHeader = false;
		if (c.tooltipBazaar) {
			Prices.Bazaar bz = Prices.bazaar(priceId);
			if (bz != null) {
				lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("Bazaar Buy: ", bz.instaBuy(), count, c.tooltipStackTotal));
				lines.add(price("Bazaar Sell: ", bz.instaSell(), count, c.tooltipStackTotal));
			}
		}
		if (c.tooltipLowestBin) {
			double bin = Prices.lowestBin(priceId);
			if (!Double.isNaN(bin)) {
				if (!addedHeader) lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("Lowest BIN: ", bin, count, c.tooltipStackTotal));
				if (c.ahComparison && inAuctionHouse()) {
					Component cmp = compareToBin(lore.get(), count, bin);
					if (cmp != null) lines.add(cmp);
				}
			}
		}
		if (c.tooltipNpc) {
			double npc = Prices.npc(id);
			if (npc > 0) {
				if (!addedHeader) lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("NPC Sell: ", npc, count, c.tooltipStackTotal));
			}
		}
		if (c.tooltipSkyblockId) {
			lines.add(Component.literal("ID: " + priceId).withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	private static Component price(String label, double each, int count, boolean showTotal) {
		MutableComponent line = Component.literal(label).withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(each)).withStyle(ChatFormatting.GOLD));
		if (showTotal && count > 1) {
			line.append(Component.literal(" (" + Numbers.coins(each * count) + " for " + count + ")")
					.withStyle(ChatFormatting.DARK_GRAY));
		}
		return line;
	}

	private static boolean inAuctionHouse() {
		var screen = Minecraft.getInstance().gui.screen();
		if (screen == null) return false;
		String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
		return title.contains("auction") || title.contains("auctions") || title.contains("bin ");
	}

	private static Component compareToBin(List<String> lore, int count, double lowestBin) {
		for (String line : lore) {
			Matcher m = AH_PRICE.matcher(line.trim());
			if (!m.find()) continue;
			double listed = Numbers.parse(m.group(2)) / Math.max(1, count);
			if (Double.isNaN(listed) || lowestBin <= 0) return null;
			double diff = (listed - lowestBin) / lowestBin * 100;
			if (Math.abs(diff) < 0.5) {
				return Component.literal("≈ lowest BIN").withStyle(ChatFormatting.YELLOW);
			}
			return Component.literal(String.format(Locale.ROOT, "%s%.0f%% %s lowest BIN",
							diff < 0 ? "" : "+", diff, diff < 0 ? "below" : "above"))
					.withStyle(diff < 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
		}
		return null;
	}
}
