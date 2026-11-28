package com.skytools.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.skytools.SkyTools;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** All SkyTools key bindings (changeable in Options → Controls → Key Binds → SkyTools). */
public final class Keybinds {
	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "main"));

	public static KeyMapping openConfig;
	public static KeyMapping openHudEditor;
	/** Used inside inventories, on the hovered item. */
	public static KeyMapping wikiLookup;
	public static KeyMapping priceLookup;

	private Keybinds() {}

	public static void register() {
		openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skytools.config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		openHudEditor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skytools.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
		wikiLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skytools.wiki", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F4, CATEGORY));
		priceLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.skytools.price", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
	}
}
