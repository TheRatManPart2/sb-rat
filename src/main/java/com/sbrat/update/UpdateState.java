package com.sbrat.update;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/**
 * What the updater remembers between launches (config/sbrat/updater/state.properties): the last update it
 * installed, whether that version has started properly yet, and a version not to install again because it was
 * rolled back. Plain JDK only, so it can be read in preLaunch.
 */
public final class UpdateState {
	/** Version that was running before the last update, e.g. "0.23.0". */
	public String fromVersion = "";
	/** File name of that version's jar, as kept in the backup folder. */
	public String fromJar = "";
	/** Version the last update installed. */
	public String toVersion = "";
	/** Times {@link #toVersion} was launched without getting into the game. */
	public int launches;
	/** {@link #toVersion} started properly at least once. */
	public boolean confirmed;
	/** A version that was rolled back: don't install it automatically again. */
	public String skipVersion = "";
	/** Set when SB-Rat rolled itself back because the update kept crashing; shown once in chat. */
	public String rolledBackFrom = "";

	public static UpdateState load(Path file) {
		UpdateState s = new UpdateState();
		if (!Files.isRegularFile(file)) return s;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			p.load(r);
		} catch (IOException | IllegalArgumentException e) {
			return s;
		}
		s.fromVersion = p.getProperty("fromVersion", "");
		s.fromJar = p.getProperty("fromJar", "");
		s.toVersion = p.getProperty("toVersion", "");
		s.confirmed = Boolean.parseBoolean(p.getProperty("confirmed", "false"));
		s.skipVersion = p.getProperty("skipVersion", "");
		s.rolledBackFrom = p.getProperty("rolledBackFrom", "");
		try {
			s.launches = Math.max(0, Integer.parseInt(p.getProperty("launches", "0").trim()));
		} catch (NumberFormatException e) {
			s.launches = 0;
		}
		return s;
	}

	public void save(Path file) throws IOException {
		Properties p = new Properties();
		p.setProperty("fromVersion", fromVersion);
		p.setProperty("fromJar", fromJar);
		p.setProperty("toVersion", toVersion);
		p.setProperty("launches", Integer.toString(launches));
		p.setProperty("confirmed", Boolean.toString(confirmed));
		p.setProperty("skipVersion", skipVersion);
		p.setProperty("rolledBackFrom", rolledBackFrom);
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
			p.store(w, "SB-Rat updater state");
		}
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/**
	 * Called once each time {@code running} starts (before the game is set up). Returns true when it has now
	 * started {@code maxLaunches} times in a row after an update without ever getting into the game, i.e. it
	 * keeps crashing and should be rolled back.
	 */
	public boolean countLaunch(String running, int maxLaunches) {
		if (toVersion.isEmpty() || !toVersion.equals(running) || confirmed) return false;
		launches++;
		return launches >= maxLaunches;
	}
}
