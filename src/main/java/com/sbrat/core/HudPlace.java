package com.sbrat.core;

import java.util.Locale;
import java.util.Set;

/**
 * What you're doing, as far as the HUD cares: each of these can have its own version of your layout (see
 * {@link HudPresets}), and the HUD editor shows one at a time. Knows nothing about the running game.
 */
public enum HudPlace {
	EVERYWHERE("Everywhere"), MINING("Mining"), GARDEN("Farming"), FISHING("Fishing"), COMBAT("Slayer & Diana"),
	FORAGING("Foraging & hunting"), CRIMSON("Crimson Isle"), KUUDRA("Kuudra"), DUNGEONS("Dungeons"), OTHER("Rift & events");

	public final String label;

	HudPlace(String label) {
		this.label = label;
	}

	/** The place a box is for; the ones that show everywhere are EVERYWHERE. */
	public static HudPlace of(String id) {
		return switch (id) {
			case "commissions", "powder", "treasure_chests", "crystal_hollows_map" -> MINING;
			case "farming", "garden_visitors", "jacob_contests" -> GARDEN;
			case "fishing", "fishing_tracker", "trophy_fish" -> FISHING;
			case "slayer", "diana" -> COMBAT;
			case "foraging", "hunting" -> FORAGING;
			case "crimson_minibosses", "faction_quests", "faction_rep" -> CRIMSON;
			case "kuudra" -> KUUDRA;
			case "dungeon_map", "dungeon_score", "f7_roles", "dungeon_timers", "fire_freeze", "dungeon_recap" -> DUNGEONS;
			case "dance_room", "fruit_digging" -> OTHER;
			default -> EVERYWHERE;
		};
	}

	/** Slayer bosses are fought here. A quest you still have open while you're anywhere else doesn't count. */
	private static final Set<String> SLAYER_ISLANDS = Set.of("hub", "combat_1", "combat_3", "crimson_isle", "foraging_1", "rift");

	/**
	 * What you're doing, or null while that isn't known yet (you just switched servers). {@code mode} is Hypixel's
	 * /locraw name for the island and {@code area} its name in the tab list; either may be empty.
	 */
	public static HudPlace detect(boolean dungeon, String mode, String area, boolean fishing, boolean slayer, boolean diana) {
		if (dungeon) return DUNGEONS;
		String island = mode.isEmpty() ? island(area) : mode.toLowerCase(Locale.ROOT);
		if (island.equals("kuudra")) return KUUDRA;
		if (island.isEmpty() && area.isEmpty()) return null;
		if (fishing) return FISHING;
		if (slayer && SLAYER_ISLANDS.contains(island) || diana && island.equals("hub")) return COMBAT;
		return switch (island) {
			case "mining_1", "mining_2", "mining_3", "crystal_hollows", "mineshaft" -> MINING;
			case "garden", "farming_1" -> GARDEN;
			case "foraging_1", "foraging_2", "foraging_3", "safari" -> FORAGING;
			case "fishing_1" -> FISHING;
			case "crimson_isle" -> CRIMSON;
			case "rift" -> OTHER;
			default -> EVERYWHERE;
		};
	}

	/** The /locraw name of an area, for the seconds before Hypixel has answered. "" if it isn't one that matters here. */
	private static String island(String area) {
		return switch (area.toLowerCase(Locale.ROOT)) {
			case "hub" -> "hub";
			case "golemforge", "gold mine" -> "mining_1";
			case "deep caverns" -> "mining_2";
			case "dwarven mines" -> "mining_3";
			case "crystal hollows" -> "crystal_hollows";
			case "mineshaft", "glacite mineshafts" -> "mineshaft";
			case "garden", "the garden" -> "garden";
			case "the farming islands" -> "farming_1";
			case "the park" -> "foraging_1";
			case "galatea", "moonglade marsh" -> "foraging_2";
			case "torrhus canyon" -> "foraging_3";
			case "safari", "critter safari" -> "safari";
			case "backwater bayou" -> "fishing_1";
			case "spider's den" -> "combat_1";
			case "the end" -> "combat_3";
			case "crimson isle" -> "crimson_isle";
			case "kuudra" -> "kuudra";
			case "the rift" -> "rift";
			default -> "";
		};
	}

	private static final Set<String> QUIET = Set.of("calendar", "mayor", "skill_tracker");
	/** These stay up long after you stopped, so they go once you're doing something else. */
	private static final Set<String> LINGERS = Set.of("fishing_tracker", "trophy_fish", "slayer", "diana", "foraging");

	/** Whether a box is hidden here before you've changed anything. */
	public boolean hidesAtFirst(String id) {
		if (this == EVERYWHERE) return false;
		if (LINGERS.contains(id)) return of(id) != this;
		return (this == DUNGEONS || this == KUUDRA) && QUIET.contains(id);
	}
}
