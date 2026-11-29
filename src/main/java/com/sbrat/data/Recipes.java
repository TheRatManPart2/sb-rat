package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Crafting recipes from the NotEnoughUpdates item repo (one small file per item, fetched only when you ask for
 * it, then cached). Ingredients are added up per item ID.
 */
public final class Recipes {
	private static final Pattern SAFE_ID = Pattern.compile("^[A-Z0-9_\\-;]{1,64}$");
	private static final String BASE = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
	/** Ingredients (ID -> count) per item; an empty map means "no crafting recipe". */
	private static final Map<String, Map<String, Integer>> cache = new ConcurrentHashMap<>();
	private static final Set<String> inFlight = ConcurrentHashMap.newKeySet();
	private static volatile long lastRequestAt;

	private Recipes() {}

	/** Cached ingredients for an item (empty = no recipe), or null while it's being fetched. */
	public static Map<String, Integer> get(String id) {
		if (id == null || !SAFE_ID.matcher(id).matches()) return Map.of();
		Map<String, Integer> r = cache.get(id);
		if (r == null) fetch(id);
		return r;
	}

	/** Ingredients if already downloaded (never starts a download), else null. */
	public static Map<String, Integer> cached(String id) {
		return id == null ? null : cache.get(id);
	}

	private static void fetch(String id) {
		long now = System.currentTimeMillis();
		if (now - lastRequestAt < 400 || !inFlight.add(id)) return;
		lastRequestAt = now;
		Http.get(URI.create(BASE + id + ".json"))
				.thenAccept(body -> cache.put(id, parse(body)))
				.exceptionally(e -> {
					cache.put(id, Map.of()); // no such file: no recipe
					SkyTools.LOGGER.debug("No recipe for {}: {}", id, e.toString());
					return null;
				})
				.whenComplete((a, b) -> inFlight.remove(id));
	}

	/** Ingredients from an NEU item file's "recipe" (slots A1..C3 of "ID:count"). Public for the self-test. */
	public static Map<String, Integer> parse(String json) {
		Map<String, Integer> out = new LinkedHashMap<>();
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			if (!o.has("recipe") || !o.get("recipe").isJsonObject()) return Map.of();
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("recipe").entrySet()) {
				if (!e.getValue().isJsonPrimitive()) continue;
				String v = e.getValue().getAsString().trim();
				if (v.isEmpty() || !e.getKey().matches("[ABC][123]")) continue;
				int colon = v.lastIndexOf(':');
				String ing = colon > 0 ? v.substring(0, colon) : v;
				int n = 1;
				if (colon > 0) {
					try {
						n = (int) Double.parseDouble(v.substring(colon + 1));
					} catch (NumberFormatException ignored) {
						// keep 1
					}
				}
				out.merge(ing, n, Integer::sum);
			}
		} catch (RuntimeException e) {
			return Map.of();
		}
		return Map.copyOf(out);
	}

	/** What it costs to buy one of an ingredient: bazaar buy price, else lowest BIN; NaN if unknown. */
	public static double buyPrice(String id) {
		Prices.Bazaar bz = Prices.bazaar(id);
		if (bz != null && bz.instaBuy() > 0) return bz.instaBuy();
		return Prices.lowestBin(id);
	}

	/** {total cost, 1 if any ingredient has no price} for a recipe. Public for the self-test. */
	public static double[] cost(Map<String, Integer> ingredients) {
		double total = 0;
		boolean missing = false;
		for (Map.Entry<String, Integer> e : ingredients.entrySet()) {
			double each = buyPrice(e.getKey());
			if (Double.isNaN(each)) missing = true;
			else total += each * e.getValue();
		}
		return new double[]{total, missing ? 1 : 0};
	}
}
