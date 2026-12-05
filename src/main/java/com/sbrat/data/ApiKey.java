package com.sbrat.data;

import com.sbrat.SkyTools;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * Your own Hypixel API key, used only by the profile viewer.
 *
 * Kept in its own file (config/sbrat/hypixel-api-key.txt), separate from sbrat.json,
 * so sharing your settings never shares your key. It is only ever sent to api.hypixel.net
 * (see {@link Http#getWithHypixelKey}). Never put a key in the source code or a published jar:
 * Hypixel's API policy forbids sharing keys or asking players to enter keys into a public mod.
 */
public final class ApiKey {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sbrat").resolve("hypixel-api-key.txt");
	private static final Pattern FORMAT = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

	private static String cached;

	private ApiKey() {}

	public static boolean looksValid(String key) {
		return key != null && FORMAT.matcher(key.trim()).matches();
	}

	public static String get() {
		if (cached == null) {
			try {
				cached = Files.isRegularFile(FILE) && Files.size(FILE) < 1024 ? Files.readString(FILE, StandardCharsets.UTF_8).trim() : "";
				if (!cached.isEmpty()) restrictToOwner(FILE);
			} catch (IOException e) {
				cached = "";
			}
		}
		return cached;
	}

	public static boolean isSet() {
		return !get().isEmpty();
	}

	public static void set(String key) {
		cached = key == null ? "" : key.trim();
		try {
			Files.createDirectories(FILE.getParent());
			if (cached.isEmpty()) Files.deleteIfExists(FILE);
			else {
				Files.writeString(FILE, cached, StandardCharsets.UTF_8);
				restrictToOwner(FILE);
			}
		} catch (IOException e) {
			SkyTools.LOGGER.error("Could not save the API key file: {}", e.toString());
		}
	}

	/** Makes the key file readable only by you, where the file system supports it (macOS, Linux). */
	private static void restrictToOwner(Path file) {
		try {
			Files.setPosixFilePermissions(file, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"));
		} catch (UnsupportedOperationException | IOException e) {
			// Windows: files in your user folder are already private to your account.
		}
	}

	/** "1a2b...9f0e", for showing without revealing the whole key. */
	public static String masked() {
		String k = get();
		return k.length() < 8 ? "(not set)" : k.substring(0, 4) + "…" + k.substring(k.length() - 4);
	}

	public static Path file() {
		return FILE;
	}
}
