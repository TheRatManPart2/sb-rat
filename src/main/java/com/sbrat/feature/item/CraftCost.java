package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.data.Recipes;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Craft cost: with Shift, a craftable item's tooltip shows what its ingredients cost and whether crafting beats
 * buying. /sbr recipe <item> lists the recipe in chat with each ingredient's price.
 */
public final class CraftCost {
	private CraftCost() {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().items.craftCost || !SkyblockState.inSkyblock() || !Minecraft.getInstance().hasShiftDown()) return;
			String id = SkyblockItems.priceId(stack);
			if (id.isEmpty()) return;
			Map<String, Integer> recipe = Recipes.get(id);
			if (recipe == null) {
				lines.add(Component.literal("Craft cost: loading…").withStyle(ChatFormatting.DARK_GRAY));
				return;
			}
			if (recipe.isEmpty()) return;
			lines.add(line(Recipes.cost(recipe), Prices.value(id)));
		});
	}

	/** "Craft cost: 1.2M (crafting saves 300K)" style line. Public for the self-test. */
	public static Component line(double[] cost, double buy) {
		String c = Numbers.coins(cost[0]) + (cost[1] > 0 ? "+" : "");
		var out = Component.literal("Craft cost: ").withStyle(ChatFormatting.GRAY).append(Component.literal(c).withStyle(ChatFormatting.GOLD));
		if (!Double.isNaN(buy) && buy > 0 && cost[1] == 0) {
			double diff = buy - cost[0];
			out.append(Component.literal(diff > 0 ? "  (crafting saves " + Numbers.coins(diff) + ")" : "  (buying saves " + Numbers.coins(-diff) + ")")
					.withStyle(diff > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
		}
		return out;
	}

	/** /sbr recipe <item name>: the recipe in chat with prices. */
	public static void show(String name) {
		String id = ItemRepo.idByName(name.trim());
		if (id.isEmpty()) id = name.trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
		Map<String, Integer> recipe = Recipes.get(id);
		if (recipe == null) {
			Notify.chat(Component.literal("Looking up the recipe… run it again in a second.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (recipe.isEmpty()) {
			Notify.chat(Component.literal(ItemRepo.displayName(id) + " has no crafting recipe.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		Notify.chat(Component.literal("Recipe: ").withStyle(ChatFormatting.GRAY).append(Component.literal(ItemRepo.displayName(id)).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
		for (Map.Entry<String, Integer> e : recipe.entrySet()) {
			double each = Recipes.buyPrice(e.getKey());
			Notify.chat(Component.literal("  " + e.getValue() + "× " + ItemRepo.displayName(e.getKey())).withStyle(ChatFormatting.WHITE)
					.append(Component.literal(Double.isNaN(each) ? "  no price" : "  " + Numbers.coins(each * e.getValue())).withStyle(ChatFormatting.GOLD)));
		}
		Notify.chat(line(Recipes.cost(recipe), Prices.value(id)));
	}
}
