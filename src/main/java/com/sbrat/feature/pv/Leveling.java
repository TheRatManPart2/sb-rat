package com.sbrat.feature.pv;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.data.Http;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * XP → level tables. Skills come from Hypixel's public skills resource; catacombs, slayer and pet
 * tables from the NotEnoughUpdates repo. All cached on disk for a day.
 */
public final class Leveling {
	private static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;

	public record Level(int level, int maxLevel, double progress, double xpIntoLevel, double xpForNext, double totalXp) {
		public boolean maxed() { return level >= maxLevel; }
		/** Level with progress, e.g. 42.37. */
		public double precise() { return maxed() ? level : level + progress; }
	}

	public record Skill(String name, int maxLevel, double[] cumulative) {}

	private static volatile Map<String, Skill> skills = Map.of();
	private static volatile double[] catacombs = new double[0];
	private static volatile Map<String, double[]> slayer = Map.of();
	private static volatile List<Double> petLevels = List.of();
	private static volatile Map<String, Integer> petOffsets = Map.of();
	private static volatile Map<String, List<Double>> customPetLevels = Map.of();
	private static volatile Map<String, Integer> customPetMax = Map.of();
	/** Pets with their own rarity offsets (Bingo levels as fast as a common pet at every rarity). */
	private static volatile Map<String, Map<String, Integer>> customPetOffsets = Map.of();

	private Leveling() {}

	public static boolean ready() {
		return !skills.isEmpty() && catacombs.length > 0 && !petLevels.isEmpty();
	}

	/** Loads all tables (cache first, download if missing or stale). */
	public static CompletableFuture<Void> load() {
		return CompletableFuture.allOf(
				fetch("skills.json", Http.Endpoints.SKILLS).thenAccept(Leveling::parseSkills),
				fetch("neu-leveling.json", Http.Endpoints.NEU_LEVELING).thenAccept(Leveling::parseNeuLeveling),
				fetch("neu-pets.json", Http.Endpoints.NEU_PETS).thenAccept(Leveling::parseNeuPets));
	}

	private static CompletableFuture<String> fetch(String cacheName, URI uri) {
		var cached = Http.readCache(cacheName);
		if (cached.isPresent() && Http.cacheAgeMillis(cacheName) < MAX_AGE_MS) {
			return CompletableFuture.completedFuture(cached.get());
		}
		return Http.get(uri).thenApply(body -> {
			Http.writeCache(cacheName, body);
			return body;
		}).exceptionally(e -> {
			SkyTools.LOGGER.warn("Could not download {}: {}", cacheName, e.toString());
			return cached.orElse("{}");
		});
	}

