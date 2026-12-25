package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Crafting and forge recipes from the NotEnoughUpdates item repo (one small file per item, fetched only when you ask for
 * it, then cached). An item file has its recipe either in "recipe" or as a list under "recipes" (enchanted items
 * and anything with more than one way to craft it); both are read. The repo writes the old damage values with a dash
 * ("INK_SACK-4") where Hypixel uses a colon ("INK_SACK:4"); everything outside this class sees Hypixel's IDs.
 */
public final class Recipes {
	private static final Pattern SAFE_ID = Pattern.compile("^[A-Z0-9_\\-;:]{1,64}$");
	private static final Pattern SLOT = Pattern.compile("[ABC][123]");
	private static final Pattern NEU_DAMAGE = Pattern.compile("-(\\d+)$");
	/** What the repo calls plain coins in a recipe that costs some. */
	public static final String COINS = "SKYBLOCK_COIN";
	private static final String BASE = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
	/** How deep "cheapest from scratch" breaks ingredients down. */
	private static final int MAX_DEPTH = 4;

	/** One ingredient stack in a crafting grid slot. */
	public record Slot(String id, int count) {}

	/**
	 * One way to craft an item: the 3×3 grid (row by row, null for an empty slot), the ingredients added up per
	 * item ID, and how many items one craft makes. A forge recipe has its inputs in the first slots of the grid and
	 * takes {@code forgeSeconds}; that's 0 for one made in a crafting table.
	 */
	public record Recipe(List<Slot> grid, Map<String, Integer> totals, int makes, long forgeSeconds) {}

	/** Recipes per item; an empty list means "no recipe". */
	private static final Map<String, List<Recipe>> cache = new ConcurrentHashMap<>();
	private static final Set<String> inFlight = ConcurrentHashMap.newKeySet();
	private static volatile long lastRequestAt;
	/** Items whose download failed for a reason other than "no such file", and when. */
	private static final Map<String, Long> failedAt = new ConcurrentHashMap<>();
	private static final long RETRY_MS = 60_000;

	private Recipes() {}

	/** Cached ingredients of an item's first recipe (empty = no recipe), or null while it's being fetched. */
	public static Map<String, Integer> get(String id) {
		List<Recipe> all = all(id);
		if (all == null) return null;
		return all.isEmpty() ? Map.of() : all.get(0).totals();
	}

	/** Hypixel's ID for an item in the repo: "INK_SACK-4" is "INK_SACK:4". */
	static String hypixelId(String neuId) {
		return NEU_DAMAGE.matcher(neuId).replaceFirst(":$1");
	}

	/** True if the last download of this item's recipe failed; {@link #all} tries again after a minute. */
	public static boolean failed(String id) {
		return id != null && failedAt.containsKey(id);
	}

	/** Every crafting or forge recipe for an item (empty = none), or null while it's being fetched. */
	public static List<Recipe> all(String id) {
		if (id == null || !SAFE_ID.matcher(id).matches()) return List.of();
		List<Recipe> r = cache.get(id);
		if (r == null) fetch(id);
		return r;
	}

	/** Ingredients if already downloaded (never starts a download), else null. */
	public static Map<String, Integer> cached(String id) {
		List<Recipe> r = id == null ? null : cache.get(id);
		if (r == null) return null;
		return r.isEmpty() ? Map.of() : r.get(0).totals();
	}

	private static void fetch(String id) {
		long now = System.currentTimeMillis();
		Long failed = failedAt.get(id);
		if (failed != null && now - failed < RETRY_MS) return;
		if (now - lastRequestAt < 150 || !inFlight.add(id)) return;
		lastRequestAt = now;
		Http.get(URI.create(BASE + id.replace(':', '-') + ".json"))
				.thenAccept(body -> {
					cache.put(id, parseAll(body, id));
					failedAt.remove(id);
				})
				.exceptionally(e -> {
					Throwable cause = com.sbrat.util.Retry.unwrap(e);
					if (cause instanceof Http.HttpError h && h.status == 404) {
						cache.put(id, List.of()); // no such file: no recipe
					} else {
						// network trouble or a bad file: not "no recipe", so try again in a while instead of for good
						failedAt.put(id, System.currentTimeMillis());
					}
					SkyTools.LOGGER.debug("No recipe for {}: {}", id, e.toString());
					return null;
				})
				.whenComplete((a, b) -> inFlight.remove(id));
	}

	/** Ingredients of the first recipe in an NEU item file. Public for the self-test. */
	public static Map<String, Integer> parse(String json) {
		List<Recipe> all = parseAll(json, null);
		return all.isEmpty() ? Map.of() : all.get(0).totals();
	}

