package com.sbrat.feature.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import net.minecraft.core.BlockPos;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Where every SkyBlock NPC stands, by island (Hypixel's /locraw "mode": hub, crimson_isle, mining_2...). Bundled in
 * {@code assets/sbrat/data/npc_locations.json}, built from the NotEnoughUpdates repo's NPC entries (MIT).
 */
public final class NpcLocations {
	public record Npc(String name, String island, BlockPos pos) {}

	/** Island key -> lower-case name -> NPC. */
	private static Map<String, Map<String, Npc>> byIsland;

	/** Island keys -> names people know them by. */
	private static final Map<String, String> ISLAND_NAMES = Map.ofEntries(
			Map.entry("hub", "the Hub"), Map.entry("mining_1", "the Gold Mine"), Map.entry("mining_2", "the Deep Caverns"),
			Map.entry("mining_3", "the Dwarven Mines"), Map.entry("crystal_hollows", "the Crystal Hollows"),
			Map.entry("combat_1", "the Spider's Den"), Map.entry("combat_3", "The End"), Map.entry("farming_1", "The Farming Islands"),
			Map.entry("foraging_1", "The Park"), Map.entry("foraging_2", "Galatea"), Map.entry("foraging_3", "Torrhus Canyon"),
			Map.entry("winter", "Jerry's Workshop"), Map.entry("dungeon_hub", "the Dungeon Hub"), Map.entry("crimson_isle", "the Crimson Isle"),
			Map.entry("fishing_1", "the Backwater Bayou"), Map.entry("lotus_atoll", "the Lotus Atoll"), Map.entry("safari", "the Safari"),
			Map.entry("rift", "The Rift"), Map.entry("garden", "The Garden"), Map.entry("dynamic", "your Private Island"));

	private NpcLocations() {}

	/** "the Crimson Isle" for "crimson_isle"; the key itself if unknown. */
	public static String islandName(String island) {
		return ISLAND_NAMES.getOrDefault(island, island);
	}

	private static Map<String, Map<String, Npc>> data() {
		if (byIsland == null) {
			Map<String, Map<String, Npc>> out = new LinkedHashMap<>();
			try (InputStream in = NpcLocations.class.getResourceAsStream("/assets/sbrat/data/npc_locations.json")) {
				if (in != null) out = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			} catch (Exception ex) {
				SkyTools.LOGGER.error("Could not read NPC locations", ex);
			}
			byIsland = out;
		}
		return byIsland;
	}

	/** Reads {@code {"island": {"Name": [x, y, z]}}}. Public for the self-test. */
	public static Map<String, Map<String, Npc>> parse(JsonObject root) {
		Map<String, Map<String, Npc>> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> island : root.entrySet()) {
			if (!island.getValue().isJsonObject()) continue;
			Map<String, Npc> npcs = new LinkedHashMap<>();
			for (Map.Entry<String, JsonElement> e : island.getValue().getAsJsonObject().entrySet()) {
				if (!e.getValue().isJsonArray()) continue;
				JsonArray a = e.getValue().getAsJsonArray();
				if (a.size() < 3) continue;
				npcs.put(e.getKey().toLowerCase(Locale.ROOT),
						new Npc(e.getKey(), island.getKey(), new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt())));
			}
			out.put(island.getKey(), npcs);
		}
		return out;
	}

	/** An NPC on this island by name (any case), or null. */
	public static Npc find(String island, String name) {
		Map<String, Npc> npcs = data().get(island);
		return npcs == null || name == null ? null : npcs.get(name.trim().toLowerCase(Locale.ROOT));
	}

	/** Every NPC with this name on any island, the given island first. */
	public static List<Npc> everywhere(String name, String preferIsland) {
		List<Npc> out = new ArrayList<>();
		Npc here = find(preferIsland, name);
		if (here != null) out.add(here);
		String key = name.trim().toLowerCase(Locale.ROOT);
		for (Map<String, Npc> npcs : data().values()) {
			Npc n = npcs.get(key);
			if (n != null && n != here) out.add(n);
		}
		return out;
	}

	/** Every NPC name, sorted, for command suggestions. */
	public static List<String> names() {
		TreeSet<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (Map<String, Npc> npcs : data().values()) for (Npc n : npcs.values()) out.add(n.name());
		return new ArrayList<>(out);
	}

	/** The longest NPC name on this island that appears as whole words in {@code text}, or null. */
	public static Npc mentionedIn(String text, String island) {
		return mentionedIn(text, data().get(island));
	}

	/** Same, against a given island map. Public for the self-test. */
	public static Npc mentionedIn(String text, Map<String, Npc> npcs) {
		if (npcs == null || text == null || text.isBlank()) return null;
		String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ") + " ";
		Npc best = null;
		for (Map.Entry<String, Npc> e : npcs.entrySet()) {
			String key = e.getKey().replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ").trim();
			if (key.length() < 3) continue;
			if (t.contains(" " + key + " ") && (best == null || key.length() > best.name().length())) best = e.getValue();
		}
		return best;
	}
}
