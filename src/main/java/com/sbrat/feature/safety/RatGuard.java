package com.sbrat.feature.safety;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import net.fabricmc.loader.api.metadata.ModOrigin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Rat protection. Before the game starts (Fabric's "preLaunch", ahead of other mods' normal start-up code),
 * every mod jar is checked with {@link RatScan}, using the signatures {@link RatSignatures} downloaded last time.
 * If one looks like a known kind of rat:
 * <ul>
 *   <li>with "Block rat mods" on (the default), SB-Rat stops Minecraft from starting and says which file to
 *       delete, so the rat's main code never gets to run;</li>
 *   <li>either way, it's remembered, and once you're in game SB-Rat tells you how to lock your account
 *       again, and keeps reminding you until you say you've done it, even after the jar is gone, because a rat
 *       that ran once may already have sent your login away.</li>
 * </ul>
 * Jars that were clean are remembered by size and date, so later starts only scan new or changed files. On the very
 * first start there are no signatures yet; they're downloaded in game and the mods are scanned then (warning only).
 * Nothing is deleted or moved: that's left to you.
 *
 * <p>This runs before Minecraft is set up, so it only uses Fabric Loader, Gson and the JDK.
 */
public final class RatGuard implements PreLaunchEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("SB-Rat");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** One rat that was found: the file, its hash, what it does and when it was first seen. */
	public static final class Alert {
		public String file = "";
		public String sha256 = "";
		public List<String> reasons = new ArrayList<>();
		public String firstSeen = "";
		/** You confirmed you've secured your account. */
		public boolean handled;
	}

	/** Rats found this start (still installed). */
	private static final List<Alert> current = new java.util.concurrent.CopyOnWriteArrayList<>();
	private static volatile boolean announced;

	@Override
	public void onPreLaunch() {
		try {
			run();
		} catch (RatFound e) {
			throw e;
		} catch (RuntimeException | Error e) {
			// The scanner must never be what stops a normal game from starting.
			LOGGER.warn("Rat scan failed: {}", e.toString());
		}
	}

	private static void run() {
		RatScan.Signatures signatures = RatSignatures.readCached(configDir());
		if (signatures == null) {
			LOGGER.info("SB-Rat rat scan skipped: signatures not downloaded yet (they're fetched once you're in game, then mods are scanned)");
			return;
		}
		scanMods(signatures);
		if (!current.isEmpty() && blockingOn()) {
			StringBuilder msg = new StringBuilder("SB-Rat stopped Minecraft from starting because a mod looks like a rat "
					+ "(a mod that steals your account):\n");
			for (Alert a : current) msg.append("\n  ").append(a.file).append(": ").append(String.join("; ", a.reasons));
			msg.append("\n\nDelete that file from your mods folder, then change your Microsoft password and use "
					+ "\"Sign out everywhere\" at account.microsoft.com/security. If you're sure it's safe, turn off "
					+ "\"Block rat mods\" in SB-Rat's settings (config/sbrat.json, misc.blockRatMods).");
			showAndExit(msg.toString());
			throw new RatFound(msg.toString());
		}
	}

	/** Scans every mod jar not already known to be clean, adding what looks like a rat to {@link #current}. */
	private static synchronized void scanMods(RatScan.Signatures signatures) {
		Path dir = configDir();
		Map<String, String> clean = readClean(dir.resolve("rat-scan-cache.json"));
		Map<String, String> nextClean = new LinkedHashMap<>();
		List<Alert> alerts = readAlerts(dir.resolve("rat-alerts.json"));
		Path own = ownJar();
		long started = System.currentTimeMillis();
		int before = current.size();

		for (Path jar : jarsToScan()) {
			if (jar.equals(own)) continue;
			String stamp;
			try {
				stamp = signatures.version() + ":" + Files.size(jar) + ":" + Files.getLastModifiedTime(jar).toMillis();
			} catch (IOException e) {
				continue;
			}
			String key = jar.toString();
			if (stamp.equals(clean.get(key))) {
				nextClean.put(key, stamp);
				continue;
			}
			RatScan.Result r;
			try (InputStream in = Files.newInputStream(jar)) {
				r = RatScan.scan(in, signatures);
			} catch (IOException e) {
				continue;
			}
			if (!r.suspicious()) {
				nextClean.put(key, stamp);
				continue;
			}
			Alert a = record(alerts, jar, r.reasons());
			if (current.stream().noneMatch(c -> c.sha256.equals(a.sha256))) current.add(a);
			LOGGER.error("SB-Rat: {} looks like a rat mod: {}", jar, String.join("; ", r.reasons()));
		}
		LOGGER.info("SB-Rat rat scan took {} ms", System.currentTimeMillis() - started);
		write(dir.resolve("rat-scan-cache.json"), GSON.toJson(nextClean));
		if (current.size() > before) write(dir.resolve("rat-alerts.json"), GSON.toJson(alerts));
	}

	/**
	 * Scans once the game is already running, for the start where no signatures had been downloaded yet. It can
	 * only warn (the game is already up), so anything found is announced in chat like a normal alert.
	 */
	static void scanInGame(RatScan.Signatures signatures) {
		int before = current.size();
		scanMods(signatures);
		if (current.size() > before) announced = false;
	}

	/**
	 * Shows Fabric Loader's own error window (a separate small window, safe this early) and exits once it's
	 * closed. Fabric doesn't promise this method stays, so if it's missing the caller throws instead, which
	 * still stops the game with the message in the crash log.
	 */
	private static void showAndExit(String message) {
		try {
			Class.forName("net.fabricmc.loader.impl.gui.FabricGuiEntry")
					.getMethod("displayError", String.class, Throwable.class, boolean.class)
					.invoke(null, message, new RatFound(message), true);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			LOGGER.warn("Could not show the rat warning window: {}", e.toString());
		}
	}

	/** Thrown to stop the game; its message is what the player sees in the crash screen and log. */
	public static final class RatFound extends RuntimeException {
		RatFound(String message) {
			super(message);
		}
	}

	/** Every mod jar: the mods folder's top-level jars (including ones that failed to load) and every loaded mod's jar. */
	static List<Path> jarsToScan() {
		Set<Path> out = new LinkedHashSet<>();
		Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
		if (Files.isDirectory(mods)) {
			try (DirectoryStream<Path> ds = Files.newDirectoryStream(mods, "*.jar")) {
				for (Path p : ds) if (Files.isRegularFile(p)) out.add(p.toAbsolutePath().normalize());
			} catch (IOException ignored) {
				// unreadable folder: fall back to the loaded mods
			}
		}
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			// Minecraft, Java and Fabric Loader themselves are "builtin": not mods anyone dropped in.
			if (m.getOrigin().getKind() != ModOrigin.Kind.PATH || "builtin".equals(m.getMetadata().getType())) continue;
			for (Path p : m.getOrigin().getPaths()) {
				Path abs = p.toAbsolutePath().normalize();
				if (Files.isRegularFile(abs) && abs.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) out.add(abs);
			}
		}
		return new ArrayList<>(out);
	}

	private static Path ownJar() {
		return FabricLoader.getInstance().getModContainer("sbrat")
				.filter(m -> m.getOrigin().getKind() == ModOrigin.Kind.PATH && m.getOrigin().getPaths().size() == 1)
				.map(m -> m.getOrigin().getPaths().get(0).toAbsolutePath().normalize())
				.orElse(null);
	}

	private static Alert record(List<Alert> alerts, Path jar, List<String> reasons) {
		String hash = sha256(jar);
		for (Alert a : alerts) {
			if (!hash.isEmpty() && hash.equals(a.sha256)) {
				a.handled = false; // it's back (or still here): remind again
				return a;
			}
		}
		Alert a = new Alert();
		a.file = jar.getFileName().toString();
		a.sha256 = hash;
		a.reasons = new ArrayList<>(reasons);
		a.firstSeen = LocalDate.now().toString();
		alerts.add(a);
		return a;
	}

	/** "Block rat mods" from sbrat.json, read directly (the normal config needs Minecraft, which isn't ready yet). */
	private static boolean blockingOn() {
		try {
			Path file = FabricLoader.getInstance().getConfigDir().resolve("sbrat.json");
			if (!Files.isRegularFile(file)) return true;
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonElement misc = root.get("misc");
			if (misc == null || !misc.isJsonObject()) return true;
			JsonElement v = misc.getAsJsonObject().get("blockRatMods");
			return v == null || !v.isJsonPrimitive() || v.getAsBoolean();
		} catch (IOException | RuntimeException e) {
			return true;
		}
	}

	// ---- in game ----

	/** Rats that are installed now, or ran before and you haven't confirmed securing your account since. */
	public static List<Alert> unhandled() {
		List<Alert> out = new ArrayList<>(current);
		for (Alert a : readAlerts(configDir().resolve("rat-alerts.json"))) {
			if (a.handled) continue;
			boolean dup = false;
			for (Alert c : current) dup |= c.sha256.equals(a.sha256);
			if (!dup) out.add(a);
		}
		return out;
	}

	public static boolean ratInstalled() {
		return !current.isEmpty();
	}

	/** You've changed your password and signed out everywhere: stop reminding about rats that are gone. */
	public static void markHandled() {
		Path file = configDir().resolve("rat-alerts.json");
		List<Alert> alerts = readAlerts(file);
		for (Alert a : alerts) {
			boolean stillInstalled = false;
			for (Alert c : current) stillInstalled |= c.sha256.equals(a.sha256);
			if (!stillInstalled) a.handled = true;
		}
		write(file, GSON.toJson(alerts));
	}

	/** True the first time it's asked each session (the in-game warning is shown once per start). */
	public static boolean takeAnnouncement() {
		if (announced) return false;
		announced = true;
		return true;
	}

	// ---- files ----

	static Path configDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("sbrat");
	}

	private static Map<String, String> readClean(Path file) {
		try {
			if (!Files.isRegularFile(file) || Files.size(file) > 4 * 1024 * 1024) return new LinkedHashMap<>();
			Map<String, String> m = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8),
					new TypeToken<LinkedHashMap<String, String>>() {}.getType());
			return m == null ? new LinkedHashMap<>() : m;
		} catch (IOException | RuntimeException e) {
			return new LinkedHashMap<>();
		}
	}

	private static List<Alert> readAlerts(Path file) {
		try {
			if (!Files.isRegularFile(file) || Files.size(file) > 1024 * 1024) return new ArrayList<>();
			List<Alert> l = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), new TypeToken<ArrayList<Alert>>() {}.getType());
			if (l == null) return new ArrayList<>();
			l.removeIf(a -> a == null || a.sha256 == null || a.file == null || a.reasons == null);
			return l;
		} catch (IOException | RuntimeException e) {
			return new ArrayList<>();
		}
	}

	private static void write(Path file, String text) {
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, text, StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.warn("Could not save {}: {}", file, e.toString());
		}
	}

	private static String sha256(Path file) {
		try (InputStream in = Files.newInputStream(file)) {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			byte[] buf = new byte[65536];
			int n;
			while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
			return HexFormat.of().formatHex(md.digest());
		} catch (Exception e) {
			return "";
		}
	}
}
