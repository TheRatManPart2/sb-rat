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
		if (p == null) return "";
		for (com.mojang.authlib.properties.Property prop : p.partialProfile().properties().get("textures")) {
			String hash = textureHash(prop.value());
			if (!hash.isEmpty()) return hash;
		}
		return "";
	}

	/** The skin hash of a player-head profile (a placed head), or "". */
	public static String profileTexture(net.minecraft.world.item.component.ResolvableProfile p) {
		if (p == null) return "";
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
		return stack == null || stack.isEmpty() ? "" : com.sbrat.feature.item.ItemCustomiser.raw(() -> Text.strip(stack.getHoverName()));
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

	/** Pet info JSON stored on pet items, or null. Read from the pet's name when the item doesn't carry it, as menus may not. */
	public static JsonObject petInfo(ItemStack stack) {
		JsonObject stored = petInfo(customData(stack));
		if (stored != null || stack == null || stack.isEmpty()) return stored;
		return petFromName(com.sbrat.feature.item.ItemCustomiser.raw(stack::getHoverName));
	}

	private static final java.util.regex.Pattern PET_NAME = java.util.regex.Pattern.compile("^\\W*\\[Lvl \\d+] ([A-Za-z' -]+)");
	/** Pets whose ID isn't their name. */
	private static final Map<String, String> PET_IDS = Map.of("T_REX", "TYRANNOSAURUS", "IRON_GOLEM", "GOLEM");

	/** The type and tier in a pet's name ("[Lvl 5] Wolf", its color is its rarity), or null. Public for the tests. */
	public static JsonObject petFromName(Component full) {
		java.util.regex.Matcher m = PET_NAME.matcher(Text.strip(full));
		if (!m.find()) return null;
		String name = m.group(1).trim();
		String tier = full.<String>visit((style, text) -> {
			int i = text.indexOf(name);
			if (i < 0) return java.util.Optional.empty();
			String codes = Text.legacyCodesBefore(text, i);
			int code = codes.isEmpty() ? -1 : "fa956dc".indexOf(codes.charAt(1));
			if (code >= 0) return java.util.Optional.of(PET_COLORS.get(code));
			int color = style.getColor() == null ? -1 : style.getColor().getValue();
			for (String t : PET_COLORS) if (rarityColor(t) == color) return java.util.Optional.of(t);
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY).orElse("");
		if (tier.isEmpty()) return null;
		String id = name.toUpperCase(Locale.ROOT).replace("'", "").replaceAll("[ -]+", "_");
		JsonObject pet = new JsonObject();
		pet.addProperty("type", PET_IDS.getOrDefault(id, id));
		pet.addProperty("tier", tier);
		return pet;
	}

	/** Tiers in the order of their color codes, f a 9 5 6 d c. */
	private static final List<String> PET_COLORS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "SPECIAL");

	public static JsonObject petInfo(CompoundTag data) {
		CompoundTag tag = data.getCompoundOrEmpty("petInfo");
		if (tag.contains("type") && tag.contains("tier")) { // in case it's stored as data instead of JSON text
			JsonObject pet = new JsonObject();
			pet.addProperty("type", tag.getStringOr("type", ""));
			pet.addProperty("tier", tag.getStringOr("tier", ""));
			return pet;
		}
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
		String id = priceId(customData(stack));
		return id.equals("PET") ? petPriceId(petInfo(stack)) : id;
	}

	/** "WOLF;4", or "PET" if the type or tier isn't known. */
	public static String petPriceId(JsonObject pet) {
		if (pet != null && pet.has("type") && pet.has("tier")) {
			String tier = pet.get("tier").getAsString();
			int index = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC").indexOf(tier);
			if (PET_TIERS.contains(tier)) return pet.get("type").getAsString() + ";" + index;
		}
		return "PET";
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
			return petPriceId(petInfo(data));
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
