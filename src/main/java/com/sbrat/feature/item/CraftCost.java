package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.Prices;
import com.sbrat.data.Recipes;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Craft cost: with Shift, a craftable item's tooltip shows what its ingredients cost and whether crafting beats
 * buying. Tools › Crafting shows every recipe.
 */
public final class CraftCost {
	private CraftCost() {}

	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().items.craftCost || !SkyblockState.inSkyblock()) return;
			if (!Minecraft.getInstance().hasShiftDown()) {
				Map<String, Integer> known = Recipes.cached(Recipes.recipeId(stack));
				if (known != null && !known.isEmpty()) com.sbrat.feature.tooltip.ShiftHint.more(stack);
				return;
			}
			String id = SkyblockItems.priceId(stack);
			if (id.isEmpty()) return;
			java.util.List<Recipes.Recipe> recipes = Recipes.all(Recipes.recipeId(stack));
			if (recipes == null) {
				lines.add(Component.literal("Craft cost: loading…").withStyle(ChatFormatting.DARK_GRAY));
				return;
			}
			if (recipes.isEmpty()) return;
			Recipes.Recipe r = recipes.get(0);
			double[] cost = Recipes.cost(r.totals());
			cost[0] /= r.makes(); // per item, for recipes that make several
			lines.add(line(r.kind().label, cost, Prices.value(id)));
		});
	}

	/** "Craft cost: 1.2M (crafting saves 300K)" style line. Public for the self-test. */
	public static Component line(double[] cost, double buy) {
		return line(Recipes.Kind.CRAFT.label, cost, buy);
	}

	private static Component line(String kind, double[] cost, double buy) {
		String c = Numbers.coins(cost[0]) + (cost[1] > 0 ? "+" : "");
		var out = Component.literal(kind + " cost: ").withStyle(ChatFormatting.GRAY).append(Component.literal(c).withStyle(ChatFormatting.GOLD));
		if (!Double.isNaN(buy) && buy > 0 && cost[1] == 0) {
			double diff = buy - cost[0];
			out.append(Component.literal(diff > 0 ? "  (crafting saves " + Numbers.coins(diff) + ")" : "  (buying saves " + Numbers.coins(-diff) + ")")
					.withStyle(diff > 0 ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY));
		}
		return out;
	}
}
