package com.sbrat.feature.item;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.data.Http;
import com.sbrat.util.SkyblockItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Hold Shift over a weapon, tool or armor piece to see which enchants it could still get. The list of
 * enchants per item type, and which ones exclude each other (Sharpness / Smite / Bane, the ultimates...),
 * comes from the NotEnoughUpdates repository (downloaded once a day, cached).
 */
public final class MissingEnchants {
	private static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;
	private static final String CACHE = "neu-enchants.json";

	private static volatile Map<String, List<String>> byType = Map.of();
	private static volatile List<Set<String>> pools = List.of();
	private static volatile boolean loading;
	/** When the last download started: a failed one is tried again after {@link #RETRY_MS}. */
	private static volatile long lastTry;
	private static final long RETRY_MS = 5 * 60 * 1000L;

	private MissingEnchants() {}

	public static void load() {
		long now = System.currentTimeMillis();
		if (loading || !byType.isEmpty() || now - lastTry < RETRY_MS) return;
		lastTry = now;
		var cached = Http.readCache(CACHE);
		if (cached.isPresent()) {
			try { parse(cached.get()); } catch (RuntimeException ignored) { }
			// a fresh cache that parsed is enough; an unreadable one is downloaded again
			if (!byType.isEmpty() && Http.cacheAgeMillis(CACHE) < MAX_AGE_MS) return;
		}
		loading = true;
		Http.get(Http.Endpoints.NEU_ENCHANTS).thenAccept(body -> {
			parse(body);
			Http.writeCache(CACHE, body);
		}).exceptionally(e -> {
			SkyTools.LOGGER.warn("Could not download enchant data: {}", e.toString());
			return null;
		}).whenComplete((a, b) -> loading = false);
	}

	public static boolean ready() {
		return !byType.isEmpty();
	}

	/** Reads NEU's enchants.json. Public for the self-test. */
	public static void parse(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		Map<String, List<String>> types = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("enchants").entrySet()) {
			List<String> list = new ArrayList<>();
			for (JsonElement x : e.getValue().getAsJsonArray()) list.add(x.getAsString().toLowerCase(Locale.ROOT));
			types.put(e.getKey().toUpperCase(Locale.ROOT).replace('_', ' '), List.copyOf(list));
		}
		List<Set<String>> p = new ArrayList<>();
		if (root.has("enchant_pools")) {
			for (JsonElement pool : root.getAsJsonArray("enchant_pools")) {
				Set<String> set = new HashSet<>();
				for (JsonElement x : (JsonArray) pool) set.add(x.getAsString().toLowerCase(Locale.ROOT));
				p.add(Set.copyOf(set));
			}
		}
		byType = Map.copyOf(types);
		pools = List.copyOf(p);
	}

	/** The item type from the rarity line at the bottom of the lore ("LEGENDARY DUNGEON SWORD" -> SWORD). */
	public static String typeOf(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0; i--) {
			String line = " " + lore.get(i).toUpperCase(Locale.ROOT).replace('_', ' ').trim() + " ";
			if (line.isBlank()) continue;
			String best = null;
			for (String type : byType.keySet()) {
				if (line.contains(" " + type + " ") && (best == null || type.length() > best.length())) best = type;
			}
			if (best != null) return best;
			if (SkyblockItems.RARITIES.stream().anyMatch(r -> line.contains(" " + r + " "))) return null; // rarity line, unknown type
		}
		return null;
	}

	/**
	 * Enchants this item type could still have, given what it has: skips ones blocked by an enchant from the
	 * same group, and folds every ultimate into one entry when there's none yet. Public for the self-test.
	 */
	public static List<String> missing(String type, Set<String> have) {
		List<String> all = byType.get(type);
		if (all == null) return List.of();
		Set<String> owned = new HashSet<>();
		for (String h : have) owned.add(h.toLowerCase(Locale.ROOT));
		boolean hasUltimate = owned.stream().anyMatch(e -> e.startsWith("ultimate_"));
		Set<String> out = new LinkedHashSet<>();
		boolean ultimateMissing = false;
		for (String e : all) {
			if (owned.contains(e)) continue;
			if (e.startsWith("ultimate_")) {
				if (!hasUltimate) ultimateMissing = true;
				continue;
			}
			boolean blocked = false;
			for (Set<String> pool : pools) {
				if (pool.contains(e) && pool.stream().anyMatch(owned::contains)) {
					blocked = true;
					break;
				}
			}
			if (!blocked) out.add(pretty(e));
		}
		List<String> sorted = new ArrayList<>(out);
		sorted.sort(Comparator.naturalOrder());
		if (ultimateMissing) sorted.add(0, "an Ultimate enchant");
		return sorted;
	}

	public static void appendTo(ItemStack stack, List<Component> lines) {
		if (!ready()) {
			load();
			return;
		}
		String type = typeOf(SkyblockItems.lore(stack));
		if (type == null) return;
		Set<String> have = SkyblockItems.customData(stack).getCompoundOrEmpty("enchantments").keySet();
		List<String> miss = missing(type, have);
		lines.add(Component.empty());
		if (miss.isEmpty()) {
			lines.add(Component.literal("Has every enchant it can get").withStyle(ChatFormatting.GREEN));
			return;
		}
		lines.add(Component.literal("Missing enchants (" + miss.size() + "):").withStyle(ChatFormatting.GRAY));
		StringBuilder row = new StringBuilder();
		for (String m : miss) {
			if (row.length() + m.length() + 2 > 44 && !row.isEmpty()) {
				lines.add(Component.literal(" " + row).withStyle(ChatFormatting.RED));
				row.setLength(0);
			}
			if (!row.isEmpty()) row.append(", ");
			row.append(m);
		}
		if (!row.isEmpty()) lines.add(Component.literal(" " + row).withStyle(ChatFormatting.RED));
	}

	/** "bane_of_arthropods" -> "Bane of Arthropods". */
	static String pretty(String id) {
		String[] words = id.toLowerCase(Locale.ROOT).split("_");
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < words.length; i++) {
			String w = words[i];
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			boolean small = i > 0 && (w.equals("of") || w.equals("the") || w.equals("a"));
			sb.append(small ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1));
		}
		return sb.toString();
	}
}
