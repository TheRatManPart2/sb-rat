package com.sbrat.feature.item;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/**
 * Stops accidental drops: pressing Q on (or throwing out of an inventory) an item worth more than your limit,
 * or a Legendary+ item with no market price, does nothing unless you hold Alt. Only ever blocks your own
 * drop; it never moves anything.
 */
public final class DropProtection {
	private static final Set<String> RARE = Set.of("LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY SPECIAL", "ULTIMATE");
	private static long lastWarned;

	private DropProtection() {}

	/** Whether dropping this stack should be stopped right now (and says so). Called from the drop mixins. */
	public static boolean blocks(ItemStack stack) {
		SkyToolsConfig.Misc c = SkyToolsConfig.get().misc;
		if (SkyToolsConfig.get().items.itemLock && SkyblockState.inSkyblock() && ItemLock.isLocked(stack)) {
			ItemLock.warn(stack, "dropped"); // locked: no Alt way round it
			return true;
		}
		if (!c.dropProtection || stack == null || stack.isEmpty() || !SkyblockState.inSkyblock()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (com.sbrat.compat.Compat.isKeyDown(InputConstants.KEY_LALT) || com.sbrat.compat.Compat.isKeyDown(InputConstants.KEY_RALT)) return false;
		String id = SkyblockItems.priceId(stack);
		if (id.isEmpty()) return false; // not a SkyBlock item (menu items, vanilla blocks)
		double each = Prices.value(id);
		boolean block = protects(Double.isNaN(each) ? Double.NaN : each * stack.getCount(), SkyblockItems.rarity(stack), c.dropProtectionMillions * 1_000_000L);
		if (block && System.currentTimeMillis() - lastWarned > 1500) {
			lastWarned = System.currentTimeMillis();
			Notify.chat(Component.literal("Didn't drop ").withStyle(ChatFormatting.GRAY)
					.append(stack.getHoverName().copy())
					.append(Component.literal(Double.isNaN(each) ? " (rare item)" : " (worth " + Numbers.coins(each * stack.getCount()) + ")").withStyle(ChatFormatting.GOLD))
					.append(Component.literal(". Hold Alt if you really want to drop it.").withStyle(ChatFormatting.GRAY)));
		}
		return block;
	}

	/** Worth at least the limit, or no price but Legendary or better. Public for the self-test. */
	public static boolean protects(double value, String rarity, long limit) {
		if (!Double.isNaN(value)) return value >= limit;
		return rarity != null && RARE.contains(rarity.toUpperCase(java.util.Locale.ROOT));
	}
}
