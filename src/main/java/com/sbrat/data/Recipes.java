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
 * Crafting and forge recipes, Kat's pet upgrades and villager trades from the NotEnoughUpdates item repo (one small
 * file per item, fetched only when you ask for it, then cached). An item file has its recipe either in "recipe" or as a list under "recipes" (enchanted items
 * and anything with more than one way to craft it); both are read. The repo writes the old damage values with a dash
 * ("INK_SACK-4") where Hypixel uses a colon ("INK_SACK:4"); everything outside this class sees Hypixel's IDs.
 */
public final class Recipes {
	private static final Pattern SAFE_ID = Pattern.compile("^[A-Z0-9_\\-;:]{1,64}$");
	private static final Pattern SLOT = Pattern.compile("[ABC][123]");
	private static final Pattern NEU_DAMAGE = Pattern.compile("(?<=[A-Z0-9_])-(\\d+)$");
	private static final Pattern BOOK = Pattern.compile("ENCHANTMENT_(.+)_(\\d+)");
	/** What the repo calls plain coins in a recipe that costs some. */
	public static final String COINS = "SKYBLOCK_COIN";
	private static final String BASE = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
	/** How deep "cheapest from scratch" breaks ingredients down. */
	private static final int MAX_DEPTH = 4;

	/** One ingredient stack in a crafting grid slot. */
	public record Slot(String id, int count) {}

	/**
	 * One way to craft an item: the 3×3 grid (row by row, null for an empty slot), the ingredients added up per
	 * item ID, how many items one craft makes, where it's made and how long that takes (0 = right away). Anything not
	 * made in a crafting table has its inputs in the first slots of the grid.
	 */
	public record Recipe(List<Slot> grid, Map<String, Integer> totals, int makes, Kind kind, long seconds) {}

	/** Where a recipe is made. */
	public enum Kind {
		CRAFT("Craft"), FORGE("Forge"), KAT("Kat"), TRADE("Trade");

		public final String label;

		Kind(String label) {
			this.label = label;
		}
	}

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
	public static String hypixelId(String neuId) {
		return NEU_DAMAGE.matcher(neuId).replaceFirst(":$1");
	}

	/**
	 * The ID an item's recipe is under: pets are "WOLF;4", books "LIFE_STEAL;2" and shards go by their name.
	 * Everything else, and any of those without a recipe, keeps its own {@code id}.
	 */
	public static String recipeId(String id, String priceId, String name) {
		String own = switch (id) {
			case "PET" -> priceId;
			case "ENCHANTED_BOOK" -> BOOK.matcher(priceId).replaceFirst("$1;$2");
			case "ATTRIBUTE_SHARD" -> ExtraItems.idByName(name.trim());
			default -> id;
		};
		return ExtraItems.get(own) != null ? own : id;
	}

	/** {@link #recipeId(String, String, String)} for a stack. */
	public static String recipeId(net.minecraft.world.item.ItemStack stack) {
		return recipeId(com.sbrat.util.SkyblockItems.skyblockId(stack), com.sbrat.util.SkyblockItems.priceId(stack),
				com.sbrat.util.SkyblockItems.name(stack));
	}

	/** True if the last download of this item's recipe failed; {@link #all} tries again after a minute. */
	public static boolean failed(String id) {
		return id != null && failedAt.containsKey(id);
	}

	/** Every recipe for an item (empty = none), or null while it's being fetched. */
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
	 * Every recipe in an NEU item file: "recipe" (slots A1..C3 of "ID:count") and the entries of
	 * "recipes" that make it, crafting first (not shops, mob drops, or villager trades whose price varies). Entries that make a different item ("overrideOutputId") are skipped. Public for the self-test.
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
					switch (type) {
						case "crafting" -> addRecipe(r, itemId, out);
						case "forge" -> add(out, inputs(r, "inputs"), r, Kind.FORGE, "duration");
						case "katgrade" -> addKat(r, out);
						case "trade" -> {
							Slot cost = r.has("min") || !r.has("cost") ? null : slot(r.get("cost").getAsString());
							if (cost != null) add(out, List.of(cost), r, Kind.TRADE, null);
						}
						default -> {}
					}
				}
			}
		} catch (RuntimeException e) {
			return List.of();
		}
		out.sort(java.util.Comparator.comparing(Recipe::kind));
		return List.copyOf(new java.util.LinkedHashSet<>(out));
	}

	/** Kat turns the pet one rarity below, some items and coins into this one. */
	private static void addKat(JsonObject r, List<Recipe> out) {
		List<Slot> in = new ArrayList<>();
		in.add(slot(r.get("input").getAsString()));
		in.addAll(inputs(r, "items"));
		int coins = r.has("coins") ? (int) r.get("coins").getAsDouble() : 0;
		if (coins > 0) in.add(new Slot(COINS, coins));
		add(out, in, r, Kind.KAT, "time");
	}

	private static List<Slot> inputs(JsonObject r, String key) {
		List<Slot> out = new ArrayList<>();
		if (r.has(key) && r.get(key).isJsonArray()) {
			for (JsonElement e : r.getAsJsonArray(key)) {
				Slot slot = e.isJsonPrimitive() ? slot(e.getAsString()) : null;
				if (slot != null) out.add(slot);
			}
		}
		return out;
	}

	private static void add(List<Recipe> out, List<Slot> inputs, JsonObject r, Kind kind, String secondsKey) {
		if (inputs.isEmpty()) return;
		Slot[] grid = new Slot[9];
		Map<String, Integer> totals = new LinkedHashMap<>();
		for (int i = 0; i < inputs.size(); i++) {
			Slot slot = inputs.get(i);
			if (i < grid.length) grid[i] = slot;
			totals.merge(slot.id(), slot.count(), Integer::sum);
		}
		long seconds = secondsKey != null && r.has(secondsKey) ? Math.max(0, (long) r.get(secondsKey).getAsDouble()) : 0;
		out.add(new Recipe(Collections.unmodifiableList(java.util.Arrays.asList(grid)), Collections.unmodifiableMap(totals), makes(r), kind, seconds));
	}

	/** How many items one craft makes. */
	private static int makes(JsonObject r) {
		if (!r.has("count") || !r.get("count").isJsonPrimitive()) return 1;
		try {
			return Math.max(1, (int) r.get("count").getAsDouble());
		} catch (RuntimeException e) {
			return 1;
		}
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
		if (totals.isEmpty()) return;
		List<Slot> slots = new ArrayList<>(9);
		Collections.addAll(slots, grid);
		out.add(new Recipe(Collections.unmodifiableList(slots), Collections.unmodifiableMap(totals), makes(r), Kind.CRAFT, 0));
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
		Prices.Bazaar bz = Prices.bazaar(ExtraItems.marketId(id));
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
		List<Recipe> rs = makeable(id);
		if (rs.isEmpty()) return null;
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

	/** An item's recipes you can make from parts: everything but villager trades. Empty while they're being fetched. */
	private static List<Recipe> makeable(String id) {
		List<Recipe> rs = all(id);
		return rs == null ? List.of() : rs.stream().filter(r -> r.kind() != Kind.TRADE).toList();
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
		List<Recipe> rs = makeable(id);
		if (rs.isEmpty()) return buy;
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
