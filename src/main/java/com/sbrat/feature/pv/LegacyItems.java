package com.sbrat.feature.pv;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.sbrat.SkyTools;
import com.sbrat.data.ItemRepo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Turns the inventory data from Hypixel's API (base64 gzipped NBT in the old 1.8 item format)
 * into item stacks we can draw and hover. Items keep their SkyBlock data, so SkyTools'
 * own tooltips (prices etc.) work on them too.
 */
public final class LegacyItems {
	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
	private static final String[] DYES = {"ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye",
			"cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye",
			"orange_dye", "bone_meal"};
	private static final Map<String, String> RENAMES = new HashMap<>();
	private static final Map<String, Boolean> MODEL_EXISTS = new HashMap<>();

	static {
		String[][] r = {
				{"WOOD_SWORD", "wooden_sword"}, {"WOOD_AXE", "wooden_axe"}, {"WOOD_PICKAXE", "wooden_pickaxe"},
				{"WOOD_SPADE", "wooden_shovel"}, {"WOOD_HOE", "wooden_hoe"}, {"GOLD_SWORD", "golden_sword"},
				{"GOLD_AXE", "golden_axe"}, {"GOLD_PICKAXE", "golden_pickaxe"}, {"GOLD_SPADE", "golden_shovel"},
				{"GOLD_HOE", "golden_hoe"}, {"GOLD_HELMET", "golden_helmet"}, {"GOLD_CHESTPLATE", "golden_chestplate"},
				{"GOLD_LEGGINGS", "golden_leggings"}, {"GOLD_BOOTS", "golden_boots"}, {"IRON_SPADE", "iron_shovel"},
				{"STONE_SPADE", "stone_shovel"}, {"DIAMOND_SPADE", "diamond_shovel"}, {"EMPTY_MAP", "map"},
				{"CARROT_STICK", "carrot_on_a_stick"}, {"EXP_BOTTLE", "experience_bottle"}, {"FIREWORK", "firework_rocket"},
				{"FIREWORK_CHARGE", "firework_star"}, {"SULPHUR", "gunpowder"}, {"WATCH", "clock"}, {"ENDER_STONE", "end_stone"},
				{"NETHER_STALK", "nether_wart"}, {"SEEDS", "wheat_seeds"}, {"MELON", "melon_slice"}, {"MELON_BLOCK", "melon"},
				{"CARROT_ITEM", "carrot"}, {"POTATO_ITEM", "potato"}, {"SNOW_BALL", "snowball"}, {"BOOK_AND_QUILL", "writable_book"},
				{"ENCHANTMENT_TABLE", "enchanting_table"}, {"RAW_BEEF", "beef"}, {"RAW_CHICKEN", "chicken"}, {"PORK", "porkchop"},
				{"GRILLED_PORK", "cooked_porkchop"}, {"MUSHROOM_SOUP", "mushroom_stew"}, {"NETHER_BRICK_ITEM", "nether_brick"},
				{"CLAY_BRICK", "brick"}, {"REDSTONE_TORCH_ON", "redstone_torch"}, {"WEB", "cobweb"}, {"LONG_GRASS", "short_grass"},
				{"HUGE_MUSHROOM_1", "brown_mushroom_block"}, {"HUGE_MUSHROOM_2", "red_mushroom_block"}, {"IRON_FENCE", "iron_bars"},
				{"THIN_GLASS", "glass_pane"}, {"SMOOTH_BRICK", "stone_bricks"}, {"MYCEL", "mycelium"}, {"WATER_LILY", "lily_pad"},
				{"LEASH", "lead"}, {"FIREBALL", "fire_charge"}, {"SPECKLED_MELON", "glistering_melon_slice"},
				{"EYE_OF_ENDER", "ender_eye"}, {"STEP", "stone_slab"}, {"WOOD_STEP", "oak_slab"}, {"GOLD_BARDING", "golden_horse_armor"},
				{"IRON_BARDING", "iron_horse_armor"}, {"DIAMOND_BARDING", "diamond_horse_armor"}, {"COMMAND", "command_block"},
				{"SIGN", "oak_sign"}, {"BOAT", "oak_boat"}, {"WOOD_DOOR", "oak_door"}, {"BED", "red_bed"},
				{"REDSTONE_COMPARATOR", "comparator"}, {"DIODE", "repeater"}, {"STORAGE_MINECART", "chest_minecart"},
				{"QUARTZ_ORE", "nether_quartz_ore"}, {"MONSTER_EGG", "pig_spawn_egg"}, {"SKULL", "player_head"},
				{"YELLOW_FLOWER", "dandelion"}, {"GOLD_RECORD", "music_disc_13"}, {"GREEN_RECORD", "music_disc_cat"},
				{"BANNER", "white_banner"}, {"IRON_PLATE", "heavy_weighted_pressure_plate"},
				{"GOLD_PLATE", "light_weighted_pressure_plate"}, {"WOOD_BUTTON", "oak_button"}, {"FENCE", "oak_fence"},
				{"FENCE_GATE", "oak_fence_gate"}, {"WORKBENCH", "crafting_table"}, {"BURNING_FURNACE", "furnace"},
				{"SUGAR_CANE_BLOCK", "sugar_cane"}, {"NETHER_WARTS", "nether_wart"}, {"PISTON_BASE", "piston"},
				{"PISTON_STICKY_BASE", "sticky_piston"}, {"RAILS", "rail"}, {"WOOD_PLATE", "oak_pressure_plate"},
				{"TRAP_DOOR", "oak_trapdoor"}, {"SNOW_BLOCK", "snow_block"}, {"NETHERRACK", "netherrack"}, {"PUMPKIN", "pumpkin"},
				{"POTION", "potion"}, {"GLASS_BOTTLE", "glass_bottle"}, {"MAP", "filled_map"}, {"COCOA", "cocoa_beans"},
		};
		for (String[] pair : r) RENAMES.put(pair[0], pair[1]);
	}

