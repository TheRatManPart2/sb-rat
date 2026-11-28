package com.skytools.feature.item;

import com.skytools.config.SkyToolsConfig;
import com.skytools.util.SkyblockItems;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/** Ctrl+F in any inventory opens a search box; items that don't match are dimmed. */
public final class InventorySearch {
	private static String query = "";
	private static EditBox activeBox;

	private InventorySearch() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?>)) return;
			query = "";
			activeBox = null;

			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!SkyToolsConfig.get().items.inventorySearch) return true;
				if (activeBox == null && event.key() == GLFW.GLFW_KEY_F && event.hasControlDown()) {
					EditBox box = new EditBox(mc.font, s.width / 2 - 80, 4, 160, 16, Component.literal("Search"));
					box.setHint(Component.literal("Search items..."));
					box.setMaxLength(64);
					box.setResponder(text -> query = text.toLowerCase(Locale.ROOT).trim());
					Screens.getWidgets(s).add(box);
					s.setFocused(box);
					box.setFocused(true);
					activeBox = box;
					return false;
				}
				if (activeBox != null && activeBox.isFocused()) {
					if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
						activeBox.setFocused(false);
						s.setFocused(null);
						return false;
					}
					// Let the box have every key so typing "e" doesn't close the inventory.
					activeBox.keyPressed(event);
					return false;
				}
				return true;
			});
			ScreenEvents.remove(screen).register(s -> {
				query = "";
				activeBox = null;
			});
		});
	}

	public static boolean active() {
		return !query.isEmpty();
	}

	public static boolean matches(ItemStack stack) {
		if (query.isEmpty()) return true;
		if (SkyblockItems.name(stack).toLowerCase(Locale.ROOT).contains(query)) return true;
		for (String line : SkyblockItems.lore(stack)) {
			if (line.toLowerCase(Locale.ROOT).contains(query)) return true;
		}
		return false;
	}
}
