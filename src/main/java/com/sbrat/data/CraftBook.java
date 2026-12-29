package com.sbrat.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every crafting table and Forge recipe at once, from craft_recipes.json (written by tools/make_craft_data.py), for
 * comparing them all. {@link Recipes} is for looking at one item: it's always up to date but downloads each item.
 */
public final class CraftBook {
	/**
	 * One way to make an item.
	 *
	 * @param vanilla Minecraft's own recipe, which gives no Carpentry XP
	 * @param seconds how long the Forge takes, 0 for a crafting table
	 * @param need    what you need to have unlocked ("Sugar Cane VIII"), or empty
	 */
	public record Way(String id, boolean forge, boolean vanilla, int makes, long seconds, Map<String, Integer> parts, String need) {}

	private static volatile Map<String, List<Way>> ways;

	private CraftBook() {}

	/** Every way to make an item; empty if there's none. */
	public static List<Way> of(String id) {
		return all().getOrDefault(id, List.of());
	}

	public static Map<String, List<Way>> all() {
		Map<String, List<Way>> w = ways;
		if (w != null) return w;
		w = Map.of();
		try (InputStream in = CraftBook.class.getResourceAsStream("/assets/sbrat/data/craft_recipes.json")) {
			if (in != null) w = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not read the craft recipes", e);
		}
		return ways = w;
	}

	/** Public for the tests. */
	public static Map<String, List<Way>> parse(JsonObject root) {
		Map<String, List<Way>> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			String need = o.has("need") ? o.get("need").getAsString() : "";
			List<Way> list = new ArrayList<>();
			for (JsonElement el : o.getAsJsonArray("ways")) {
				JsonArray a = el.getAsJsonArray();
				String kind = a.get(0).getAsString();
				Map<String, Integer> parts = new LinkedHashMap<>();
				for (String part : a.get(3).getAsString().split(" ")) {
					int star = part.lastIndexOf('*');
					parts.merge(part.substring(0, star), Integer.parseInt(part.substring(star + 1)), Integer::sum);
				}
				list.add(new Way(e.getKey(), kind.equals("F"), kind.equals("V"), a.get(1).getAsInt(), a.get(2).getAsLong(),
						Collections.unmodifiableMap(parts), need));
			}
			out.put(e.getKey(), List.copyOf(list));
		}
		return Collections.unmodifiableMap(out);
	}
}
