package com.sbrat.feature.pv;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.data.ApiKey;
import com.sbrat.data.Http;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

/**
 * Looks up a player's SkyBlock profiles. Results are cached for 10 minutes, and only fetched when
 * you open the viewer: no polling or tracking, as Hypixel's API policy asks.
 */
public final class ProfileApi {
	private static final long CACHE_MS = 10 * 60_000L;
	private static final Pattern NAME = Pattern.compile("^\\w{1,16}$");
	private static final Pattern UUID_HEX = Pattern.compile("^[0-9a-f]{32}$");

	public record Result(String name, String uuid, List<ProfileData> profiles) {}

	private record Cached(Result result, long at) {}

	private static final Map<String, Cached> cache = new HashMap<>();

	private ProfileApi() {}

	public static CompletableFuture<Result> load(String playerName) {
		boolean backend = Backend.configured();
		if (!backend && !ApiKey.isSet()) {
			return CompletableFuture.failedFuture(new IllegalStateException("NO_BACKEND"));
		}
		if (!NAME.matcher(playerName).matches()) {
			return CompletableFuture.failedFuture(new IllegalStateException("\"" + playerName + "\" isn't a valid player name."));
		}
		String key = playerName.toLowerCase(Locale.ROOT);
		synchronized (cache) {
			Cached c = cache.get(key);
			if (c != null && System.currentTimeMillis() - c.at() < CACHE_MS) return CompletableFuture.completedFuture(c.result());
		}

		return CompletableFuture.allOf(Leveling.load())
				.thenCompose(v -> resolve(playerName))
				.thenCompose(id -> fetchProfiles(id[0], backend)
						.thenApply(body -> {
							JsonObject root = JsonParser.parseString(body).getAsJsonObject();
							Result r = new Result(id[1], id[0], ProfileData.parseAll(root, id[0]));
							synchronized (cache) {
								cache.put(key, new Cached(r, System.currentTimeMillis()));
							}
							return r;
						}))
				.exceptionally(e -> {
					throw new CompletionException(new IllegalStateException(describe(e)));
				});
	}

	/** Via the mod's backend if configured (the published path), otherwise the owner's own key (dev). */
	private static CompletableFuture<String> fetchProfiles(String uuid, boolean backend) {
		if (uuid == null || !uuid.matches("[0-9a-f]{32}")) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("Not a UUID"));
		}
		if (backend) {
			return Http.getFromBackend(java.net.URI.create(Backend.url() + "/v1/profiles?uuid=" + uuid));
		}
		return Http.getWithHypixelKey(Http.Endpoints.hypixelProfiles(uuid), ApiKey.get());
	}

	/** Returns {uuidWithoutDashes, correctlyCasedName}. Uses the local player directly for yourself. */
	private static CompletableFuture<String[]> resolve(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.player.getGameProfile().name().equalsIgnoreCase(name)) {
			return CompletableFuture.completedFuture(new String[]{
					mc.player.getUUID().toString().replace("-", ""), mc.player.getGameProfile().name()});
		}
		return Http.get(Http.Endpoints.mojangProfile(name)).thenApply(body -> {
			JsonObject o = JsonParser.parseString(body).getAsJsonObject();
			if (!o.has("id")) throw new IllegalStateException("No Minecraft account called " + name + ".");
			String id = o.get("id").getAsString().toLowerCase(java.util.Locale.ROOT);
			// The id goes into the next request's URL, so only accept a real 32-hex-digit UUID.
			if (!UUID_HEX.matcher(id).matches()) throw new IllegalStateException("Mojang returned an unexpected id for " + name + ".");
			String found = o.has("name") ? o.get("name").getAsString() : name;
			return new String[]{id, NAME.matcher(found).matches() ? found : name};
		});
	}

	private static String describe(Throwable e) {
		Throwable t = e;
		while ((t instanceof CompletionException || t instanceof java.util.concurrent.ExecutionException) && t.getCause() != null) {
			t = t.getCause();
		}
		if (t instanceof Http.HttpError http) {
			if (http.body != null && http.body.contains("profiles/minecraft")) return "No Minecraft account with that name.";
			return switch (http.status) {
				case 403 -> "Hypixel rejected your API key. It may have expired; make a new one on developer.hypixel.net.";
				case 429 -> "Hypixel's rate limit was hit. Wait a minute and try again.";
				case 404, 204 -> "No Minecraft account with that name.";
				default -> "Request failed (HTTP " + http.status + ").";
			};
		}
		String msg = t.getMessage();
		return msg == null ? t.toString() : msg;
	}

	public static void clearCache() {
		synchronized (cache) {
			cache.clear();
		}
	}
}
