package com.sbrat.update;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The jar swaps waiting for the game to close (SB-Rat updates, library updates and roll-backs), and the files
 * the updater keeps. Only uses Fabric Loader and the JDK, so it also works before Minecraft is set up (the
 * roll-back check runs in preLaunch).
 */
public final class UpdateSwaps {
	private static final Logger LOGGER = LoggerFactory.getLogger("SB-Rat");

	/** One swap: {@code pending} replaces {@code oldJar} as {@code finalJar}; {@code backupDir} keeps the old jar, or null. */
	private record Swap(Path oldJar, Path pending, Path finalJar, Path backupDir) {}

	private static final List<Swap> swaps = new CopyOnWriteArrayList<>();
	/** Mod jars to rename to ".disabled" once the game closes (Tools › Addons; Windows locks loaded jars). */
	private static final List<Path> disables = new CopyOnWriteArrayList<>();
	private static Path helperDir;
	private static boolean hooked;

	private UpdateSwaps() {}

	/** config/sbrat/updater: the helper, its log, the update state and the previous version's jar. */
	public static Path updaterDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("sbrat").resolve("updater");
	}

	/** Where the previous SB-Rat jar is kept after an update (Fabric doesn't load mods from here). */
	public static Path backupDir() {
		return updaterDir().resolve(FinishUpdate.BACKUP_DIR_NAME);
	}

	/** The jar SB-Rat is running from, if it runs from a jar in a mods folder (not in a dev environment). */
	public static Optional<Path> ownJar() {
		Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer("sbrat");
		if (mod.isEmpty() || mod.get().getOrigin().getKind() != ModOrigin.Kind.PATH) return Optional.empty();
		List<Path> paths = mod.get().getOrigin().getPaths();
		if (paths.size() != 1) return Optional.empty();
		Path p = paths.get(0).toAbsolutePath();
		return Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")
				? Optional.of(p) : Optional.empty();
	}

	/** True if this pending file is already queued to be swapped in this session (so it mustn't be cleaned up). */
	public static boolean isQueued(Path pending) {
		for (Swap s : swaps) if (s.pending().equals(pending)) return true;
		return false;
	}

	/** True if anything is waiting to be swapped in when the game closes. */
	public static boolean anyQueued() {
		return !swaps.isEmpty() || !disables.isEmpty();
	}

	/** Turns a loaded mod's jar off when the game closes (it can't be renamed while Windows has it open). */
	public static synchronized void queueDisable(Path jar) throws IOException {
		if (helperDir == null) helperDir = extractHelper();
		Path abs = jar.toAbsolutePath().normalize();
		if (!disables.contains(abs)) disables.add(abs);
		hook();
	}

	/** Cancels {@link #queueDisable}: the mod stays on. */
	public static synchronized void unqueueDisable(Path jar) {
		disables.remove(jar.toAbsolutePath().normalize());
	}

	public static boolean isDisableQueued(Path jar) {
		return disables.contains(jar.toAbsolutePath().normalize());
	}

	private static void hook() {
		if (hooked) return;
		hooked = true;
		Runtime.getRuntime().addShutdownHook(new Thread(UpdateSwaps::finishOnExit, "SB-Rat updater"));
	}

	/** Forgets queued swaps whose final jar is an SB-Rat jar (used before queueing a roll-back instead). */
	public static synchronized void dropSbratSwaps() {
		swaps.removeIf(s -> FinishUpdate.isSbratJarName(s.finalJar().getFileName().toString()));
	}

	/** Copies FinishUpdate.class out of our jar so it can run on its own after the game exits. */
	public static Path extractHelper() throws IOException {
		Path dir = updaterDir();
		Path cls = dir.resolve("com").resolve("sbrat").resolve("update").resolve("FinishUpdate.class");
		Files.createDirectories(cls.getParent());
		try (InputStream in = FinishUpdate.class.getResourceAsStream("FinishUpdate.class")) {
			if (in == null) throw new IOException("updater helper missing");
			Files.copy(in, cls, StandardCopyOption.REPLACE_EXISTING);
		}
		return dir;
	}

	/**
	 * Arranges for {@code pending} to replace {@code oldJar} as {@code finalJar} once the game closes. The
	 * pending file must already be saved and verified. With a {@code backupDir}, the old jar is kept there.
	 */
	public static synchronized void queue(Path oldJar, Path pending, Path finalJar, Path backupDir) throws IOException {
		if (helperDir == null) helperDir = extractHelper();
		swaps.removeIf(s -> s.finalJar().equals(finalJar) || s.pending().equals(pending));
		swaps.add(new Swap(oldJar, pending, finalJar, backupDir));
		hook();
	}

	/**
	 * Runs as Minecraft closes. On Windows a running jar can't be replaced, so this starts one small helper: the
	 * same Java runtime Minecraft is using, running SB-Rat's own {@link FinishUpdate} class (copied out of this jar
	 * by {@link #extractHelper()}). It waits for Minecraft to exit, swaps the verified jar into place and exits.
	 * It never runs anything downloaded, and nothing other than Java. On other systems the swap happens right here.
	 */
	private static void finishOnExit() {
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		List<String> args = new ArrayList<>();
		for (Swap s : swaps) {
			// other systems don't lock open jars, so they can swap right away
			if (!windows && FinishUpdate.apply(s.oldJar(), s.pending(), s.finalJar(), 3, s.backupDir())) continue;
			if (s.backupDir() != null) args.add(FinishUpdate.BACKUP_FLAG + s.backupDir());
			args.add(s.oldJar().toString());
			args.add(s.pending().toString());
			args.add(s.finalJar().toString());
		}
		for (Path jar : disables) {
			if (!windows && FinishUpdate.disable(jar, 3)) continue;
			args.add(FinishUpdate.DISABLE_FLAG + jar);
		}
		if (args.isEmpty()) return;
		try {
			// The Java runtime this game is running on (javaw on Windows has no console window).
			String java = ProcessHandle.current().info().command()
					.orElse(Path.of(System.getProperty("java.home"), "bin", windows ? "javaw" : "java").toString());
			List<String> cmd = new ArrayList<>(List.of(java, "-cp", helperDir.toString(), FinishUpdate.class.getName(),
					Long.toString(ProcessHandle.current().pid())));
			cmd.addAll(args);
			new ProcessBuilder(cmd)
					.redirectErrorStream(true)
					.redirectOutput(helperDir.resolve("last-update.log").toFile())
					.start();
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not start the update helper: {}", e.toString());
			// The pending file stays; next launch cleans it up and tries again.
		}
	}
}