	private LegacyItems() {}

	/** Decodes a base64 inventory blob into its list of item compounds (empty compound = empty slot). */
	public static List<CompoundTag> decode(String base64) {
		if (base64 == null || base64.isEmpty()) return List.of();
		try {
			byte[] bytes = Base64.getDecoder().decode(base64);
			CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.create(64L * 1024 * 1024));
			ListTag list = root.getListOrEmpty("i");
			List<CompoundTag> out = new ArrayList<>(list.size());
			for (int i = 0; i < list.size(); i++) out.add(list.getCompoundOrEmpty(i));
			return out;
		} catch (Exception e) {
			SkyTools.LOGGER.warn("Could not decode inventory data: {}", e.toString());
			return List.of();
		}
	}

	/** Builds a displayable stack from one legacy item compound. Must run on the main thread. */
	public static ItemStack toStack(CompoundTag legacy) {
		if (legacy.isEmpty() || !legacy.contains("id")) return ItemStack.EMPTY;
		CompoundTag tag = legacy.getCompoundOrEmpty("tag");
		CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
		CompoundTag display = tag.getCompoundOrEmpty("display");
		String sbId = extra.getStringOr("id", "");
		ItemRepo.Info info = sbId.isEmpty() ? null : ItemRepo.get(sbId);

		int damage = legacy.getShortOr("Damage", (short) 0);
		Item item = info != null ? material(info.material(), info.durability()) : Items.PAPER;
		if (item == Items.PAPER && tag.contains("SkullOwner")) item = Items.PLAYER_HEAD;
		if (info == null && tag.contains("SkullOwner")) item = Items.PLAYER_HEAD;

		int count = Math.max(1, legacy.getByteOr("Count", (byte) 1));
		ItemStack stack = new ItemStack(item);
		if (count > 1) stack.setCount(Math.min(count, 99));

		// Name and lore exactly as Hypixel wrote them (with § colour codes), not italic.
		String name = display.getStringOr("Name", info != null ? info.name() : "Unknown item");
		stack.set(DataComponents.ITEM_NAME, legacyText(name));
		ListTag loreTag = display.getListOrEmpty("Lore");
		List<Component> lore = new ArrayList<>(loreTag.size());
		for (int i = 0; i < loreTag.size(); i++) lore.add(legacyText(loreTag.getStringOr(i, "")));
		stack.set(DataComponents.LORE, new ItemLore(lore));

		if (!extra.isEmpty()) CustomData.set(DataComponents.CUSTOM_DATA, stack, extra.copy());

		if (display.contains("color")) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(display.getIntOr("color", 0)));
		else if (info != null && !info.color().isEmpty()) {
			int rgb = parseRgb(info.color());
			if (rgb >= 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
		}

		boolean glint = !tag.getListOrEmpty("ench").isEmpty() || !extra.getCompoundOrEmpty("enchantments").isEmpty()
				|| (info != null && info.glowing());
		if (glint) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);

		if (item == Items.PLAYER_HEAD) {
			String texture = skullTexture(tag);
			if (texture.isEmpty() && info != null) texture = info.skin();
			if (!texture.isEmpty()) stack.set(DataComponents.PROFILE, head(texture));
		}

		if (info != null && !info.itemModel().isEmpty()) {
			Identifier model = Identifier.tryParse(info.itemModel());
			if (model != null && modelExists(model)) stack.set(DataComponents.ITEM_MODEL, model);
		}

		// Hide vanilla tooltip lines (attack damage, dye colour, ...) so it looks like in-game.
		LinkedHashSet<DataComponentType<?>> hidden = new LinkedHashSet<>();
		hidden.add(DataComponents.ATTRIBUTE_MODIFIERS);
		hidden.add(DataComponents.DYED_COLOR);
		hidden.add(DataComponents.ENCHANTMENTS);
		hidden.add(DataComponents.UNBREAKABLE);
		hidden.add(DataComponents.POTION_CONTENTS);
		hidden.add(DataComponents.TRIM);
		hidden.add(DataComponents.FIREWORKS);
		hidden.add(DataComponents.BANNER_PATTERNS);
		hidden.add(DataComponents.JUKEBOX_PLAYABLE);
		stack.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(false, hidden));
		return stack;
	}

	/** A display stack for a SkyBlock item id (icon, name, head skin, model) from the item list. Main thread only. */
	public static ItemStack icon(String id) {
		CompoundTag extra = new CompoundTag();
		extra.putString("id", id);
		CompoundTag tag = new CompoundTag();
		tag.put("ExtraAttributes", extra);
		CompoundTag legacy = new CompoundTag();
		legacy.putString("id", "minecraft:stone");
		legacy.put("tag", tag);
		try {
			ItemStack s = toStack(legacy);
			if (s.isEmpty()) s = new ItemStack(Items.PAPER);
			// heads and other look-alikes would otherwise be called "Head": give the icon the item's real name
			String name = com.sbrat.data.ItemRepo.displayName(id);
			if (!name.isEmpty() && !name.equals(id)) {
				var info = com.sbrat.data.ItemRepo.get(id);
				int color = com.sbrat.util.SkyblockItems.rarityColor(info == null ? "COMMON" : info.tier());
				s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
						Component.literal(name).withStyle(st -> st.withItalic(false).withColor(color)));
			}
			return s;
		} catch (RuntimeException e) {
			return paper();
		}
	}

	/** The stand-in icon, or nothing before a world has loaded: items can't be made until then. */
	private static ItemStack paper() {
		try {
			return new ItemStack(Items.PAPER);
		} catch (RuntimeException e) {
			return ItemStack.EMPTY;
		}
	}

	public static Component legacyText(String text) {
		return Component.literal(text).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.WHITE));
	}

	private static int parseRgb(String rgb) {
		String[] p = rgb.split(",");
		if (p.length != 3) return -1;
		try {
			return (Integer.parseInt(p[0].trim()) << 16) | (Integer.parseInt(p[1].trim()) << 8) | Integer.parseInt(p[2].trim());
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static String skullTexture(CompoundTag tag) {
		ListTag textures = tag.getCompoundOrEmpty("SkullOwner").getCompoundOrEmpty("Properties").getListOrEmpty("textures");
		return textures.isEmpty() ? "" : textures.getCompoundOrEmpty(0).getStringOr("Value", "");
	}

	public static ResolvableProfile head(String texture) {
		UUID id = UUID.nameUUIDFromBytes(texture.getBytes());
		PropertyMap props = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", texture)));
		return ResolvableProfile.createResolved(new GameProfile(id, "sbrat", props));
	}

	/** Maps a 1.8 material name + damage value to a modern item. */
	public static Item material(String legacy, int damage) {
		if (legacy == null || legacy.isEmpty()) return Items.PAPER;
		String m = legacy.toUpperCase(Locale.ROOT);
		int d = Math.max(0, damage);
		String modern = switch (m) {
			case "SKULL_ITEM" -> switch (d) {
				case 0 -> "skeleton_skull";
				case 1 -> "wither_skeleton_skull";
				case 2 -> "zombie_head";
				case 4 -> "creeper_head";
				case 5 -> "dragon_head";
				default -> "player_head";
			};
			case "INK_SACK" -> DYES[d % 16];
			case "WOOL" -> COLORS[d % 16] + "_wool";
			case "STAINED_GLASS" -> COLORS[d % 16] + "_stained_glass";
			case "STAINED_GLASS_PANE" -> COLORS[d % 16] + "_stained_glass_pane";
			case "STAINED_CLAY" -> COLORS[d % 16] + "_terracotta";
			case "CARPET" -> COLORS[d % 16] + "_carpet";
			case "RAW_FISH" -> new String[]{"cod", "salmon", "tropical_fish", "pufferfish"}[d % 4];
			case "COOKED_FISH" -> d == 1 ? "cooked_salmon" : "cooked_cod";
			case "RED_ROSE" -> new String[]{"poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip",
					"white_tulip", "pink_tulip", "oxeye_daisy"}[d % 9];
			case "DOUBLE_PLANT" -> new String[]{"sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony"}[d % 6];
			case "LOG" -> new String[]{"oak_log", "spruce_log", "birch_log", "jungle_log"}[d % 4];
			case "LOG_2" -> d % 2 == 0 ? "acacia_log" : "dark_oak_log";
			case "WOOD" -> new String[]{"oak_planks", "spruce_planks", "birch_planks", "jungle_planks", "acacia_planks", "dark_oak_planks"}[d % 6];
			case "LEAVES" -> new String[]{"oak_leaves", "spruce_leaves", "birch_leaves", "jungle_leaves"}[d % 4];
			case "LEAVES_2" -> d % 2 == 0 ? "acacia_leaves" : "dark_oak_leaves";
			case "SAPLING" -> new String[]{"oak_sapling", "spruce_sapling", "birch_sapling", "jungle_sapling", "acacia_sapling", "dark_oak_sapling"}[d % 6];
			case "STONE" -> new String[]{"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite"}[d % 7];
			case "SAND" -> d == 1 ? "red_sand" : "sand";
			case "COAL" -> d == 1 ? "charcoal" : "coal";
			case "GOLDEN_APPLE" -> d == 1 ? "enchanted_golden_apple" : "golden_apple";
			case "PRISMARINE" -> new String[]{"prismarine", "prismarine_bricks", "dark_prismarine"}[d % 3];
			case "SPONGE" -> d == 1 ? "wet_sponge" : "sponge";
			default -> RENAMES.getOrDefault(m, m.toLowerCase(Locale.ROOT));
		};
		Identifier id = Identifier.withDefaultNamespace(modern);
		return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.getValue(id) : Items.PAPER;
	}

	/** Hypixel's custom models only exist while their resource pack is loaded. */
	private static boolean modelExists(Identifier model) {
		return MODEL_EXISTS.computeIfAbsent(model.toString(), k -> {
			Identifier file = Identifier.fromNamespaceAndPath(model.getNamespace(), "items/" + model.getPath() + ".json");
			return Minecraft.getInstance().getResourceManager().getResource(file).isPresent();
		});
	}
}
