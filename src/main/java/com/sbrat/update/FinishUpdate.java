package com.sbrat.update;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

/**
 * Finishes an update after Minecraft has closed: moves the old jar out of the way and renames the downloaded,
 * already-verified jar ("X.jar.sbrat-update") to "X.jar". Used for SB-Rat itself and for the libraries it
 * keeps up to date (Fabric API, Fabric Language Kotlin, Catharsis).
 *
 * For SB-Rat itself the old jar is kept in a backup folder ("config/sbrat/updater/previous", which Fabric
 * doesn't load mods from) instead of being deleted, so a bad update can be undone. If the new jar can't be put
 * in place, the old one is put back, so you're never left without SB-Rat.
 *
 * Windows keeps a running mod's jar locked, so this runs as its own tiny Java process that waits for the
 * game to exit first. It only uses the standard library (it runs outside Minecraft; only this one class file is
 * copied out, so it must not have inner classes), and it only ever touches the files it's given: sets of three
 * that must each sit in one mods folder with the expected names.
 */
public final class FinishUpdate {
	public static final String PENDING_SUFFIX = ".sbrat-update";
	/** Put before a set of three to keep that set's old jar in this folder: {@code --backup=<dir>}. */
	public static final String BACKUP_FLAG = "--backup=";
	/** The backup folder's name; any other folder is refused. */
	public static final String BACKUP_DIR_NAME = "previous";
	/** {@code --disable=<jar>}: rename a mod jar to "<jar>.disabled" (Tools › Addons), so Fabric skips it. */
	public static final String DISABLE_FLAG = "--disable=";
	/** What Fabric ignores and Tools › Addons adds to turn a mod off. */
	public static final String DISABLED_SUFFIX = ".disabled";

	private FinishUpdate() {}

	/** Args: game pid, then one or more sets of: [--backup=dir] old jar, pending jar, final jar, or --disable=jar. */
	public static void main(String[] args) {
		if (args.length < 2) {
			System.out.println("usage: FinishUpdate <pid> ([" + BACKUP_FLAG + "<dir>] <old.jar> <new.jar" + PENDING_SUFFIX + "> <new.jar>)...");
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
		Path backup = null;
		int i = 1;
		while (i < args.length) {
			if (args[i].startsWith(BACKUP_FLAG)) {
				backup = Path.of(args[i].substring(BACKUP_FLAG.length()));
				i++;
				continue;
			}
			if (args[i].startsWith(DISABLE_FLAG)) {
				String jar = args[i].substring(DISABLE_FLAG.length());
				System.out.println(disable(Path.of(jar), 30) ? "Mod turned off: " + jar : "Mod could not be turned off: " + jar);
				i++;
				continue;
			}
			if (i + 2 >= args.length) {
				System.out.println("Ignoring incomplete arguments at " + args[i]);
				break;
			}
			boolean ok = apply(Path.of(args[i]), Path.of(args[i + 1]), Path.of(args[i + 2]), 30, backup);
			System.out.println(ok ? "Update installed: " + args[i + 2] : "Update could not be installed: " + args[i + 2]);
			backup = null;
			i += 3;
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
				&& o.endsWith(".jar") && isSbratJarName(f) && p.equals(f + PENDING_SUFFIX)
				&& !o.equals(f);
	}

	/** "sbrat-1.2.3.jar" or "sbrat-1.2.3-mc26.2.jar". */
	public static boolean isSbratJarName(String name) {
		return name.matches("sbrat-\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}(-mc\\d{1,3}(\\.\\d{1,3}){1,2})?\\.jar");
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

	/** {@link #apply(Path, Path, Path, int, Path)} without keeping a backup: the old jar is deleted. */
	public static boolean apply(Path oldJar, Path pending, Path finalJar, int tries) {
		return apply(oldJar, pending, finalJar, tries, null);
	}

	/**
	 * Moves the old jar out of the way (into {@code backupDir} for an SB-Rat update, else deletes it), then
	 * renames the pending jar into place, retrying once a second while files are locked. If the old jar can't be
	 * moved, nothing changes (never two copies of a mod at once); if the new jar can't be put in place after the
	 * old one was moved, the old one is put back.
	 */
	public static boolean apply(Path oldJar, Path pending, Path finalJar, int tries, Path backupDir) {
		boolean sbrat = safe(oldJar, pending, finalJar);
		if (!(sbrat || safeLibrary(oldJar, pending, finalJar)) || !Files.isRegularFile(pending)) {
			System.out.println("Refusing: unexpected files " + oldJar + ", " + pending + ", " + finalJar);
			return false;
		}
		Path keep = null;
		if (backupDir != null && sbrat && Files.isRegularFile(oldJar)) {
			if (!BACKUP_DIR_NAME.equals(String.valueOf(backupDir.getFileName()))) {
				System.out.println("Refusing backup folder " + backupDir + "; deleting the old jar instead");
			} else {
				keep = backupDir.resolve(oldJar.getFileName().toString());
			}
		}
		for (int i = 0; i < Math.max(1, tries); i++) {
			boolean oldMoved = false;
			try {
				if (keep != null) backUp(oldJar, keep);
				else Files.deleteIfExists(oldJar);
				oldMoved = true;
				try {
					Files.move(pending, finalJar, StandardCopyOption.ATOMIC_MOVE);
				} catch (IOException e) {
					Files.move(pending, finalJar, StandardCopyOption.REPLACE_EXISTING);
				}
				return true;
			} catch (IOException e) {
				System.out.println("Attempt " + (i + 1) + ": " + e);
				if (oldMoved && keep != null && Files.isRegularFile(keep) && !Files.exists(oldJar)) {
					// The new jar didn't go in: put the old one back so SB-Rat is still installed.
					try {
						Files.move(keep, oldJar);
					} catch (IOException restore) {
						System.out.println("Could not put the old jar back: " + restore);
					}
				}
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

	/** A jar Tools › Addons may rename: a plain mod jar that isn't SB-Rat, and nothing already in its place. */
	public static boolean safeDisable(Path jar) {
		String n = String.valueOf(jar.getFileName());
		return n.endsWith(".jar") && !n.startsWith("sbrat-") && !isSbratJarName(n)
				&& Files.isRegularFile(jar) && !Files.exists(jar.resolveSibling(n + DISABLED_SUFFIX));
	}

	/** Renames {@code jar} to "jar.disabled", retrying once a second while it's locked. */
	public static boolean disable(Path jar, int tries) {
		if (!safeDisable(jar)) {
			System.out.println("Refusing to turn off " + jar);
			return false;
		}
		Path off = jar.resolveSibling(jar.getFileName() + DISABLED_SUFFIX);
		for (int i = 0; i < Math.max(1, tries); i++) {
			try {
				Files.move(jar, off);
				return true;
			} catch (IOException e) {
				System.out.println("Attempt " + (i + 1) + ": " + e);
				if (i + 1 >= tries) break;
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

	/**
	 * Moves the old jar into the backup folder. If an earlier try already did and couldn't put it back, the
	 * backup is the only copy left, so it stays as it is and the update can go on.
	 */
	static void backUp(Path oldJar, Path keep) throws IOException {
		if (!Files.exists(oldJar) && Files.isRegularFile(keep)) return;
		Files.createDirectories(keep.getParent());
		clearBackups(keep.getParent());
		Files.move(oldJar, keep, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Only one previous version is kept: removes older SB-Rat jars from the backup folder. */
	private static void clearBackups(Path dir) throws IOException {
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "sbrat-*.jar")) {
			for (Path p : ds) {
				if (isSbratJarName(p.getFileName().toString())) Files.deleteIfExists(p);
			}
		}
	}
}
