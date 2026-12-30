package com.sbrat.util;

import com.google.common.collect.MapMaker;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads SkyBlock information from item stacks (IDs, lore, rarity, pets, enchants). */
public final class SkyblockItems {
	public static final List<String> RARITIES = List.of(
			"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SPECIAL", "VERY SPECIAL", "ULTIMATE", "ADMIN");
	private static final Set<String> PET_TIERS = Set.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

	/**
	 * What was read from each item's data and lore. Both are immutable, so the same object always reads the same;
	 * inventories ask several times per slot per frame, and copying the data each time adds up. Entries go away
	 * with the item (weak, compared by identity).
	 */
	private static final Map<CustomData, CompoundTag> TAGS = new MapMaker().weakKeys().makeMap();
	private static final Map<ItemLore, List<String>> LORE = new MapMaker().weakKeys().makeMap();
	private static final Map<ItemLore, String> RARITY = new MapMaker().weakKeys().makeMap();
	private static final Map<net.minecraft.world.item.component.ResolvableProfile, String> SKINS = new MapMaker().weakKeys().makeMap();
	private static final Map<Component, String> NAMES = new MapMaker().weakKeys().makeMap();
	private static final Map<CustomData, String> PRICE_IDS = new MapMaker().weakKeys().makeMap();

	private SkyblockItems() {}

	/** An item's SkyBlock data. Shared between callers: {@code copy()} it before changing anything. */
	public static CompoundTag customData(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return new CompoundTag();
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? new CompoundTag() : dataOf(data);
	}

	/** The tag inside an item's data component. Public for the self-test, which can't build items. */
	public static CompoundTag dataOf(CustomData data) {
		return TAGS.computeIfAbsent(data, SkyblockItems::readTag);
	}

	private static CompoundTag readTag(CustomData data) {
		CompoundTag tag = data.copyTag();
		// Older format nested everything under "ExtraAttributes".
		if (!tag.contains("id") && tag.contains("ExtraAttributes")) {
			return tag.getCompoundOrEmpty("ExtraAttributes");
		}
		return tag;
	}

	/** SkyBlock item ID such as "ENCHANTED_DIAMOND", or empty for vanilla / menu items. */
	public static String skyblockId(ItemStack stack) {
		return customData(stack).getStringOr("id", "");
	}

	public static String uuid(ItemStack stack) {
		return customData(stack).getStringOr("uuid", "");
	}

	private static final java.util.regex.Pattern TEXTURE_URL = java.util.regex.Pattern.compile("texture/([0-9a-fA-F]+)");

	/** The skin hash of a player head ("7b3328d3…" from its textures URL), or "" — used to recognise special heads. */
	public static String headTexture(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		net.minecraft.world.item.component.ResolvableProfile p = com.sbrat.feature.item.ItemCustomiser.raw(() -> stack.get(DataComponents.PROFILE));
		return profileTexture(p);
	}

	/** The skin hash of a player-head profile (a placed head), or "". */
	public static String profileTexture(net.minecraft.world.item.component.ResolvableProfile p) {
		return p == null ? "" : SKINS.computeIfAbsent(p, SkyblockItems::readTexture);
	}

	private static String readTexture(net.minecraft.world.item.component.ResolvableProfile p) {
		for (com.mojang.authlib.properties.Property prop : p.partialProfile().properties().get("textures")) {
			String hash = textureHash(prop.value());
			if (!hash.isEmpty()) return hash;
		}
		return "";
	}

	/** The skin hash inside a base64 "textures" value, or "". Public for the self-test. */
	public static String textureHash(String base64) {
		try {
			String json = new String(java.util.Base64.getDecoder().decode(base64.trim()), java.nio.charset.StandardCharsets.UTF_8);
			java.util.regex.Matcher m = TEXTURE_URL.matcher(json);
			return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
		} catch (IllegalArgumentException e) {
			return "";
		}
	}

	public static String name(ItemStack stack) {
		return stack == null || stack.isEmpty() ? "" : com.sbrat.feature.item.ItemCustomiser.raw(() -> {
			Component given = stack.get(DataComponents.CUSTOM_NAME);
			return given == null ? Text.strip(stack.getHoverName()) : NAMES.computeIfAbsent(given, Text::strip);
		});
	}

	public static List<Component> loreComponents(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return List.of();
		ItemLore lore = stack.get(DataComponents.LORE);
		return lore == null ? List.of() : lore.lines();
	}

	/** Lore lines as plain text. The list can't be changed. */
	public static List<String> lore(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return List.of();
		ItemLore lore = stack.get(DataComponents.LORE);
		return lore == null ? List.of() : linesOf(lore);
	}

