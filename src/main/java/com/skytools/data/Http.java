package com.skytools.data;

import com.skytools.SkyTools;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Shared HTTP client. Every request the mod makes goes through here, and only to the
 * public endpoints listed in {@link Endpoints}. No account or session data is ever sent.
 */
public final class Http {
	private static final HttpClient CLIENT = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NORMAL)
			.build();
	private static final Path CACHE_DIR = FabricLoader.getInstance().getConfigDir().resolve("skytools").resolve("cache");

	private Http() {}

	public static CompletableFuture<String> get(URI uri) {
		return send(uri, null);
	}

	/**
	 * GET with the player's own Hypixel API key. The key is only ever attached to requests
	 * for api.hypixel.net; anything else is refused.
	 */
	public static CompletableFuture<String> getWithHypixelKey(URI uri, String apiKey) {
		if (!"api.hypixel.net".equals(uri.getHost()) || !"https".equals(uri.getScheme())) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("API key may only be sent to api.hypixel.net"));
		}
		return send(uri, apiKey);
	}

	/** Largest response we'll accept from the profile backend (a big profile is ~1-2 MB). */
	private static final int MAX_BACKEND_BYTES = 12 * 1024 * 1024;

	/**
	 * GET from the mod's own profile backend. Requires HTTPS (except localhost for testing),
	 * and rejects oversized responses so a bad or hostile endpoint can't flood memory.
	 */
	public static CompletableFuture<String> getFromBackend(URI uri) {
		String host = uri.getHost();
		boolean localhost = host != null && (host.equals("localhost") || host.equals("127.0.0.1"));
		if (!"https".equals(uri.getScheme()) && !localhost) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("The profile backend URL must start with https://"));
		}
		HttpRequest request = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(30))
				.header("User-Agent", "SB-Rat-Mod")
				.header("Accept", "application/json")
				.GET()
				.build();
		return CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
				.thenApply(response -> {
					if (response.statusCode() != 200) throw new HttpError(response.statusCode(), host, response.body());
					if (response.body().length() > MAX_BACKEND_BYTES) throw new IllegalStateException("Backend response too large");
					return response.body();
				});
	}

	/** Thrown for non-200 responses so callers can show a useful message. */
	public static final class HttpError extends RuntimeException {
		public final int status;
		public final String body;

		HttpError(int status, String host, String body) {
			super("HTTP " + status + " from " + host);
			this.status = status;
			this.body = body;
		}
	}

	private static CompletableFuture<String> send(URI uri, String hypixelKey) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(30))
				.header("User-Agent", "SkyTools-Mod")
				.header("Accept", "application/json")
				.GET();
		if (hypixelKey != null) builder.header("API-Key", hypixelKey);
		return CLIENT.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
				.thenApply(response -> {
					if (response.statusCode() != 200) {
						throw new HttpError(response.statusCode(), uri.getHost(), response.body());
					}
					return response.body();
				});
	}

	/** Saves a response so the next game start has data before the first refresh finishes. */
	public static void writeCache(String name, String body) {
		try {
			Files.createDirectories(CACHE_DIR);
			Files.writeString(CACHE_DIR.resolve(name), body, StandardCharsets.UTF_8);
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Could not write cache {}: {}", name, e.toString());
		}
	}

	public static Optional<String> readCache(String name) {
		Path file = CACHE_DIR.resolve(name);
		if (!Files.exists(file)) return Optional.empty();
		try {
			return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
		} catch (IOException e) {
			return Optional.empty();
		}
	}

	public static long cacheAgeMillis(String name) {
		try {
			return System.currentTimeMillis() - Files.getLastModifiedTime(CACHE_DIR.resolve(name)).toMillis();
		} catch (IOException e) {
			return Long.MAX_VALUE;
		}
	}

	/** Every URL SkyTools talks to. */
	public static final class Endpoints {
		public static final URI BAZAAR = URI.create("https://api.hypixel.net/v2/skyblock/bazaar");
		public static final URI ITEMS = URI.create("https://api.hypixel.net/v2/resources/skyblock/items");
		public static final URI ELECTION = URI.create("https://api.hypixel.net/v2/resources/skyblock/election");
		public static final URI FIRESALES = URI.create("https://api.hypixel.net/v2/skyblock/firesales");
		public static final URI LOWEST_BIN = URI.create("https://sky.coflnet.com/api/prices/neu");
		public static final URI SKILLS = URI.create("https://api.hypixel.net/v2/resources/skyblock/skills");
		/** Level tables maintained by the NotEnoughUpdates project (catacombs, slayers, pets). */
		public static final URI NEU_LEVELING = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/leveling.json");
		public static final URI NEU_PETS = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/pets.json");

		/** Name → UUID (public Mojang API, no login involved). */
		public static URI mojangProfile(String name) {
			return URI.create("https://api.mojang.com/users/profiles/minecraft/" + name);
		}

		/** SkyBlock profiles of a player. Needs your own Hypixel API key. */
		public static URI hypixelProfiles(String uuidNoDashes) {
			return URI.create("https://api.hypixel.net/v2/skyblock/profiles?uuid=" + uuidNoDashes);
		}

		private Endpoints() {}
	}
}