	private static void parseSkills(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (!root.has("skills")) return;
		Map<String, Skill> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("skills").entrySet()) {
			JsonObject s = e.getValue().getAsJsonObject();
			JsonArray levels = s.getAsJsonArray("levels");
			double[] cum = new double[levels.size()];
			for (int i = 0; i < levels.size(); i++) cum[i] = levels.get(i).getAsJsonObject().get("totalExpRequired").getAsDouble();
			out.put(e.getKey(), new Skill(s.get("name").getAsString(), s.get("maxLevel").getAsInt(), cum));
		}
		skills = Map.copyOf(out);
	}

	private static void parseNeuLeveling(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (root.has("catacombs")) catacombs = cumulative(root.getAsJsonArray("catacombs"), 50);
		if (root.has("slayer_xp")) {
			Map<String, double[]> out = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("slayer_xp").entrySet()) {
				JsonArray arr = e.getValue().getAsJsonArray();
				double[] t = new double[arr.size()];
				for (int i = 0; i < arr.size(); i++) t[i] = arr.get(i).getAsDouble(); // already cumulative
				out.put(e.getKey(), t);
			}
			slayer = Map.copyOf(out);
		}
	}

	private static void parseNeuPets(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (root.has("pet_levels")) {
			List<Double> lv = new ArrayList<>();
			for (JsonElement el : root.getAsJsonArray("pet_levels")) lv.add(el.getAsDouble());
			petLevels = List.copyOf(lv);
		}
		if (root.has("pet_rarity_offset")) petOffsets = offsets(root.getAsJsonObject("pet_rarity_offset"));
		if (root.has("custom_pet_leveling")) {
			Map<String, List<Double>> levels = new HashMap<>();
			Map<String, Integer> max = new HashMap<>();
			Map<String, Map<String, Integer>> own = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("custom_pet_leveling").entrySet()) {
				JsonObject o = e.getValue().getAsJsonObject();
				if (o.has("pet_levels")) {
					List<Double> l = new ArrayList<>();
					for (JsonElement el : o.getAsJsonArray("pet_levels")) l.add(el.getAsDouble());
					levels.put(e.getKey(), List.copyOf(l));
				}
				if (o.has("rarity_offset")) own.put(e.getKey(), offsets(o.getAsJsonObject("rarity_offset")));
				if (o.has("max_level")) max.put(e.getKey(), o.get("max_level").getAsInt());
			}
			customPetLevels = Map.copyOf(levels);
			customPetMax = Map.copyOf(max);
			customPetOffsets = Map.copyOf(own);
		}
	}

	private static Map<String, Integer> offsets(JsonObject o) {
		Map<String, Integer> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.entrySet()) out.put(e.getKey(), e.getValue().getAsInt());
		return Map.copyOf(out);
	}

	/** Per-level XP list → cumulative totals, limited to {@code limit} levels. */
	private static double[] cumulative(JsonArray perLevel, int limit) {
		int n = Math.min(limit, perLevel.size());
		double[] out = new double[n];
		double total = 0;
		for (int i = 0; i < n; i++) {
			total += perLevel.get(i).getAsDouble();
			out[i] = total;
		}
		return out;
	}

	/** Level from cumulative thresholds where cumulative[i] is the total XP needed for level i+1. */
	public static Level fromCumulative(double xp, double[] cumulative, int maxLevel) {
		int level = 0;
		while (level < cumulative.length && level < maxLevel && xp >= cumulative[level]) level++;
		if (level >= maxLevel || level >= cumulative.length) {
			return new Level(level, maxLevel, 1, 0, 0, xp);
		}
		double prev = level == 0 ? 0 : cumulative[level - 1];
		double need = cumulative[level] - prev;
		double into = xp - prev;
		return new Level(level, maxLevel, need > 0 ? into / need : 0, into, need, xp);
	}

	public static Map<String, Skill> skills() {
		return skills;
	}

	public static Level skill(String key, double xp) {
		Skill s = skills.get(key);
		if (s == null) return new Level(0, 0, 0, 0, 0, xp);
		return fromCumulative(xp, s.cumulative(), s.maxLevel());
	}

	public static Level catacombs(double xp) {
		return fromCumulative(xp, catacombs, 50);
	}

	public static Level slayer(String boss, double xp) {
		double[] t = slayer.get(boss);
		if (t == null) return new Level(0, 0, 0, 0, 0, xp);
		return fromCumulative(xp, t, t.length);
	}

	public static Level pet(String type, String tier, double xp) {
		int offset = customPetOffsets.getOrDefault(type, petOffsets).getOrDefault(tier, 0);
		List<Double> table = new ArrayList<>();
		for (int i = offset; i < Math.min(petLevels.size(), offset + 99); i++) table.add(petLevels.get(i));
		int max = 100;
		List<Double> custom = customPetLevels.get(type);
		if (custom != null) {
			table.addAll(custom);
			max = customPetMax.getOrDefault(type, 100);
		}
		double[] cum = new double[table.size()];
		double total = 0;
		for (int i = 0; i < table.size(); i++) {
			total += table.get(i);
			cum[i] = total;
		}
		// Pets start at level 1, so the thresholds are for levels 2..max.
		Level l = fromCumulative(xp, cum, max - 1);
		return new Level(l.level() + 1, max, l.progress(), l.xpIntoLevel(), l.xpForNext(), xp);
	}
}