	/** A lore component's lines as plain text. Public for the self-test. */
	public static List<String> linesOf(ItemLore lore) {
		return LORE.computeIfAbsent(lore, l -> {
			List<String> out = new ArrayList<>(l.lines().size());
			for (Component line : l.lines()) out.add(Text.strip(line));
			return List.copyOf(out);
		});
	}

	/** Rarity from the last lore line, e.g. "LEGENDARY", or empty. */
	public static String rarity(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		ItemLore lore = stack.get(DataComponents.LORE);
		return lore == null ? "" : rarityOf(lore);
	}

	/** The rarity a lore component ends with. Public for the self-test. */
	public static String rarityOf(ItemLore lore) {
		return RARITY.computeIfAbsent(lore, l -> rarityIn(linesOf(l)));
	}

	private static String rarityIn(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0 && i >= lore.size() - 3; i--) {
			String line = lore.get(i).trim();
			if (line.isEmpty()) continue;
			// e.g. "a LEGENDARY DUNGEON SWORD a" (recombobulated items have obfuscated letters)
			String upper = line.toUpperCase(Locale.ROOT);
			if (upper.contains("VERY SPECIAL")) return "VERY SPECIAL";
			for (String word : upper.split(" ")) {
				if (RARITIES.contains(word)) return word;
			}
		}
		return "";
	}

	public static int rarityColor(String rarity) {
		return switch (rarity) {
			case "COMMON" -> 0xFFFFFF;
			case "UNCOMMON" -> 0x55FF55;
			case "RARE" -> 0x5555FF;
			case "EPIC" -> 0xAA00AA;
			case "LEGENDARY" -> 0xFFAA00;
			case "MYTHIC" -> 0xFF55FF;
			case "DIVINE" -> 0x55FFFF;
			case "SPECIAL", "VERY SPECIAL" -> 0xFF5555;
			case "ULTIMATE" -> 0xAA0000;
			case "ADMIN" -> 0xAA0000;
			default -> -1;
		};
	}

	/** Pet info JSON stored on pet items, or null. */
	public static JsonObject petInfo(ItemStack stack) {
		return petInfo(customData(stack));
	}

	public static JsonObject petInfo(CompoundTag data) {
		String json = data.getStringOr("petInfo", "");
		if (json.isEmpty()) return null;
		try {
			return JsonParser.parseString(json).getAsJsonObject();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Dungeon star count (0-10, master stars counted on top of 5). */
	public static int stars(ItemStack stack) {
		CompoundTag data = customData(stack);
		int upgrade = data.getIntOr("upgrade_level", -1);
		if (upgrade < 0) upgrade = data.getIntOr("dungeon_item_level", 0);
		return upgrade;
	}

	/**
	 * ID used to look up the item's price: bazaar product IDs for enchanted books ("ENCHANTMENT_SHARPNESS_7"),
	 * NEU-style IDs for pets ("ENDER_DRAGON;4") and runes ("RUNE_ZAP_3"), otherwise the SkyBlock ID.
	 */
	public static String priceId(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? "" : priceIdOf(data);
	}

	/** The price id for an item's data component. Public for the self-test, which can't build items. */
	public static String priceIdOf(CustomData data) {
		return PRICE_IDS.computeIfAbsent(data, d -> priceId(dataOf(d)));
	}

	public static String priceId(CompoundTag data) {
		String id = data.getStringOr("id", "");
		if (id.isEmpty()) return "";

		if (id.equals("ENCHANTED_BOOK")) {
			CompoundTag enchants = data.getCompoundOrEmpty("enchantments");
			if (enchants.size() == 1) {
				String name = enchants.keySet().iterator().next();
				return "ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + enchants.getIntOr(name, 0);
			}
			return id;
		}
		if (id.equals("PET")) {
			JsonObject pet = petInfo(data);
			if (pet != null && pet.has("type") && pet.has("tier")) {
				String tier = pet.get("tier").getAsString();
				int index = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC").indexOf(tier);
				if (PET_TIERS.contains(tier)) return pet.get("type").getAsString() + ";" + index;
			}
			return id;
		}
		if (id.equals("RUNE") || id.equals("UNIQUE_RUNE")) {
			CompoundTag runes = data.getCompoundOrEmpty("runes");
			if (runes.size() == 1) {
				String name = runes.keySet().iterator().next();
				return "RUNE_" + name.toUpperCase(Locale.ROOT) + "_" + runes.getIntOr(name, 0);
			}
		}
		return id;
	}
}
