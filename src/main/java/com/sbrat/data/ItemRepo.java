package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Every SkyBlock item's name, rarity and NPC sell price, from Hypixel's public items resource. */
public final class ItemRepo {
	private static final String CACHE = "items.json";
	private static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;

	/**
	 * @param material   legacy (1.8) material name, e.g. "SKULL_ITEM"
	 * @param durability legacy damage value (picks the colour for wool, dye, glass...)
	 * @param skin       base64 head texture for player-head items, or empty
	 * @param color      leather colour as "r,g,b", or empty
	 * @param itemModel  Hypixel resource-pack model ID, or empty
	 * @param salvageable Hypixel's "rarity_salvageable" flag: common mob gear the Blacksmith salvages (not chest loot)
	 * @param dungeonItem Hypixel's "dungeon_item" flag
	 */
	public record Info(String id, String name, String tier, double npcSellPrice, String category,
					   String material, int durability, String skin, String color, String itemModel, boolean glowing,
					   boolean salvageable, boolean dungeonItem) {}

	private static volatile Map<String, Info> items = Map.of();
	private static volatile Map<String, List<String>> idsByName = Map.of();
	private static final AtomicBoolean loading = new AtomicBoolean();

	private ItemRepo() {}

	public static Info get(String id) {
		Info info = items.get(id);
		return info != null ? info : ExtraItems.get(id);
	}

	/**
	 * SkyBlock ID for an exact item name (case-insensitive), or empty. Of several items with that name, it's the one
	 * on the bazaar, else one on the auction house (the plain one rather than the "STARRED_" dungeon version).
	 */
	public static String idByName(String name) {
		return pick(idsByName.getOrDefault(name.toLowerCase(Locale.ROOT), List.of()),
				id -> Prices.bazaar(id) != null, id -> !Double.isNaN(Prices.lowestBin(id)));
	}

	/** The ID to use of several items with one name (see {@link #idByName}); empty if there are none. Public for the tests. */
	public static String pick(List<String> ids, java.util.function.Predicate<String> onBazaar, java.util.function.Predicate<String> onAuction) {
		if (ids.size() < 2) return ids.isEmpty() ? "" : ids.get(0);
		List<String> best = new ArrayList<>(ids);
		best.sort(Comparator.comparing((String id) -> !onBazaar.test(id)).thenComparing(id -> !onAuction.test(id))
				.thenComparing(id -> id.startsWith("STARRED_")).thenComparing(String::length).thenComparing(Comparator.naturalOrder()));
		return best.get(0);
	}

	private static void setItems(Map<String, Info> map) {
		Map<String, List<String>> names = new HashMap<>();
		for (Info info : map.values()) names.computeIfAbsent(info.name().toLowerCase(Locale.ROOT), k -> new ArrayList<>(1)).add(info.id());
		items = map;
		idsByName = Map.copyOf(names);
	}

	/** Every known item in Hypixel's list (not {@link ExtraItems}). */
	public static java.util.Collection<Info> all() {
		return items.values();
	}

	public static int count() {
		return items.size();
	}

	public static String displayName(String id) {
		Info info = get(id);
		return info != null ? info.name() : Recipes.COINS.equals(id) ? "Coins" : id;
	}

	/** Loads from disk cache right away, then refreshes from the API if the cache is older than a day. */
	public static void load() {
		Http.readCache(CACHE).ifPresent(body -> {
			try {
				setItems(parse(body));
			} catch (RuntimeException e) {
				SkyTools.LOGGER.warn("Item cache unreadable, will re-download");
			}
		});
		if (items.isEmpty() || Http.cacheAgeMillis(CACHE) > MAX_AGE_MS) refresh();
	}

	public static void refresh() {
		if (!loading.compareAndSet(false, true)) return;
		Http.get(Http.Endpoints.ITEMS)
				.thenAccept(body -> {
					setItems(parse(body));
					Http.writeCache(CACHE, body);
					SkyTools.LOGGER.info("Loaded {} SkyBlock items", items.size());
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Item list download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> loading.set(false));
	}

	private static Map<String, Info> parse(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		Map<String, Info> out = new HashMap<>();
		for (JsonElement el : root.getAsJsonArray("items")) {
			JsonObject o = el.getAsJsonObject();
			String id = o.get("id").getAsString();
			String skin = "";
			if (o.has("skin")) {
				JsonElement s = o.get("skin");
				if (s.isJsonObject() && s.getAsJsonObject().has("value")) skin = s.getAsJsonObject().get("value").getAsString();
				else if (s.isJsonPrimitive()) skin = s.getAsString();
			}
			out.put(id, new Info(
					id,
					o.has("name") ? cleanName(o.get("name").getAsString()) : id,
					o.has("tier") ? o.get("tier").getAsString() : "",
					o.has("npc_sell_price") ? o.get("npc_sell_price").getAsDouble() : 0,
					o.has("category") ? o.get("category").getAsString() : "",
					o.has("material") ? o.get("material").getAsString() : "",
					o.has("durability") ? o.get("durability").getAsInt() : 0,
					skin,
					o.has("color") ? o.get("color").getAsString() : "",
					o.has("item_model") ? o.get("item_model").getAsString() : "",
					o.has("glowing") && o.get("glowing").getAsBoolean(),
					o.has("rarity_salvageable") && o.get("rarity_salvageable").getAsBoolean(),
					o.has("dungeon_item") && o.get("dungeon_item").getAsBoolean()));
		}
		return Map.copyOf(out);
	}

	/**
	 * An item name as players see it: no colour codes, and none of the {@code %%red%%}-style colour placeholders
	 * Hypixel leaves in a few names ("%%red%%Volcanic Rock"). Public for the self-test.
	 */
	public static String cleanName(String s) {
		return s.replaceAll("§.", "").replaceAll("%%[A-Za-z_]+%%", "").replaceAll("\\s+", " ").trim();
	}

	/** Finds items whose name or ID contains the query, best matches first. */
	public static List<Info> search(String query, int limit) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		String qId = q.replace(' ', '_').toUpperCase(Locale.ROOT);
		List<Info> exact = new ArrayList<>();
		List<Info> partial = new ArrayList<>();
		for (Info info : items.values()) {
			String name = info.name().toLowerCase(Locale.ROOT);
			if (name.equals(q) || info.id().equals(qId)) exact.add(info);
			else if (name.contains(q) || info.id().contains(qId)) partial.add(info);
		}
		partial.sort(Comparator.comparingInt((Info i) -> i.name().length()).thenComparing(Info::name));
		List<Info> out = new ArrayList<>(exact);
		for (Info info : partial) {
			if (out.size() >= limit) break;
			out.add(info);
		}
		return out.size() > limit ? out.subList(0, limit) : out;
	}

	public static List<String> allNames() {
		List<String> names = new ArrayList<>(items.size());
		for (Info info : items.values()) names.add(info.name());
		return names;
	}
}
