package com.sbrat.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.SkyTools;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** All SkyTools key bindings (changeable in Options → Controls → Key Binds → SkyTools). */
public final class Keybinds {
	private static final KeyMapping.Category CATEGORY =
			KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "main"));

	public static KeyMapping openConfig;
	public static KeyMapping openHudEditor;
	/** Used inside inventories, on the hovered item. */
	public static KeyMapping wikiLookup;
	public static KeyMapping priceLookup;
	/** Opens the party control panel. */
	public static KeyMapping partyPanel;
	/** Hold to see the whole chat without opening it. */
	public static KeyMapping chatPeek;
	public static KeyMapping trapperAccept;
	public static KeyMapping zoom;
	public static KeyMapping itemLock;
	/** Opens the crafting menu (recipe browser); over an item in an inventory, opens that item's recipe. */
	public static KeyMapping craftingMenu;

	private Keybinds() {}

	public static void register() {
		openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.config", InputConstants.KEY_R, CATEGORY));
		openHudEditor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.hud", InputConstants.UNKNOWN.getValue(), CATEGORY));
		wikiLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.wiki", InputConstants.KEY_F4, CATEGORY));
		priceLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.price", InputConstants.UNKNOWN.getValue(), CATEGORY));
		partyPanel = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.party", InputConstants.KEY_P, CATEGORY));
		chatPeek = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.chatpeek", InputConstants.KEY_Z, CATEGORY));
		trapperAccept = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.trapper", InputConstants.KEY_J, CATEGORY));
		zoom = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.zoom", InputConstants.KEY_V, CATEGORY));
		itemLock = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.itemlock", InputConstants.KEY_L, CATEGORY));
		craftingMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.crafting", InputConstants.KEY_O, CATEGORY));
	}

	/**
	 * Settings moved to R in 0.8.0. Saved controls keep the old (unbound) key, so once, if it's still
	 * unbound, set it to R. A key you picked yourself is never changed.
	 */
	private static void defaultSettingsKey(net.minecraft.client.Minecraft mc) {
		var misc = com.sbrat.config.SkyToolsConfig.get().misc;
		if (misc.settingsKeyDefaulted || openConfig == null || mc.options == null) return;
		misc.settingsKeyDefaulted = true;
		if (openConfig.isUnbound()) {
			openConfig.setKey(openConfig.getDefaultKey());
			KeyMapping.resetMapping();
			mc.options.save();
		}
		com.sbrat.config.SkyToolsConfig.save();
	}

	/**
	 * Minecraft's Social Interactions screen is on P too. Runs at the start of each tick, before Minecraft
	 * handles its keys: while both share a key, the vanilla screen's press is dropped, so P only opens the
	 * party panel. Rebind either key and both work again.
	 */
	public static void suppressSocialMenu(net.minecraft.client.Minecraft mc) {
		defaultSettingsKey(mc);
		if (partyPanel == null || mc.options == null || !com.sbrat.config.SkyToolsConfig.get().chat.replaceSocialMenu) return;
		KeyMapping social = mc.options.keySocialInteractions;
		if (social == null || partyPanel.isUnbound() || !social.same(partyPanel)) return;
		while (social.consumeClick()) {
			// dropped: the party panel opens instead
		}
	}
}
