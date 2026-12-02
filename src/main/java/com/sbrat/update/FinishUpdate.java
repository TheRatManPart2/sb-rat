package com.sbrat.update;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Finishes an SB-Rat update after Minecraft has closed: deletes the old jar and renames the downloaded,
 * already-verified jar ("sbrat-X.jar.sbrat-update") to "sbrat-X.jar".
 *
 * Windows keeps a running mod's jar locked, so this runs as its own tiny Java process that waits for the
 * game to exit first. It only uses the standard library (it runs outside Minecraft), and it only ever
 * touches the three files it's given, which must all sit in the same mods folder with the expected names.
 */
public final class FinishUpdate {
	public static final String PENDING_SUFFIX = ".sbrat-update";

	private FinishUpdate() {}

	/** Args: game pid, old jar, pending jar, final jar. */
	public static void main(String[] args) {
		if (args.length != 4) {
			System.out.println("usage: FinishUpdate <pid> <old.jar> <new.jar" + PENDING_SUFFIX + "> <new.jar>");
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
		boolean ok = apply(Path.of(args[1]), Path.of(args[2]), Path.of(args[3]), 30);
		System.out.println(ok ? "SB-Rat update installed: " + args[3] : "SB-Rat update could not be installed");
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
	 * Deletes the old jar, then renames the pending jar into place, retrying once a second while files are
	 * locked. If the old jar can't be removed, nothing changes (never two SB-Rat jars at once).
	 */
	public static boolean apply(Path oldJar, Path pending, Path finalJar, int tries) {
		if (!safe(oldJar, pending, finalJar) || !Files.isRegularFile(pending)) {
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
