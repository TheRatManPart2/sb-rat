package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * On a bazaar product page ("Mining ➜ Coal"): how many of that item you carry and how much more a sell offer
 * would get you than selling them instantly (after the 1.25% bazaar tax).
 */
public final class BazaarSellHint {
	private static final double TAX = 0.0125;

	private BazaarSellHint() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			String title = Text.strip(screen.getTitle()).trim();
			int arrow = title.lastIndexOf(" ➜ ");
			if (arrow < 0) return;
			String id = ItemRepo.idByName(title.substring(arrow + 3).trim());
			if (id.isEmpty() || Prices.bazaar(id) == null) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (!SkyToolsConfig.get().items.bazaarSellHint || !SkyblockState.inSkyblock() || mc.player == null) return;
				int have = 0;
				for (int i = 0; i < 36; i++) {
					ItemStack st = mc.player.getInventory().getItem(i);
					if (!st.isEmpty() && SkyblockItems.priceId(st).equals(id)) have += st.getCount();
				}
				String text = hint(have, Prices.bazaar(id));
				if (text == null) return;
				ContainerScreenAccessor acc = (ContainerScreenAccessor) container;
				int tw = mc.font.width(text);
				int x = acc.sbrat$left() + (acc.sbrat$imageWidth() - tw) / 2, y = acc.sbrat$top() - 30;
				if (y < 2) return;
				Theme.panel(g, x - 5, y - 3, tw + 10, 14, 0xE0101018);
				Theme.outline(g, x - 5, y - 3, tw + 10, 14, Theme.withAlpha(Theme.ACCENT, 0x88));
				g.text(mc.font, text, x, y, Theme.TEXT, false);
			});
		});
	}

	/** "You have 640. A sell offer gets +12.3K more than selling now", or null. Public for the self-test. */
	public static String hint(int have, Prices.Bazaar bz) {
		if (have <= 0 || bz == null || bz.instaBuy() <= 0 || bz.instaSell() <= 0) return null;
		double offer = (bz.instaBuy() - 0.1) * (1 - TAX), instant = bz.instaSell() * (1 - TAX);
		double diff = (offer - instant) * have;
		if (diff <= 0) return "You have " + Numbers.full(have) + ". Just sell instantly (" + Numbers.coins(instant * have) + ")";
		return "You have " + Numbers.full(have) + ". A sell offer gets +" + Numbers.coins(diff) + " more than selling now";
	}
}
