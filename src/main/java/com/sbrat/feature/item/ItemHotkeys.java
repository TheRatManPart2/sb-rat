package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Keybinds;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.misc.PriceCommands;
import com.sbrat.util.SkyblockItems;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Hotkeys on the hovered item: open its wiki page (F4) or print its prices. */
public final class ItemHotkeys {
	private ItemHotkeys() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?>)) return;
			ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> {
				ItemStack hovered = PriceTooltip.hovered();
				if (hovered.isEmpty()) return;
				if (Keybinds.wikiLookup.matches(event)) openWiki(s, hovered);
				else if (Keybinds.priceLookup.matches(event)) PriceCommands.printPrices(hovered);
			});
		});
	}

	private static void openWiki(Screen screen, ItemStack stack) {
		String id = SkyblockItems.skyblockId(stack);
		String name = id.isEmpty() ? SkyblockItems.name(stack) : ItemRepo.displayName(id);
		if (name.isBlank()) return;
		String url = wikiUrl(name);
		ConfirmLinkScreen.confirmLinkNow(screen, java.net.URI.create(url));
	}

	public static String wikiUrl(String term) {
		String page = term.trim().replace(' ', '_');
		String encoded = URLEncoder.encode(page, StandardCharsets.UTF_8).replace("%2F", "/");
		return SkyToolsConfig.get().items.wikiOfficial
				? "https://wiki.hypixel.net/" + encoded
				: "https://hypixel-skyblock.fandom.com/wiki/" + encoded;
	}

	public static String wikiSearchUrl(String term) {
		String q = URLEncoder.encode(term.trim(), StandardCharsets.UTF_8);
		return SkyToolsConfig.get().items.wikiOfficial
				? "https://wiki.hypixel.net/index.php?search=" + q
				: "https://hypixel-skyblock.fandom.com/wiki/Special:Search?query=" + q;
	}
}
