package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shops that cost something other than coins (Bits, Copper, Motes, Gems, North Stars, Pelts…): what one of
 * that currency is worth when spent on this item, e.g. "1,234 coins per Bit".
 */
public final class ShopValue {
	private static final Pattern COST = Pattern.compile("^([\\d,]+) (Bits|Copper|Motes|Gems|North Stars|Pelts|Fine Flour|Bronze Medals|Silver Medals|Gold Medals)$");

	private ShopValue() {}

	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().misc.currencyValue || !SkyblockState.inSkyblock()) return;
			String id = SkyblockItems.priceId(stack);
			if (id.isEmpty()) id = ItemRepo.idByName(SkyblockItems.name(stack).trim());
			if (id.isEmpty()) return;
			double value = Prices.value(id);
			if (Double.isNaN(value) || value <= 0) return;
			Component line = line(SkyblockItems.lore(stack), value * stack.getCount());
			if (line != null) lines.add(line);
		});
	}

	/** "1.2K coins per Bit" for an item worth {@code value}, from its "Cost" lore, or null. Public for the self-test. */
	public static Component line(List<String> lore, double value) {
		boolean inCost = false;
		for (String raw : lore) {
			String l = raw.trim();
			if (l.equals("Cost")) { inCost = true; continue; }
			if (!inCost) continue;
			if (l.isEmpty()) break;
			Matcher m = COST.matcher(l);
			if (!m.matches()) continue;
			double amount = Numbers.parse(m.group(1));
			if (amount <= 0) return null;
			String unit = m.group(2).endsWith("s") && !m.group(2).equals("Bits") ? m.group(2).substring(0, m.group(2).length() - 1) : m.group(2);
			if (unit.equals("Bits")) unit = "Bit";
			return Component.literal(Numbers.coins(value / amount) + " coins per " + unit).withStyle(ChatFormatting.GOLD);
		}
		return null;
	}
}
