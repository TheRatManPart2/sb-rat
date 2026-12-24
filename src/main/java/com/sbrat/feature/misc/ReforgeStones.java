package com.sbrat.feature.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reforge names and the reforge stone that gives each one, so a Bazaar search for a reforge ("Ancient") finds
 * its stone ("Precursor Gear"). Hypixel's item list doesn't say which reforge a stone gives, so the pairs are
 * listed here.
 */
public final class ReforgeStones {
	private ReforgeStones() {}

	/** Lower-case reforge name -> reforge stone's name in game. */
	public static final Map<String, String> STONES = new TreeMap<>(Map.ofEntries(
			// swords and bows
			Map.entry("ancient", "Precursor Gear"),
			Map.entry("fabled", "Dragon Claw"),
			Map.entry("withered", "Wither Blood"),
			Map.entry("suspicious", "Suspicious Vial"),
			Map.entry("gilded", "Midas Jewel"),
			Map.entry("warped", "Warped Stone"),
			Map.entry("spiritual", "Spirit Stone"),
			Map.entry("precise", "Optical Lens"),
			Map.entry("headstrong", "Kaleidoscopic Mineral"),
			Map.entry("bulky", "Bulky Stone"),
			Map.entry("dirty", "Bottle of Sand"),
			Map.entry("jerry's", "Jerry Stone"),
			Map.entry("fanged", "Full-Jaw Fanging Kit"),
			Map.entry("coldfused", "Entropy Suppressor"),
			// armor
			Map.entry("renowned", "Dragon Horn"),
			Map.entry("giant", "Giant Tooth"),
			Map.entry("necrotic", "Necromancer's Brooch"),
			Map.entry("loving", "Red Scarf"),
			Map.entry("perfect", "Diamond Atom"),
			Map.entry("spiked", "Dragon Scale"),
			Map.entry("cubic", "Molten Cube"),
			Map.entry("reinforced", "Rare Diamond"),
			Map.entry("empowered", "Sadan's Brooch"),
			Map.entry("hyper", "End Stone Geode"),
			Map.entry("jaded", "Jaderald"),
			Map.entry("festive", "Frozen Bauble"),
			Map.entry("ridiculous", "Red Nose"),
			Map.entry("submerged", "Deep Sea Orb"),
			Map.entry("undead", "Premium Flesh"),
			Map.entry("bustling", "SkyMart Brochure"),
			Map.entry("mossy", "Overgrown Grass"),
			Map.entry("snowy", "Terry's Snowglobe"),
			Map.entry("strengthened", "Searing Stone"),
			Map.entry("waxed", "Blaze Wax"),
			Map.entry("fortified", "Meteor Chunk"),
			Map.entry("glistening", "Shiny Prism"),
			Map.entry("ambered", "Amber Material"),
			Map.entry("mithraic", "Pure Mithril"),
			Map.entry("bloody", "Beating Heart"),
			Map.entry("squeaky", "Squeaky Toy"),
			// tools, hoes, axes, rods and equipment
			Map.entry("fruitful", "Black Diamond"),
			Map.entry("magnetic", "Lapis Crystal"),
			Map.entry("fleet", "Diamonite"),
			Map.entry("stellar", "Petrified Starfall"),
			Map.entry("heated", "Scorched Topaz"),
			Map.entry("auspicious", "Dwarven Geode"),
			Map.entry("refined", "Andesite Whetstone"),
			Map.entry("blessed", "Blessed Fruit"),
			Map.entry("earthy", "Large Walnut"),
			Map.entry("bountiful", "Golden Ball"),
			Map.entry("moil", "Moil Log"),
			Map.entry("toil", "Rotting Branch"),
			Map.entry("rooted", "Burrowing Spores"),
			Map.entry("blooming", "Flowering Bouquet"),
			Map.entry("salty", "Salt Cube"),
			Map.entry("treacherous", "Rusty Anchor"),
			Map.entry("lucky", "Lucky Dice"),
			Map.entry("stiff", "Hardened Wood"),
			Map.entry("chomp", "Kuudra Mandible"),
			Map.entry("pitchin'", "Pitchin' Koi"),
			Map.entry("dimensional", "Titanium Tesseract")));

	/** The stone for a search that is exactly a reforge name ("Ancient", " ancient "), or null. Public for the self-test. */
	public static String stoneFor(String search) {
		if (search == null) return null;
		return STONES.get(search.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT));
	}

	/** Stones whose reforge name starts with what's typed ("anc" -> Precursor Gear), at least two letters. */
	public static List<String> stonesStartingWith(String typed) {
		String t = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		if (t.length() < 2) return out;
		for (var e : STONES.entrySet()) if (e.getKey().startsWith(t)) out.add(e.getValue());
		return out;
	}
}
