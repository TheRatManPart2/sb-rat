package com.sbrat.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * What George in the Hub pays for a pet, by its type and rarity. Hypixel's API doesn't have these, so they come from
 * the SkyBlock wiki's table. Pets he doesn't buy, and prices the wiki is missing or that look like typos, are left out.
 */
public final class GeorgePrices {
	private static volatile JsonObject data;

	private GeorgePrices() {}

	/** His price for a pet ("GHOUL", "EPIC"), or NaN if it isn't known. */
	public static double price(String type, String tier) {
		JsonObject pet = data().getAsJsonObject(type.toUpperCase(Locale.ROOT));
		String rarity = tier.toUpperCase(Locale.ROOT).replace(' ', '_');
		return pet != null && pet.has(rarity) ? pet.get(rarity).getAsDouble() : Double.NaN;
	}

	/** The same from a pet item's petInfo (null for anything else). */
	public static double price(JsonObject petInfo) {
		if (petInfo == null || !petInfo.has("type") || !petInfo.has("tier")) return Double.NaN;
		return price(petInfo.get("type").getAsString(), petInfo.get("tier").getAsString());
	}

	private static JsonObject data() {
		JsonObject d = data;
		if (d != null) return d;
		d = new JsonObject();
		try (InputStream in = GeorgePrices.class.getResourceAsStream("/assets/sbrat/data/george_prices.json")) {
			if (in != null) d = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not read George's prices", e);
		}
		return data = d;
	}
}
