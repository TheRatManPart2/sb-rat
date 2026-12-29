package com.sbrat.feature.item;

import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.pv.LegacyItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The icons inventory buttons can have: every Minecraft item, every SkyBlock item ("sb:" and its ID), or none. */
public final class QuickNavIcons {
	public static final String NONE = "none";
	private static final String SKYBLOCK = "sb:";

	/** Shown before anything is typed. */
	private static final List<String> SUGGESTED = List.of(
			"nether_star", "emerald", "gold_block", "gold_ingot", "gold_nugget", "chest", "ender_chest", "bundle", "crafting_table",
			"anvil", "enchanting_table", "enchanted_book", "writable_book", "map", "clock", "compass", "painting", "armor_stand",
			"diamond_sword", "bow", "fishing_rod", "iron_pickaxe", "diamond_axe", "golden_hoe", "shears", "blaze_rod", "ender_pearl",
			"leather_chestplate", "diamond_helmet", "redstone_block", "diamond", "amethyst_cluster", "potion", "experience_bottle", "cake", "cookie",
			"grass_block", "wheat", "oak_sapling", "jungle_log", "prismarine", "netherrack", "end_stone", "lava_bucket", "water_bucket",
			"wither_skeleton_skull", "zombie_head", "creeper_head", "dragon_head", "bone", "spider_eye", "ghast_tear", "slime_ball", "tnt",
			"beacon", "bell", "name_tag", "oak_sign", "player_head", "barrier", "sb:BEE;4", "sb:WOLF;4", "sb:ENDER_DRAGON;4",
			"sb:RAT;4", "sb:BABY_YETI;4", "sb:BLUE_WHALE;4", "sb:GRIFFIN;4", "sb:ELEPHANT;4");

	private static final Map<String, ItemStack> STACKS = new HashMap<>();

	private QuickNavIcons() {}

	/** An icon as typed or saved -> the way it's stored; paper for nothing. */
	static String clean(String id) {
		String s = id.trim();
		if (s.isEmpty()) return "paper";
		if (s.regionMatches(true, 0, SKYBLOCK, 0, SKYBLOCK.length())) return SKYBLOCK + s.substring(SKYBLOCK.length()).toUpperCase(Locale.ROOT);
		return s.toLowerCase(Locale.ROOT);
	}

	/** The item to draw (paper if unknown), or EMPTY before items can be made (no world loaded yet). */
	static ItemStack stack(String id) {
		ItemStack known = STACKS.get(id);
		if (known != null) return known;
		try {
			ItemStack stack;
			boolean sure = true;
			if (id.startsWith(SKYBLOCK)) {
				String sb = id.substring(SKYBLOCK.length());
				new ItemStack(Items.PAPER); // throws while there's no world, which LegacyItems.icon can't tell us
				stack = LegacyItems.icon(sb);
				sure = ItemRepo.get(sb) != null; // the item list may still be downloading
			} else {
				Identifier key = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
				stack = key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key));
				if (stack.isEmpty()) stack = new ItemStack(Items.PAPER);
			}
			if (sure) STACKS.put(id, stack);
			return stack;
		} catch (RuntimeException e) {
			return ItemStack.EMPTY;
		}
	}

	/** What an icon is called. */
	static String name(String id) {
		if (id.equals(NONE)) return "No icon";
		if (id.startsWith(SKYBLOCK)) return ItemRepo.displayName(id.substring(SKYBLOCK.length()));
		String s = id.substring(id.indexOf(':') + 1).replace('_', ' ');
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	/** Icons to pick from for a search, Minecraft's items first. Public for the self-test. */
	public static List<String> search(String query) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		List<String> out = new ArrayList<>(List.of(NONE));
		if (q.isEmpty()) {
			out.addAll(SUGGESTED);
			return out;
		}
		List<String> starts = new ArrayList<>(), has = new ArrayList<>();
		for (Identifier key : BuiltInRegistries.ITEM.keySet()) {
			String name = key.getPath().replace('_', ' ');
			if (!name.contains(q.replace('_', ' ')) || name.equals("air")) continue;
			String id = key.getNamespace().equals("minecraft") ? key.getPath() : key.toString();
			(name.startsWith(q) ? starts : has).add(id);
		}
		starts.sort(null);
		has.sort(null);
		out.addAll(starts);
		out.addAll(has);
		List<ItemRepo.Info> all = new ArrayList<>(ItemRepo.all());
		for (ItemRepo.Info i : ExtraItems.all()) if (newest(i.id())) all.add(i);
		for (String id : RecipeBrowserScreen.search(all, q)) out.add(SKYBLOCK + id);
		return out;
	}

	/** Pets and books are listed once per rarity or level ("WOLF;4"); only the best of each is offered. */
	private static boolean newest(String id) {
		int semi = id.lastIndexOf(';');
		if (semi < 0) return true;
		try {
			return ExtraItems.get(id.substring(0, semi + 1) + (Integer.parseInt(id.substring(semi + 1)) + 1)) == null;
		} catch (NumberFormatException e) {
			return true;
		}
	}
}
