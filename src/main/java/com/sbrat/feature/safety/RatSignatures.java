package com.sbrat.feature.safety;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Where the rat-mod blocker's signatures come from. They're a plain, human-readable file in SB-Rat's GitHub
 * repository ({@code data/rat-signatures.json}), downloaded over HTTPS once you're in game and cached in
 * {@code config/sbrat/rat-signatures.json} for the next start. Keeping them out of the jar means SB-Rat's own
 * jar never contains webhook addresses or session-token names, without hiding or scrambling anything.
 *
 * <p>Only the JDK and Gson are used here, so {@link RatGuard} can read the cache before the game starts. The
 * download itself is started from {@link RatWarnings}, in game.
 */
public final class RatSignatures {
	/** The file in SB-Rat's repository. Read it to see exactly what is checked. */
	public static final URI SOURCE = URI.create("https://raw.githubusercontent.com/TheRatManPart2/sb-rat/main/data/rat-signatures.json");
	static final String CACHE_FILE = "rat-signatures.json";
	static final int MAX_BYTES = 256 * 1024;

	private RatSignatures() {}

	/** The cached signatures in {@code configDir}, or null if there are none yet (or the file is broken). */
	public static RatScan.Signatures readCached(Path configDir) {
		Path file = configDir.resolve(CACHE_FILE);
		try {
			if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) return null;
			return RatScan.Signatures.parse(Files.readString(file, StandardCharsets.UTF_8));
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	/** How old the cache is, in milliseconds (Long.MAX_VALUE if there is none). */
	public static long cacheAgeMillis(Path configDir) {
		try {
			return System.currentTimeMillis() - Files.getLastModifiedTime(configDir.resolve(CACHE_FILE)).toMillis();
		} catch (IOException e) {
			return Long.MAX_VALUE;
		}
	}

	/** Checks a downloaded file and, if it's valid, saves it as the cache. Returns the parsed signatures. */
	public static RatScan.Signatures accept(Path configDir, String json) throws IOException {
		RatScan.Signatures parsed = RatScan.Signatures.parse(json); // throws for a broken file: the old cache stays
		Files.createDirectories(configDir);
		Path file = configDir.resolve(CACHE_FILE);
		Path tmp = file.resolveSibling(CACHE_FILE + ".tmp");
		Files.writeString(tmp, json, StandardCharsets.UTF_8);
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		return parsed;
	}
}
