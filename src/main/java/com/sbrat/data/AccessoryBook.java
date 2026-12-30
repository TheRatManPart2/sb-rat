package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every accessory's rarity, Accessory Power (called Magical Power until July 2026) and family, from accessories.json
 * (written by tools/make_craft_data.py).
 */
public final class AccessoryBook {
	/**
	 * @param power  Accessory Power without a Recombobulator
	 * @param family shared by accessories that upgrade into each other, of which only the best counts; its own ID if it has none
	 * @param tier   its place in the family, 0 is the lowest
	 * @param bound  Soulbound, so it's never for sale
	 */
	public record Accessory(String id, String rarity, int power, String family, int tier, boolean bound) {}

	private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE");
	private static final int[] POWER = {3, 5, 8, 12, 16, 22, 28};
	private static volatile Map<String, Accessory> accessories;

	private AccessoryBook() {}

	/** Accessory Power an accessory of this rarity gives; 0 for the special ones. */
	public static int power(String rarity) {
		int i = RARITIES.indexOf(rarity);
		return i < 0 ? 0 : POWER[i];
	}

	/** The rarity a Recombobulator 3000 makes of this one; the same if it can't go up. */
	public static String recombobulated(String rarity) {
		int i = RARITIES.indexOf(rarity);
		return i < 0 || i >= RARITIES.indexOf("MYTHIC") ? rarity : RARITIES.get(i + 1);
	}

	/** Some accessories count more than their rarity says: the Hegemony Artifact counts double. */
	public static int power(String id, String rarity) {
		return power(rarity) * ("HEGEMONY_ARTIFACT".equals(id) ? 2 : 1);
	}

	/** The accessory, or null if SB-Rat doesn't know it. */
	public static Accessory get(String id) {
		return all().get(id);
	}

	public static Map<String, Accessory> all() {
		Map<String, Accessory> a = accessories;
		if (a != null) return a;
		a = Map.of();
		try (InputStream in = AccessoryBook.class.getResourceAsStream("/assets/sbrat/data/accessories.json")) {
			if (in != null) a = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not read the accessories", e);
		}
		return accessories = a;
	}

	private static Map<String, Accessory> parse(JsonObject root) {
		Map<String, Accessory> out = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			String id = e.getKey(), rarity = o.get("rarity").getAsString();
			out.put(id, new Accessory(id, rarity, o.has("power") ? o.get("power").getAsInt() : power(id, rarity),
					o.has("family") ? o.get("family").getAsString() : id, o.has("tier") ? o.get("tier").getAsInt() : 0, o.has("bound")));
		}
		return java.util.Collections.unmodifiableMap(out);
	}
}
