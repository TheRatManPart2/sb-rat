package com.sbrat.core;

import com.sbrat.compat.Keys;
import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.SkyTools;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** All SB-Rat key bindings (changeable in Options → Controls → Key Binds → SB-Rat). */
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
	/** Saves a waypoint where you're standing. */
	public static KeyMapping addWaypoint;
	/** Changes the look of the item under the mouse in an inventory, or the one in your hand. */
	public static KeyMapping customiseItem;

	private Keybinds() {}

	/** {@code text} with %s as the key's current name, or "" if the key isn't set to anything. */
	public static String hint(KeyMapping key, String text) {
		return key == null || key.isUnbound() ? "" : text.replace("%s", key.getTranslatedKeyMessage().getString());
	}

	public static void register() {
		openConfig = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.config", Keys.KEY_R, CATEGORY));
		openHudEditor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.hud", InputConstants.UNKNOWN.getValue(), CATEGORY));
		wikiLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.wiki", Keys.KEY_F4, CATEGORY));
		priceLookup = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.price", InputConstants.UNKNOWN.getValue(), CATEGORY));
		partyPanel = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.party", Keys.KEY_P, CATEGORY));
		chatPeek = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.chatpeek", Keys.KEY_Z, CATEGORY));
		trapperAccept = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.trapper", Keys.KEY_Y, CATEGORY));
		zoom = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.zoom", Keys.KEY_V, CATEGORY));
		itemLock = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.itemlock", Keys.KEY_L, CATEGORY));
		craftingMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.crafting", Keys.KEY_O, CATEGORY));
		addWaypoint = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.waypoint", InputConstants.UNKNOWN.getValue(), CATEGORY));
		customiseItem = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.sbrat.customise", Keys.KEY_K, CATEGORY));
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

	private static KeyMapping[] friendsKeysOf;
	private static java.util.List<KeyMapping> friendsKeys = java.util.List.of();

	/**
	 * Minecraft's Friends screen (Social Interactions in older versions) can share a key with the crafting menu
	 * (O) or the party panel (P).
	 * Runs at the start of each tick, before Minecraft handles its keys: while they share a key, the vanilla
	 * screen's press is dropped, so the key only opens SB-Rat's screen. Rebind either key and both work again.
	 */
	public static void suppressSocialMenu(net.minecraft.client.Minecraft mc) {
		defaultSettingsKey(mc);
		if (mc.options == null || mc.options.keyMappings == null) return;
		boolean replaceForParty = com.sbrat.config.SkyToolsConfig.get().chat.replaceSocialMenu;
		if (friendsKeysOf != mc.options.keyMappings) {
			friendsKeysOf = mc.options.keyMappings;
			friendsKeys = java.util.Arrays.stream(friendsKeysOf).filter(k -> k != null && isFriendsKey(k)).toList();
		}
		for (KeyMapping k : friendsKeys) {
			// The crafting menu (O) always wins over the Friends screen when they share a key.
			boolean crafting = craftingMenu != null && !craftingMenu.isUnbound() && k.same(craftingMenu);
			boolean party = replaceForParty && partyPanel != null && !partyPanel.isUnbound() && k.same(partyPanel);
			if (!crafting && !party) continue;
			while (k.consumeClick()) {
				// dropped: the crafting menu or party panel opens instead
			}
		}
	}

	/**
	 * Minecraft's Friends screen key (called Social Interactions in older versions). Found by name so it keeps
	 * working whichever one this Minecraft version has.
	 */
	static boolean isFriendsKey(KeyMapping k) {
		String name = k.getName();
		if (name == null || name.startsWith("key.sbrat.")) return false;
		String n = name.toLowerCase(java.util.Locale.ROOT);
		return n.contains("socialinteractions") || n.contains("social_interactions") || n.contains("friend");
	}
}
