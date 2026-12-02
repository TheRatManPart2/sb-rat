package com.sbrat.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Finishes an update after Minecraft has closed: deletes the old jar and renames the downloaded,
 * already-verified jar ("X.jar.sbrat-update") to "X.jar". Used for SB-Rat itself and for the libraries it
 * keeps up to date (Fabric API, Fabric Language Kotlin, Catharsis).
 *
 * Windows keeps a running mod's jar locked, so this runs as its own tiny Java process that waits for the
 * game to exit first. It only uses the standard library (it runs outside Minecraft), and it only ever
 * touches the files it's given: sets of three that must each sit in one mods folder with the expected names.
 */
public final class FinishUpdate {
	public static final String PENDING_SUFFIX = ".sbrat-update";

	private FinishUpdate() {}

	/** Args: game pid, then one or more sets of: old jar, pending jar, final jar. */
	public static void main(String[] args) {
		if (args.length < 4 || (args.length - 1) % 3 != 0) {
			System.out.println("usage: FinishUpdate <pid> (<old.jar> <new.jar" + PENDING_SUFFIX + "> <new.jar>)...");
			return;
		}
		long pid = Long.parseLong(args[0]);
		ProcessHandle.of(pid).ifPresent(p -> {
			try {
				p.onExit().get(3, TimeUnit.MINUTES);
			} catch (Exception ignored) {
				// carry on; apply() retries if the jar is still locked
			}
		});
		for (int i = 1; i + 2 < args.length; i += 3) {
			boolean ok = apply(Path.of(args[i]), Path.of(args[i + 1]), Path.of(args[i + 2]), 30);
			System.out.println(ok ? "Update installed: " + args[i + 2] : "Update could not be installed: " + args[i + 2]);
		}
	}

	/** Checks the three paths are what an SB-Rat update looks like. */
	public static boolean safe(Path oldJar, Path pending, Path finalJar) {
		Path dir = oldJar.toAbsolutePath().getParent();
		if (dir == null) return false;
		String o = oldJar.getFileName().toString();
		String p = pending.getFileName().toString();
		String f = finalJar.getFileName().toString();
		return dir.equals(pending.toAbsolutePath().getParent()) && dir.equals(finalJar.toAbsolutePath().getParent())
				&& o.endsWith(".jar") && f.matches("sbrat-\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}(-mc\\d{1,3}(\\.\\d{1,3}){1,2})?\\.jar") && p.equals(f + PENDING_SUFFIX)
				&& !o.equals(f);
	}

	/**
	 * Checks the three paths are what a library update looks like: same folder, a plain jar file name, the
	 * pending file named after it, and not an SB-Rat jar (those go through {@link #safe}).
	 */
	public static boolean safeLibrary(Path oldJar, Path pending, Path finalJar) {
		Path dir = oldJar.toAbsolutePath().getParent();
		if (dir == null) return false;
		String o = oldJar.getFileName().toString();
		String p = pending.getFileName().toString();
		String f = finalJar.getFileName().toString();
		return dir.equals(pending.toAbsolutePath().getParent()) && dir.equals(finalJar.toAbsolutePath().getParent())
				&& o.endsWith(".jar") && f.matches("[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\\.jar") && !f.startsWith("sbrat-")
				&& !o.startsWith("sbrat-") && p.equals(f + PENDING_SUFFIX) && !o.equals(f);
	}

	/**
	 * Deletes the old jar, then renames the pending jar into place, retrying once a second while files are
	 * locked. If the old jar can't be removed, nothing changes (never two copies of a mod at once).
	 */
	public static boolean apply(Path oldJar, Path pending, Path finalJar, int tries) {
		if (!(safe(oldJar, pending, finalJar) || safeLibrary(oldJar, pending, finalJar)) || !Files.isRegularFile(pending)) {
			System.out.println("Refusing: unexpected files " + oldJar + ", " + pending + ", " + finalJar);
			return false;
		}
		for (int i = 0; i < Math.max(1, tries); i++) {
			try {
				Files.deleteIfExists(oldJar);
				try {
					Files.move(pending, finalJar, StandardCopyOption.ATOMIC_MOVE);
				} catch (IOException e) {
					Files.move(pending, finalJar, StandardCopyOption.REPLACE_EXISTING);
				}
				return true;
			} catch (IOException e) {
				System.out.println("Attempt " + (i + 1) + ": " + e);
				try {
					Thread.sleep(1000);
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
		}
		return false;
	}
}
