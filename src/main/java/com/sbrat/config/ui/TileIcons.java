package com.sbrat.config.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The Minecraft item on each settings tile. A tile takes the first entry whose word is in its name, else in its
 * section's title, else its category's icon, so a new setting gets a fitting one without doing anything.
 */
final class TileIcons {
	private TileIcons() {}

	/** Word (lower case), item. Order matters: the first match wins. */
	private static final String[][] WORDS = {
			// colors and shared words first, so "Goblin color" is a dye and not a goblin
			{"etherwarp", "ender_eye"}, {"teleport maze", "end_portal_frame"}, {"teleport", "ender_pearl"},
			{" color", "magenta_dye"}, {"hud layout", "item_frame"}, {"box backgrounds", "black_stained_glass"},
			{"skyblock id", "name_tag"}, {"skyblock level", "experience_bottle"},
			// prices
			{"tax", "gold_nugget"}, {"sell hint", "gold_nugget"}, {"bazaar", "gold_ingot"}, {"lowest bin", "gold_block"}, {"auction", "golden_horse_armor"},
			{"npc sell", "emerald"}, {"price refresh", "clock"}, {"item value", "diamond"}, {"missing enchants", "enchanted_book"},
			{"craft", "crafting_table"}, {"stack total", "bundle"}, {"coins per", "sunflower"}, {"speed bonus", "lava_bucket"},
			{"minion", "cobblestone"}, {"chest profit", "chest"}, {"sack value", "chest"}, {"top items", "spyglass"}, {"press shift", "paper"},
			// items
			{"slot", "item_frame"}, {"pet", "bone"}, {"enchanted book", "enchanted_book"}, {"stars", "nether_star"}, {"menu levels", "experience_bottle"},
			{"rarity", "amethyst_shard"}, {"potion", "potion"}, {"customis", "armor_stand"}, {"cooldown", "clock"}, {"item lock", "iron_door"},
			{"placement", "bricks"}, {"tooltip", "paper"}, {"search", "spyglass"}, {"tab", "bookshelf"}, {"anvil", "anvil"}, {"museum", "decorated_pot"},
			{"accessor", "gold_nugget"}, {"shift-drag", "hopper"}, {"storage", "ender_chest"}, {"calculator", "oak_sign"},
			// chat
			{"spam", "barrier"}, {"stack repeated", "book"}, {"fit messages", "book"}, {"chat history", "bookshelf"}, {"copy", "paper"}, {"channel", "oak_sign"}, {"chat peek", "spyglass"}, {"party", "cake"},
			{"alt+click", "player_head"}, {"lobby", "oak_door"}, {"watchdog", "wolf_armor"}, {"warp", "ender_pearl"}, {"drop", "diamond"},
			{"restart", "redstone"}, {"rat ", "string"}, {"sacks", "bundle"}, {"boss dialogue", "wither_skeleton_skull"}, {"fire sale", "blaze_powder"},
			// hud
			{"scoreboard", "oak_sign"}, {"money", "gold_ingot"}, {"health", "red_dye"}, {"action bar", "red_dye"}, {"skill tracker", "experience_bottle"},
			{"mayor", "golden_helmet"}, {"calendar", "clock"}, {"clock", "clock"}, {"remind", "bell"}, {"yaw", "compass"}, {"custom text", "writable_book"},
			// mining and islands
			{"commission", "map"}, {"emissar", "villager_spawn_egg"}, {"powder", "gunpowder"}, {"goblin", "golden_sword"}, {"titanium", "iron_ingot"},
			{"glacite", "blue_ice"}, {"mineshaft", "minecart"}, {"fossil", "bone_block"}, {"crystal hollows", "amethyst_cluster"}, {"bedrock", "bedrock"},
			{"treasure", "chest"}, {"pickobulus", "tnt"}, {"metal detector", "iron_ingot"}, {"compass", "compass"}, {"fairy", "pink_dye"}, {"soul", "pink_dye"},
			{"gift", "white_wool"}, {"frozen", "ice"}, {"ender node", "end_stone"}, {"mining", "iron_pickaxe"}, {"event ready", "firework_rocket"},
			// dungeons and solvers
			{"map", "filled_map"}, {"door", "iron_door"}, {"starred", "nether_star"}, {"secret", "chest"}, {"route", "chest"}, {"blood", "redstone_block"},
			{"livid", "purple_wool"}, {"score", "gold_ingot"}, {"death", "skeleton_skull"}, {"class", "iron_chestplate"}, {"role", "iron_chestplate"}, {"salvage", "grindstone"},
			{"chronomatron", "note_block"}, {"ultrasequencer", "lime_dye"}, {"superpairs", "enchanting_table"}, {"weirdos", "chest"}, {"trivia", "book"},
			{"blaze", "blaze_rod"}, {"creeper", "creeper_head"}, {"tic tac", "filled_map"}, {" ice ", "packed_ice"}, {"boulder", "stone"}, {"water board", "water_bucket"},
			{"terminals", "command_block"}, {"devices", "lever"}, {"puzzler", "prismarine_crystals"}, {"fetchur", "red_wool"}, {"relay", "end_rod"},
			{"harp", "note_block"}, {"spirit leap", "ender_pearl"},
			// skills
			{"slayer", "rotten_flesh"}, {"carry", "lead"}, {"miniboss", "zombie_head"}, {"kill", "iron_sword"}, {"boss", "wither_skeleton_skull"}, {"mechanics", "blaze_powder"},
			{"trophy", "tropical_fish"}, {"sea creature", "prismarine_shard"}, {"rare creature", "prismarine_shard"}, {"cap warning", "prismarine_shard"}, {"bait", "wheat_seeds"},
			{"fishing", "fishing_rod"}, {"hook", "fishing_rod"}, {"bite", "fishing_rod"}, {"hotspot", "heart_of_the_sea"}, {"thunder", "lightning_rod"},
			{"visitor", "emerald"}, {"pest", "string"}, {"crop", "wheat"}, {"jacob", "golden_hoe"}, {"farming", "golden_hoe"}, {"hunt", "lead"}, {"lasso", "lead"},
			{"shard", "prismarine_crystals"}, {"critter", "glow_berries"}, {"trapper", "rabbit_hide"}, {"foraging", "jungle_sapling"}, {"moonglade", "lead"},
			// misc
			{"zoom", "spyglass"}, {"mouse", "spyglass"}, {"auto tip", "gold_nugget"}, {" tip ", "gold_nugget"}, {"booster cookie", "cookie"}, {"booster", "cookie"}, {"cake", "cake"},
			{"beam", "beacon"}, {"waypoint", "compass"}, {"background mode", "glass"}, {"server", "observer"}, {"chocolate", "cocoa_beans"}, {"egg", "egg"},
			{"kuudra", "magma_cream"}, {"faction", "red_banner"}, {"dojo", "stick"}, {"enigma", "ender_eye"}, {"effigy", "carved_pumpkin"}, {"mirrorverse", "glass_pane"},
			{"dance", "jukebox"}, {"burrow", "grass_block"}, {"diana", "golden_shovel"}, {"inquisitor", "gold_block"}, {"fruit", "apple"}, {"carnival", "firework_star"},
			{"quest", "book"}, {"damage", "iron_sword"}, {"quiver", "arrow"}, {" esp", "ender_eye"}, {"mobs", "zombie_head"}, {"scam", "shield"}, {"rat mods", "shield"},
			{"update", "clock"}, {"undo", "clock"}, {"refresh", "clock"}, {"event", "firework_rocket"}, {" /", "command_block"}, {"short names", "name_tag"},
			{"website", "knowledge_book"}, {"discord", "bell"}, {"forget", "lava_bucket"}, {"extra mods", "piston"}, {"flips", "gold_ingot"},
			{"theme", "painting"}, {"font", "feather"}, {"glow", "glowstone_dust"}, {"alert", "bell"}, {"warning", "bell"}, {"sound", "note_block"}};

	private static final Map<String, ItemStack> STACKS = new HashMap<>();
	private static final Map<Setting, String> PICKED = new HashMap<>();
	private static Object world;

	private static String match(String text) {
		String t = " " + text.toLowerCase(Locale.ROOT) + " ";
		for (String[] w : WORDS) if (t.contains(w[0])) return w[1];
		return null;
	}

	static ItemStack of(Setting s, String categoryIcon) {
		return item(PICKED.computeIfAbsent(s, k -> {
			String byName = match(k.name);
			if (byName != null) return byName;
			String bySection = match(k.section);
			return bySection == null ? categoryIcon : bySection;
		}));
	}

	/** The item to draw, or an empty stack outside a world (items can't be drawn there) or if it doesn't exist. */
	static ItemStack item(String path) {
		Object now = Minecraft.getInstance().level;
		if (now == null) return ItemStack.EMPTY;
		if (now != world) {
			STACKS.clear();
			world = now;
		}
		return STACKS.computeIfAbsent(path, p -> {
			Identifier id = Identifier.withDefaultNamespace(p);
			try {
				return BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.getValue(id)) : ItemStack.EMPTY;
			} catch (RuntimeException e) {
				return ItemStack.EMPTY;
			}
		});
	}
}
