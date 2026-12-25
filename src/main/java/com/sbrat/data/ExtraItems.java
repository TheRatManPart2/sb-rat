package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Items with a recipe (or used in one) that Hypixel's item list leaves out: pets, enchanted books, attribute shards,
 * Kuudra keys, blueprint scraps and a few more. Made from the NotEnoughUpdates repo, with its IDs ("WOLF;4").
 */
public final class ExtraItems {
	private record Data(Map<String, ItemRepo.Info> items, Map<String, String> market) {}

	private static volatile Data data;

	private ExtraItems() {}

	/** The item, or null if it isn't one of these. */
	public static ItemRepo.Info get(String id) {
		return id == null ? null : data().items().get(id);
	}

	public static Collection<ItemRepo.Info> all() {
		return data().items().values();
	}

	/** The ID the bazaar uses for an item: "LIFE_STEAL;2" is sold as "ENCHANTMENT_LIFE_STEAL_2". Others are unchanged. */
	public static String marketId(String id) {
		return data().market().getOrDefault(id, id);
	}

	/** The ID of one of these items by its exact name ("Sparrow Shard"), or empty. */
	public static String idByName(String name) {
		for (ItemRepo.Info i : all()) if (i.name().equalsIgnoreCase(name)) return i.id();
		return "";
	}

	private static Data data() {
		Data d = data;
		if (d != null) return d;
		d = new Data(Map.of(), Map.of());
		try (InputStream in = ExtraItems.class.getResourceAsStream("/assets/sbrat/data/extra_items.json")) {
			if (in != null) d = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not read the extra items", e);
		}
		return data = d;
	}

	private static Data parse(JsonObject root) {
		Map<String, ItemRepo.Info> items = new LinkedHashMap<>();
		Map<String, String> market = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			items.put(e.getKey(), new ItemRepo.Info(e.getKey(), text(o, "name"), text(o, "tier"), 0, "", text(o, "material"),
					o.has("durability") ? o.get("durability").getAsInt() : 0, text(o, "skin"), text(o, "color"), "", false, false, false));
			if (o.has("market")) market.put(e.getKey(), text(o, "market"));
		}
		return new Data(items, market);
	}

	private static String text(JsonObject o, String key) {
		return o.has(key) ? o.get(key).getAsString() : "";
	}
}
