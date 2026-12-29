package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockState;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bazaar prices (Hypixel public API) and lowest BIN prices (Coflnet public API).
 * Refreshed on a timer while on SkyBlock.
 */
public final class Prices {
	public record Bazaar(double instaBuy, double instaSell, long buyWeek, long sellWeek, int buyOrders, int sellOrders) {}

	private static volatile Map<String, Bazaar> bazaar = Map.of();
	private static volatile Map<String, Double> lowestBin = Map.of();
	private static volatile long lastBazaarFetch;
	private static volatile long lastBinFetch;
	private static volatile long bazaarUpdatedAt;
	private static volatile long binsUpdatedAt;
	private static final AtomicBoolean fetchingBazaar = new AtomicBoolean();
	private static final AtomicBoolean fetchingBin = new AtomicBoolean();

	private Prices() {}

	public static Bazaar bazaar(String id) {
		return bazaar.get(id);
	}

	public static Map<String, Bazaar> allBazaar() {
		return bazaar;
	}

	/** Lowest BIN, or NaN if the item isn't on the auction house. */
	public static double lowestBin(String id) {
		Double v = lowestBin.get(id);
		return v == null ? Double.NaN : v;
	}

	public static double npc(String id) {
		ItemRepo.Info info = ItemRepo.get(id);
		return info == null ? 0 : info.npcSellPrice();
	}

	/**
	 * Best single number for "what is one of these worth": bazaar insta-sell, else lowest BIN,
	 * else NPC sell price. NaN if unknown.
	 */
	public static double value(String id) {
		Bazaar bz = bazaar.get(id);
		if (bz != null && bz.instaSell() > 0) return Math.max(bz.instaSell(), npc(id)); // an NPC always pays at least its price
		double bin = lowestBin(id);
		if (!Double.isNaN(bin)) return bin;
		double npc = npc(id);
		return npc > 0 ? npc : Double.NaN;
	}

	/** Every lowest BIN: pets as "ENDER_DRAGON;4", everything else by Hypixel's ID (Coflnet's "WOOL-10" is "WOOL:10"). */
	public static Map<String, Double> allBins() {
		return lowestBin;
	}

	public static int bazaarCount() { return bazaar.size(); }
	public static int binCount() { return lowestBin.size(); }
	/** When the prices were last downloaded; 0 while they're still the ones from last time. */
	public static long bazaarUpdatedAt() { return bazaarUpdatedAt; }
	public static long binsUpdatedAt() { return binsUpdatedAt; }

	/** Shows the prices from last time until the first download arrives. Read in the background (the files are big). */
	public static void loadCache() {
		CompletableFuture.runAsync(() -> {
			Http.readCache("bazaar.json").ifPresent(b -> {
				try { setBazaar(parseBazaar(b), true); } catch (RuntimeException ignored) { }
			});
			Http.readCache("lowestbin.json").ifPresent(b -> {
				try { setBins(parseBins(b), true); } catch (RuntimeException ignored) { }
			});
		});
	}

	/** Prices from the cache never replace ones that are already here. */
	private static synchronized void setBazaar(Map<String, Bazaar> prices, boolean fromCache) {
		if (!fromCache || bazaar.isEmpty()) bazaar = prices;
	}

	private static synchronized void setBins(Map<String, Double> prices, boolean fromCache) {
		if (!fromCache || lowestBin.isEmpty()) lowestBin = prices;
	}

	public static void tick() {
		if (!SkyblockState.inSkyblock()) return;
		long now = System.currentTimeMillis();
		long interval = Math.max(1, SkyToolsConfig.get().items.priceRefreshMinutes) * 60_000L;
		if (now - lastBazaarFetch >= interval) refreshBazaar();
		if (now - lastBinFetch >= interval) refreshBins(); // lowest BINs move fast: refresh as often as the bazaar
	}

	public static void refreshAll() {
		refreshBazaar();
		refreshBins();
	}

	public static void refreshBazaar() {
		if (!fetchingBazaar.compareAndSet(false, true)) return;
		lastBazaarFetch = System.currentTimeMillis();
		Http.get(Http.Endpoints.BAZAAR)
				.thenAccept(body -> {
					Map<String, Bazaar> prices = parseBazaar(body);
					if (prices.isEmpty()) throw new IllegalStateException("no prices in the answer"); // keep the old ones
					setBazaar(prices, false);
					bazaarUpdatedAt = System.currentTimeMillis();
					Http.writeCache("bazaar.json", body);
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Bazaar download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> fetchingBazaar.set(false));
	}

	public static void refreshBins() {
		if (!fetchingBin.compareAndSet(false, true)) return;
		lastBinFetch = System.currentTimeMillis();
		Http.get(Http.Endpoints.LOWEST_BIN)
				.thenAccept(body -> {
					Map<String, Double> prices = parseBins(body);
					if (prices.isEmpty()) throw new IllegalStateException("no prices in the answer");
					setBins(prices, false);
					binsUpdatedAt = System.currentTimeMillis();
					Http.writeCache("lowestbin.json", body);
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Lowest BIN download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> fetchingBin.set(false));
	}

	private static Map<String, Bazaar> parseBazaar(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		Map<String, Bazaar> out = new HashMap<>();
		if (!root.has("products")) return Map.of();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("products").entrySet()) {
			JsonObject q = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
			if (q == null) continue;
			out.put(e.getKey(), new Bazaar(
					q.get("buyPrice").getAsDouble(),
					q.get("sellPrice").getAsDouble(),
					q.get("buyMovingWeek").getAsLong(),
					q.get("sellMovingWeek").getAsLong(),
					q.get("buyOrders").getAsInt(),
					q.get("sellOrders").getAsInt()));
		}
		return Map.copyOf(out);
	}

	private static Map<String, Double> parseBins(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		Map<String, Double> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			if (e.getValue().isJsonPrimitive()) out.put(Recipes.hypixelId(e.getKey()), e.getValue().getAsDouble());
		}
		return Map.copyOf(out);
	}
}
