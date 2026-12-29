package com.sbrat.feature.item;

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

/** Hotkeys on the hovered item: open its wiki page (F4), print its prices, open its recipe (O) or change its look (K). */
public final class ItemHotkeys {
	private ItemHotkeys() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?>)) return;
			ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> {
				ItemStack hovered = PriceTooltip.hovered();
				if (hovered.isEmpty()) return;
				boolean typing = s.getFocused() instanceof net.minecraft.client.gui.components.EditBox;
				if (Keybinds.craftingMenu.matches(event) && !typing) {
					openCrafting(s, hovered);
					return;
				}
				if (Keybinds.customiseItem.matches(event) && !typing && com.sbrat.util.SkyblockState.inSkyblock()) {
					s.onClose(); // the server knows it's closed
					com.sbrat.Commands.openLater(p -> new ItemCustomiseScreen(p, hovered));
					return;
				}
				if (Keybinds.wikiLookup.matches(event)) openWiki(s, hovered);
				else if (Keybinds.priceLookup.matches(event)) PriceCommands.printPrices(hovered);
			});
		});
	}

	/**
	 * O over an item in an inventory: close the inventory properly (so the server knows) and open the crafting
	 * menu on that item's recipe.
	 */
	private static void openCrafting(Screen screen, ItemStack hovered) {
		String id = com.sbrat.data.Recipes.recipeId(hovered);
		screen.onClose();
		com.sbrat.Commands.openLater(p -> new RecipeBrowserScreen(p, "", id));
	}

	private static void openWiki(Screen screen, ItemStack stack) {
		String id = SkyblockItems.skyblockId(stack);
		String name = id.isEmpty() ? SkyblockItems.name(stack) : ItemRepo.displayName(id);
		if (name.isBlank()) return;
		// A search goes straight to the item's page when one has that exact name, and lists matches otherwise.
		ConfirmLinkScreen.confirmLinkNow(screen, java.net.URI.create(wikiSearchUrl(name)));
	}

	/** The Hypixel SkyBlock Wiki (moved from Fandom to minecraft.wiki; the old wikis are gone). */
	public static final String WIKI = "https://hypixelskyblock.minecraft.wiki";

	public static String wikiSearchUrl(String term) {
		return WIKI + "/w/Special:Search?search=" + URLEncoder.encode(term.trim(), StandardCharsets.UTF_8);
	}
}
