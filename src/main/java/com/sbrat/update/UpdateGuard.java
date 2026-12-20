package com.sbrat.update;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Undoes a bad update. After an auto-update the previous SB-Rat jar is kept in config/sbrat/updater/previous.
 * <ul>
 *   <li>Every launch (in Fabric's preLaunch, before other mods and Minecraft start), the new version counts
 *       how often it has started without ever running properly. On the {@link #MAX_FAILED_LAUNCHES}th try it
 *       arranges to put the previous version back when this launch ends (normally a crash), and remembers not
 *       to auto-install the bad version again.</li>
 *   <li>Once the game has run for a bit ({@link #confirmStarted()}), the update counts as good.</li>
 *   <li>The player can also go back by hand from Tools ({@link #rollBack}).</li>
 * </ul>
 * Only uses Fabric Loader and the JDK, because it runs before Minecraft is set up.
 */
public final class UpdateGuard implements PreLaunchEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("SB-Rat");
	/** Launches in a row without getting going before an update is rolled back by itself. */
	public static final int MAX_FAILED_LAUNCHES = 3;

	private static volatile boolean confirmed;

	@Override
	public void onPreLaunch() {
		try {
			UpdateState s = UpdateState.load(stateFile());
			String running = runningVersion();
			if (s.countLaunch(running, MAX_FAILED_LAUNCHES)) {
				String problem = rollBack(s, running);
				if (problem == null) {
					s.rolledBackFrom = running;
					LOGGER.warn("SB-Rat {} failed to start {} times in a row; going back to {} when this launch ends",
							running, s.launches, s.fromVersion);
				} else {
					LOGGER.warn("SB-Rat {} keeps failing to start but can't go back: {}", running, problem);
				}
			}
			if (!s.toVersion.isEmpty() && s.toVersion.equals(running) && !s.confirmed) s.save(stateFile());
		} catch (Throwable t) {
			// Never stop the game from starting because of this.
			LOGGER.warn("Update check at start-up failed: {}", t.toString());
		}
	}

	public static Path stateFile() {
		return UpdateSwaps.updaterDir().resolve("state.properties");
	}

	public static String runningVersion() {
		return FabricLoader.getInstance().getModContainer("sbrat")
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0.0.0");
	}

	/** Called once the game has been running fine for a while: the update that installed this version was good. */
	public static void confirmStarted() {
		if (confirmed) return;
		confirmed = true;
		try {
			UpdateState s = UpdateState.load(stateFile());
			if (s.toVersion.equals(runningVersion()) && !s.confirmed) {
				s.confirmed = true;
				s.launches = 0;
				s.save(stateFile());
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("Could not save update state: {}", e.toString());
		}
	}

	/** The previous version's jar in the backup folder, if this version was installed by an update that kept one. */
	public static Optional<Path> previousJar(UpdateState s) {
		if (s.fromJar.isEmpty() || s.fromVersion.isEmpty() || s.fromJar.contains("/") || s.fromJar.contains("\\")) return Optional.empty();
		Path p = UpdateSwaps.backupDir().resolve(s.fromJar);
		return Files.isRegularFile(p) ? Optional.of(p) : Optional.empty();
	}

	/**
	 * Arranges for the previous version to replace {@code running} when the game closes, and remembers not to
	 * auto-install {@code running} again. Returns null if that's set up, else why it can't be done.
	 */
	public static synchronized String rollBack(UpdateState s, String running) {
		if (!s.toVersion.equals(running)) return "this version wasn't installed by the auto-updater";
		Optional<Path> own = UpdateSwaps.ownJar();
		if (own.isEmpty()) return "SB-Rat isn't running from a jar in your mods folder";
		Optional<Path> previous = previousJar(s);
		if (previous.isEmpty()) return "the previous version wasn't kept";
		if (!s.fromVersion.matches("\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}")) return "unexpected previous version";
		Path oldJar = own.get();
		Path dir = oldJar.getParent();
		String mc = mcSuffix(oldJar.getFileName().toString());
		Path finalJar = dir.resolve("sbrat-" + s.fromVersion + mc + ".jar");
		Path pending = dir.resolve(finalJar.getFileName() + FinishUpdate.PENDING_SUFFIX);
		if (finalJar.equals(oldJar) || Files.exists(finalJar) || !FinishUpdate.safe(oldJar, pending, finalJar)) {
			return "unexpected files in your mods folder";
		}
		try {
			Files.copy(previous.get(), pending, StandardCopyOption.REPLACE_EXISTING);
			UpdateSwaps.dropSbratSwaps(); // an update that was about to install would undo this
			UpdateSwaps.queue(oldJar, pending, finalJar, null);
			s.skipVersion = running;
			s.save(stateFile());
		} catch (IOException e) {
			return "couldn't copy the previous version (" + e.getMessage() + ")";
		}
		return null;
	}

	/** AutoUpdater.targetMinecraft()'s choice of jar: the longest supported version that {@code running} is (26.3.1 -> 26.3). */
	public static String pickMinecraft(String supported, String running) {
		if (supported == null) return null;
		String best = null, first = null;
		for (String v : supported.split(",")) {
			v = v.trim();
			if (!v.matches("\\d{1,3}(\\.\\d{1,3}){1,2}")) continue;
			if (first == null) first = v;
			if ((running.equals(v) || running.startsWith(v + ".") || running.startsWith(v + "-"))
					&& (best == null || v.length() > best.length())) best = v;
		}
		return best != null ? best : first;
	}

	/** "-mc26.2" from "sbrat-0.24.0-mc26.2.jar", or "" for a jar without one. */
	static String mcSuffix(String jarName) {
		var m = java.util.regex.Pattern.compile("^sbrat-\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}(-mc\\d{1,3}(?:\\.\\d{1,3}){1,2})\\.jar$").matcher(jarName);
		return m.matches() ? m.group(1) : "";
	}
}
