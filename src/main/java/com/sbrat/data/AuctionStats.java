package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Per-item auction stats from Coflnet's public API: recent median / min / max and sales volume, plus the
 * lowest and second-lowest BIN right now. Fetched lazily (when you hover an item), cached for 10 minutes,
 * and throttled so hovering through a chest never floods the API.
 */
public final class AuctionStats {
	public record Stats(double median, double min, double max, double volume, double lowest, double secondLowest,
						long fetchedAt) {}

	private static final Pattern SAFE_TAG = Pattern.compile("^[A-Z0-9_:\\-]{1,64}$");
	private static final long TTL_MS = 10 * 60_000L;
	private static final long FAILED_RETRY_MS = 5 * 60_000L;
	private static final long MIN_GAP_MS = 1200;
	private static final int MAX_CACHED = 400;

	private static final Map<String, Stats> cache = java.util.Collections.synchronizedMap(
			new LinkedHashMap<>(64, 0.75f, true) {
				@Override
				protected boolean removeEldestEntry(Map.Entry<String, Stats> eldest) {
					return size() > MAX_CACHED;
				}
			});
	private static final Map<String, Long> failedAt = new ConcurrentHashMap<>();
	private static final Set<String> inFlight = ConcurrentHashMap.newKeySet();
	private static volatile long lastRequestAt;

	private AuctionStats() {}

	/** Cached stats for an item, or null. Starts a background fetch when missing or stale. */
	public static Stats get(String tag) {
		if (tag == null || !SAFE_TAG.matcher(tag).matches()) return null;
		Stats s = cache.get(tag);
		long now = System.currentTimeMillis();
		if (s == null || now - s.fetchedAt() > TTL_MS) maybeFetch(tag, now);
		return s;
	}

	private static void maybeFetch(String tag, long now) {
		Long failed = failedAt.get(tag);
		if (failed != null && now - failed < FAILED_RETRY_MS) return;
		if (now - lastRequestAt < MIN_GAP_MS || !inFlight.add(tag)) return;
		lastRequestAt = now;
		CompletableFuture<String> history = Http.get(URI.create("https://sky.coflnet.com/api/item/price/" + tag));
		CompletableFuture<String> bin = Http.get(URI.create("https://sky.coflnet.com/api/item/price/" + tag + "/bin"))
				.exceptionally(e -> "{}");
		history.thenCombine(bin, (h, b) -> parse(h, b, System.currentTimeMillis()))
				.thenAccept(s -> {
					cache.put(tag, s);
					failedAt.remove(tag);
				})
				.exceptionally(e -> {
					failedAt.put(tag, System.currentTimeMillis());
					SkyTools.LOGGER.debug("Auction stats for {} failed: {}", tag, e.toString());
					return null;
				})
				.whenComplete((a, b) -> inFlight.remove(tag));
	}

	/** Parses Coflnet's two responses. Public for the self-test. */
	public static Stats parse(String historyJson, String binJson, long now) {
		JsonObject h = JsonParser.parseString(historyJson).getAsJsonObject();
		JsonObject b;
		try {
			JsonElement e = JsonParser.parseString(binJson == null || binJson.isBlank() ? "{}" : binJson);
			b = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
		} catch (RuntimeException ex) {
			b = new JsonObject();
		}
		return new Stats(num(h, "median"), num(h, "min"), num(h, "max"), num(h, "volume"),
				num(b, "lowest"), num(b, "secondLowest"), now);
	}

	private static double num(JsonObject o, String key) {
		JsonElement e = o.get(key);
		if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) return Double.NaN;
		double v = e.getAsDouble();
		return v > 0 ? v : Double.NaN;
	}

	/**
	 * What you actually receive when a BIN sells for {@code price}: minus the listing fee (1% under 10M,
	 * 2% under 100M, 2.5% above) and the 1% claim tax on sales of 1M or more.
	 */
	public static double afterTax(double price) {
		if (Double.isNaN(price) || price <= 0) return Double.NaN;
		double listing = price < 10_000_000 ? 0.01 : price < 100_000_000 ? 0.02 : 0.025;
		double claim = price >= 1_000_000 ? 0.01 : 0;
		return price * (1 - listing - claim);
	}
}
