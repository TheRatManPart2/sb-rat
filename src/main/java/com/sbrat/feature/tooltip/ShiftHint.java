package com.sbrat.feature.tooltip;

import com.sbrat.config.SkyToolsConfig;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * "Press Shift for more info" at the bottom of a tooltip, only when holding Shift would actually show more for
 * that item (price details, value breakdown, missing enchants, when you got it, craft cost).
 */
public final class ShiftHint {
	public static final String TEXT = "Press Shift for more info";
	private static ItemStack offered;

	private ShiftHint() {}

	/** A tooltip feature has more to show for this item with Shift. */
	public static void more(ItemStack stack) {
		offered = stack;
	}

	/** Register after every other tooltip feature, so the hint is the last line. */
	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			boolean show = offered == stack && SkyToolsConfig.get().items.shiftHint && !Minecraft.getInstance().hasShiftDown();
			offered = null;
			if (show) lines.add(Component.literal(TEXT).withStyle(ChatFormatting.DARK_GRAY));
		});
	}
}