	/**
	 * Every recipe in an NEU item file: "recipe" (slots A1..C3 of "ID:count") and the crafting and forge entries
	 * of "recipes". Entries that make a different item ("overrideOutputId") are skipped. Public for the self-test.
	 */
	public static List<Recipe> parseAll(String json, String itemId) {
		List<Recipe> out = new ArrayList<>();
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			if (o.has("recipe") && o.get("recipe").isJsonObject()) addRecipe(o.getAsJsonObject("recipe"), itemId, out);
			if (o.has("recipes") && o.get("recipes").isJsonArray()) {
				for (JsonElement e : o.getAsJsonArray("recipes")) {
					if (!e.isJsonObject()) continue;
					JsonObject r = e.getAsJsonObject();
					String type = r.has("type") && r.get("type").isJsonPrimitive() ? r.get("type").getAsString() : "crafting";
					if (type.equals("crafting") || type.equals("forge")) addRecipe(r, itemId, out);
				}
			}
		} catch (RuntimeException e) {
			return List.of();
		}
		return List.copyOf(out);
	}

	private static void addRecipe(JsonObject r, String itemId, List<Recipe> out) {
		if (itemId != null && r.has("overrideOutputId") && r.get("overrideOutputId").isJsonPrimitive()
				&& !hypixelId(itemId).equals(hypixelId(r.get("overrideOutputId").getAsString()))) return;
		Slot[] grid = new Slot[9];
		Map<String, Integer> totals = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : r.entrySet()) {
			if (!SLOT.matcher(e.getKey()).matches() || !e.getValue().isJsonPrimitive()) continue;
			Slot slot = slot(e.getValue().getAsString());
			if (slot == null) continue;
			grid[(e.getKey().charAt(0) - 'A') * 3 + (e.getKey().charAt(1) - '1')] = slot;
			totals.merge(slot.id(), slot.count(), Integer::sum);
		}
		long forgeSeconds = 0;
		if (r.has("inputs") && r.get("inputs").isJsonArray()) {
			int next = 0;
			for (JsonElement e : r.getAsJsonArray("inputs")) {
				Slot slot = e.isJsonPrimitive() ? slot(e.getAsString()) : null;
				if (slot == null) continue;
				if (next < grid.length) grid[next++] = slot;
				totals.merge(slot.id(), slot.count(), Integer::sum);
			}
			if (r.has("duration") && r.get("duration").isJsonPrimitive()) forgeSeconds = Math.max(0, (long) r.get("duration").getAsDouble());
		}
		if (totals.isEmpty()) return;
		int makes = 1;
		if (r.has("count") && r.get("count").isJsonPrimitive()) {
			try {
				makes = Math.max(1, (int) r.get("count").getAsDouble());
			} catch (RuntimeException ignored) {
				// keep 1
			}
		}
		List<Slot> slots = new ArrayList<>(9);
		Collections.addAll(slots, grid);
		out.add(new Recipe(Collections.unmodifiableList(slots), Collections.unmodifiableMap(totals), makes, forgeSeconds));
	}

	/** An "ID:count" ingredient (the count may be missing), or null for an empty slot. */
	private static Slot slot(String s) {
		String v = s.trim();
		if (v.isEmpty()) return null;
		int colon = v.lastIndexOf(':');
		if (colon <= 0) return new Slot(hypixelId(v), 1);
		int n = 1;
		try {
			n = Math.max(1, (int) Double.parseDouble(v.substring(colon + 1)));
		} catch (NumberFormatException ignored) {
			// keep 1
		}
		return new Slot(hypixelId(v.substring(0, colon)), n);
	}

	/** What it costs to buy one of an ingredient: bazaar buy price, else lowest BIN; NaN if unknown. */
	public static double buyPrice(String id) {
		if (COINS.equals(id)) return 1;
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

	/**
	 * The base materials for {@code amount} of an item made with {@code recipe}, crafting each ingredient
	 * yourself whenever its own recipe is cheaper than buying it (or it can't be bought), up to a few levels deep.
	 * Recipes that aren't downloaded yet are fetched, so the answer can change over the next few seconds.
	 */
	public static Map<String, Double> rawMaterials(Recipe recipe, double amount) {
		Map<String, Double> out = new LinkedHashMap<>();
		double crafts = Math.ceil(amount / recipe.makes());
		Set<String> path = new HashSet<>();
		for (Map.Entry<String, Integer> e : recipe.totals().entrySet()) {
			expand(e.getKey(), e.getValue() * crafts, 1, path, out);
		}
		return out;
	}

	private static void expand(String id, double amount, int depth, Set<String> path, Map<String, Double> out) {
		Recipe r = cheapestRecipe(id, depth, path);
		if (r == null) {
			out.merge(id, amount, Double::sum);
			return;
		}
		path.add(id);
		double crafts = Math.ceil(amount / r.makes());
		for (Map.Entry<String, Integer> e : r.totals().entrySet()) expand(e.getKey(), e.getValue() * crafts, depth + 1, path, out);
		path.remove(id);
	}

	/** The recipe worth crafting this item with, or null if buying it is cheaper (or there's no recipe). */
	private static Recipe cheapestRecipe(String id, int depth, Set<String> path) {
		if (depth > MAX_DEPTH || path.contains(id)) return null;
		List<Recipe> rs = all(id);
		if (rs == null || rs.isEmpty()) return null;
		double buy = buyPrice(id);
		Recipe best = null;
		double bestCost = Double.NaN;
		path.add(id);
		for (Recipe r : rs) {
			double c = unitCost(r, depth, path);
			if (!Double.isNaN(c) && (best == null || c < bestCost)) {
				best = r;
				bestCost = c;
			}
		}
		path.remove(id);
		if (best == null) return Double.isNaN(buy) ? rs.get(0) : null;
		return Double.isNaN(buy) || bestCost < buy ? best : null;
	}

	/** What one item costs made with this recipe, its ingredients bought or crafted, whichever is cheaper. */
	private static double unitCost(Recipe r, int depth, Set<String> path) {
		double total = 0;
		for (Map.Entry<String, Integer> e : r.totals().entrySet()) {
			double each = cheapestUnit(e.getKey(), depth + 1, path);
			if (Double.isNaN(each)) return Double.NaN;
			total += each * e.getValue();
		}
		return total / r.makes();
	}

	private static double cheapestUnit(String id, int depth, Set<String> path) {
		double buy = buyPrice(id);
		if (depth > MAX_DEPTH || path.contains(id)) return buy;
		List<Recipe> rs = all(id);
		if (rs == null || rs.isEmpty()) return buy;
		double best = buy;
		path.add(id);
		for (Recipe r : rs) {
			double c = unitCost(r, depth, path);
			if (!Double.isNaN(c) && (Double.isNaN(best) || c < best)) best = c;
		}
		path.remove(id);
		return best;
	}
}
