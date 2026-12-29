package com.sbrat.data;

import com.sbrat.SkyTools;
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
	private static final Path CACHE_DIR = FabricLoader.getInstance().getConfigDir().resolve("sbrat").resolve("cache");

	private Http() {}

	public static CompletableFuture<String> get(URI uri) {
		return withRetry(() -> send(uri, null));
	}

	/** How long to wait before asking again when a server is briefly down. */
	private static final long RETRY_SECONDS = 3;

	/** Runs a request, and once more a moment later if the server says it's briefly down (HTTP 502, 503 or 504). */
	private static <T> CompletableFuture<T> withRetry(java.util.function.Supplier<CompletableFuture<T>> request) {
		return request.get().exceptionallyCompose(e -> {
			Throwable cause = e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
			if (!(cause instanceof HttpError http) || http.status < 502 || http.status > 504) return CompletableFuture.failedFuture(e);
			return CompletableFuture.supplyAsync(request, CompletableFuture.delayedExecutor(RETRY_SECONDS, java.util.concurrent.TimeUnit.SECONDS))
					.thenCompose(next -> next);
		});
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
		if (uri.getUserInfo() != null) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("The profile backend URL can't contain a user name or password"));
		}
		HttpRequest request = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(30))
				.header("User-Agent", "SB-Rat-Mod")
				.header("Accept", "application/json")
				.GET()
				.build();
		// No redirects: the backend answers directly, and a redirect elsewhere would be unexpected.
		return NO_REDIRECTS.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
				.thenApply(response -> readText(response, host, MAX_BACKEND_BYTES));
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

	/** Largest normal API/data response we'll accept (the full item list and bazaar are a few MB). */
	private static final int MAX_RESPONSE_BYTES = 32 * 1024 * 1024;

	/** How long an answer may take to arrive once it has started: data, and whole files. */
	private static final int TEXT_SECONDS = 120, FILE_SECONDS = 600;

	/** Most redirects a normal data request follows. */
	private static final int MAX_REDIRECTS = 3;

	/**
	 * Hosts a data request may be redirected to (besides the host it asked). Everything here is a public data
	 * source the mod already uses; a redirect anywhere else is refused rather than followed.
	 */
	private static final java.util.Set<String> DATA_HOSTS = java.util.Set.of(
			"api.hypixel.net", "sky.coflnet.com", "raw.githubusercontent.com", "api.mojang.com",
			"api.github.com", "api.modrinth.com");

	private static CompletableFuture<String> send(URI uri, String hypixelKey) {
		return send(uri, hypixelKey, 0);
	}

	private static CompletableFuture<String> send(URI uri, String hypixelKey, int hops) {
		if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("Only plain https:// URLs are allowed"));
		}
		HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(30))
				.header("User-Agent", "SB-Rat")
				.header("Accept", "application/json")
				.header("Accept-Encoding", "gzip") // the price lists are megabytes of text: ask for them compressed
				.GET();
		if (hypixelKey != null) builder.header("API-Key", hypixelKey);
		// Redirects are followed by hand so each hop can be checked. A request carrying the player's API key
		// never follows one, so the key can't be forwarded anywhere; others only go on to a known data host.
		return NO_REDIRECTS.sendAsync(builder.build(), HttpResponse.BodyHandlers.ofInputStream()).thenCompose(response -> {
			int code = response.statusCode();
			if (hypixelKey == null && isRedirect(code)) {
				closeQuietly(response.body());
				URI next = redirectTarget(uri, response.headers().firstValue("location").orElse(null));
				if (next == null || hops >= MAX_REDIRECTS) {
					return CompletableFuture.failedFuture(new IllegalStateException("Refused a redirect from " + uri.getHost()));
				}
				return send(next, null, hops + 1);
			}
			return CompletableFuture.completedFuture(readText(response, uri.getHost(), MAX_RESPONSE_BYTES));
		});
	}

	private static boolean isRedirect(int code) {
		return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
	}

	/**
	 * Where a data request may be redirected: HTTPS only, no user info, default port, and either the same host
	 * or a known data host. Null if the redirect isn't allowed. Public for the self-test.
	 */
	public static URI redirectTarget(URI from, String location) {
		if (from == null || location == null || location.isBlank()) return null;
		URI next;
		try {
			next = from.resolve(location.trim());
		} catch (IllegalArgumentException e) {
			return null;
		}
		String host = next.getHost() == null ? null : next.getHost().toLowerCase(java.util.Locale.ROOT);
		if (!"https".equals(next.getScheme()) || host == null || next.getUserInfo() != null
				|| (next.getPort() != -1 && next.getPort() != 443)) return null;
		return host.equalsIgnoreCase(from.getHost()) || DATA_HOSTS.contains(host) ? next : null;
	}

	private static void closeQuietly(java.io.InputStream in) {
		try {
			in.close();
		} catch (IOException ignored) {
			// nothing to do
		}
	}

	/** Reads a response as UTF-8 text, stopping (not buffering) once it passes {@code maxBytes}. */
	private static String readText(HttpResponse<java.io.InputStream> response, String host, int maxBytes) {
		try (java.io.InputStream in = HttpBody.limited(response.body(), TEXT_SECONDS)) {
			if (response.headers().firstValueAsLong("content-length").orElse(-1) > maxBytes) {
				throw new IllegalStateException("Response from " + host + " too large");
			}
			String encoding = response.headers().firstValue("content-encoding").orElse(null);
			String body = new String(HttpBody.read(in, encoding, maxBytes, host), StandardCharsets.UTF_8);
			if (response.statusCode() != 200) throw new HttpError(response.statusCode(), host, body);
			return body;
		} catch (IOException e) {
			throw new java.util.concurrent.CompletionException(e);
		}
	}

	// ---- release downloads (auto-updater) ----

	/** The only hosts a release file may come from: GitHub, and the storage GitHub redirects downloads to. */
	private static final java.util.Set<String> RELEASE_HOSTS = java.util.Set.of(
			"github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com");
	private static final HttpClient NO_REDIRECTS = HttpClient.newBuilder()
			.connectTimeout(Duration.ofSeconds(10))
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();

	/** The only host a library update (Fabric API, Kotlin, Catharsis) may come from: Modrinth's file CDN. */
	private static final java.util.Set<String> MODRINTH_HOSTS = java.util.Set.of("cdn.modrinth.com");

	/** True if a release file may be downloaded from this URL. Public for the self-test. */
	public static boolean isReleaseHost(URI uri) {
		return isHttpsTo(uri, RELEASE_HOSTS);
	}

	/** True if a library file may be downloaded from this URL. Public for the self-test. */
	public static boolean isModrinthFileHost(URI uri) {
		return isHttpsTo(uri, MODRINTH_HOSTS);
	}

	private static boolean isHttpsTo(URI uri, java.util.Set<String> hosts) {
		return uri != null && "https".equals(uri.getScheme()) && uri.getHost() != null
				&& hosts.contains(uri.getHost().toLowerCase(java.util.Locale.ROOT)) && uri.getUserInfo() == null
				&& (uri.getPort() == -1 || uri.getPort() == 443);
	}

	/** Downloads a library jar from Modrinth's CDN, with the same per-redirect checks as {@link #downloadRelease}. */
	public static CompletableFuture<byte[]> downloadModrinthFile(URI uri, int maxBytes) {
		return download(uri, maxBytes, MODRINTH_HOSTS);
	}

	/**
	 * Downloads a GitHub release file. Redirects are followed by hand so every hop can be checked: each one
	 * must be HTTPS to a GitHub release host, and the body may not exceed {@code maxBytes}.
	 */
	public static CompletableFuture<byte[]> downloadRelease(URI uri, int maxBytes) {
		return download(uri, maxBytes, RELEASE_HOSTS, null);
	}

	/** {@link #downloadRelease(URI, int)}, telling {@code progress} how many bytes have arrived so far as it goes. */
	public static CompletableFuture<byte[]> downloadRelease(URI uri, int maxBytes, java.util.function.LongConsumer progress) {
		return download(uri, maxBytes, RELEASE_HOSTS, progress);
	}

	private static CompletableFuture<byte[]> download(URI uri, int maxBytes, java.util.Set<String> hosts) {
		return download(uri, maxBytes, hosts, null);
	}

	private static CompletableFuture<byte[]> download(URI uri, int maxBytes, java.util.Set<String> hosts, java.util.function.LongConsumer progress) {
		return CompletableFuture.supplyAsync(() -> {
			URI current = uri;
			try {
				for (int hop = 0; hop < 5; hop++) {
					if (!isHttpsTo(current, hosts)) throw new IllegalStateException("Refusing to download from " + current.getHost());
					HttpRequest request = HttpRequest.newBuilder(current)
							.timeout(Duration.ofSeconds(60))
							.header("User-Agent", "SB-Rat")
							.GET()
							.build();
					HttpResponse<java.io.InputStream> response = NO_REDIRECTS.send(request, HttpResponse.BodyHandlers.ofInputStream());
					int code = response.statusCode();
					if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
						String location = response.headers().firstValue("location").orElseThrow(
								() -> new IllegalStateException("Redirect without a location"));
						response.body().close();
						current = current.resolve(location);
						continue;
					}
					if (code != 200) {
						response.body().close();
						throw new HttpError(code, current.getHost(), "");
					}
					long declared = response.headers().firstValueAsLong("content-length").orElse(-1);
					try (java.io.InputStream in = HttpBody.limited(response.body(), FILE_SECONDS)) {
						if (declared > maxBytes) throw new IllegalStateException("Download too large");
						if (progress == null) {
							byte[] data = in.readNBytes(maxBytes + 1);
							if (data.length > maxBytes) throw new IllegalStateException("Download too large");
							return data;
						}
						java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(declared > 0 ? (int) declared : 1 << 16);
						byte[] buf = new byte[1 << 16];
						int n;
						while ((n = in.read(buf)) != -1) {
							out.write(buf, 0, n);
							if (out.size() > maxBytes) throw new IllegalStateException("Download too large");
							progress.accept(out.size());
						}
						return out.toByteArray();
					}
				}
				throw new IllegalStateException("Too many redirects");
			} catch (IOException e) {
				throw new java.util.concurrent.CompletionException(e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new java.util.concurrent.CompletionException(e);
			}
		});
	}

	/**
	 * Downloads a data file (bytes) from raw.githubusercontent.com over HTTPS, refusing anything larger than
	 * {@code maxBytes}. Used for the dungeon room files; callers check each file's sha256 themselves.
	 */
	public static CompletableFuture<byte[]> getGithubFile(URI uri, int maxBytes) {
		if (!"https".equals(uri.getScheme()) || !"raw.githubusercontent.com".equals(uri.getHost()) || uri.getUserInfo() != null) {
			return CompletableFuture.failedFuture(new IllegalArgumentException("Data files may only come from raw.githubusercontent.com"));
		}
		HttpRequest request = HttpRequest.newBuilder(uri)
				.timeout(Duration.ofSeconds(60))
				.header("User-Agent", "SB-Rat")
				.GET()
				.build();
		return withRetry(() -> NO_REDIRECTS.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).thenApply(response -> {
			try (java.io.InputStream in = HttpBody.limited(response.body(), FILE_SECONDS)) {
				if (response.statusCode() != 200) throw new HttpError(response.statusCode(), uri.getHost(), "");
				byte[] data = in.readNBytes(maxBytes + 1);
				if (data.length > maxBytes) throw new IllegalStateException("Download too large");
				return data;
			} catch (IOException e) {
				throw new java.util.concurrent.CompletionException(e);
			}
		}));
	}

	/** A file in SB-Rat's cache folder ({@code config/sbrat/cache/<relative>}); the path can't leave that folder. */
	public static Path cacheFile(String relative) {
		Path base = CACHE_DIR.toAbsolutePath().normalize();
		Path p = base.resolve(relative).normalize();
		if (!p.startsWith(base) || p.equals(base)) throw new IllegalArgumentException("Bad cache path: " + relative);
		return p;
	}

	/** Saves a response so the next game start has data before the first refresh finishes. */
	public static void writeCache(String name, String body) {
		try {
			Path file = cacheFile(name);
			Files.createDirectories(file.getParent());
			// Write to a temp file and move it into place, so a crash never leaves half a cache file.
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, body, StandardCharsets.UTF_8);
			Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException | IllegalArgumentException e) {
			SkyTools.LOGGER.warn("Could not write cache {}: {}", name, e.toString());
		}
	}

	public static Optional<String> readCache(String name) {
		try {
			Path file = cacheFile(name);
			if (!Files.isRegularFile(file) || Files.size(file) > MAX_RESPONSE_BYTES) return Optional.empty();
			return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
		} catch (IOException | IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	public static long cacheAgeMillis(String name) {
		try {
			return System.currentTimeMillis() - Files.getLastModifiedTime(cacheFile(name)).toMillis();
		} catch (IOException | IllegalArgumentException e) {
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
		/** Every fairy soul's position, per island. */
		public static final URI NEU_FAIRY_SOULS = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/fairy_souls.json");
		/** Which enchants each item type can have, and which ones exclude each other. */
		public static final URI NEU_ENCHANTS = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/enchants.json");

		/** What each RNG meter drop needs to be guaranteed. */
		public static final URI NEU_RNG = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/rngscore.json");

		/** Known scammers and ratters by UUID, kept by the SkyblockZ Discord's staff. */
		public static final URI SCAMMER_LIST = URI.create("https://raw.githubusercontent.com/skyblockz/pricecheckbot/master/scammer.json");

		/** Name → UUID (public Mojang API, no login involved). */
		public static URI mojangProfile(String name) {
			// Checked here too (not only by the caller), so nothing but a plain name can end up in the URL.
			if (name == null || !name.matches("\\w{1,16}")) throw new IllegalArgumentException("Not a Minecraft name");
			return URI.create("https://api.mojang.com/users/profiles/minecraft/" + name);
		}

		/** SkyBlock profiles of a player. Needs your own Hypixel API key. */
		public static URI hypixelProfiles(String uuidNoDashes) {
			if (uuidNoDashes == null || !uuidNoDashes.matches("[0-9a-f]{32}")) throw new IllegalArgumentException("Not a UUID");
			return URI.create("https://api.hypixel.net/v2/skyblock/profiles?uuid=" + uuidNoDashes);
		}

		private Endpoints() {}
	}
}
