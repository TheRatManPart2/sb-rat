package com.sbrat.feature.dungeon;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads how a dungeon run ended from Hypixel's lines at the end of it: the team's score and rank, and the time. Knows
 * nothing about the screen; every line of the run is handed to it.
 */
public final class RunRecap {
	private static final Pattern SCORE = Pattern.compile("^Team Score: (\\d+) \\((S\\+|[SABCD])\\)");
	private static final Pattern DEFEATED = Pattern.compile("^☠ Defeated .+ in (?:(\\d+)h ?)?(?:(\\d+)m ?)?(\\d+)s\\b.*");

	private int score = -1;
	private String rank = "";
	private long time = -1;
	private boolean over;

	/** True when this line ended the run. */
	public boolean onLine(String line) {
		line = line.trim();
		Matcher m;
		if ((m = SCORE.matcher(line)).find()) {
			score = Integer.parseInt(m.group(1));
			rank = m.group(2);
		} else if ((m = DEFEATED.matcher(line)).matches()) {
			time = ((num(m.group(1)) * 60 + num(m.group(2))) * 60 + num(m.group(3))) * 1000;
		} else if (!line.equals("> EXTRA STATS <")) {
			return false;
		}
		if (over) return false;
		over = true;
		return true;
	}

	private static long num(String s) {
		return s == null ? 0 : Long.parseLong(s);
	}

	public void reset() {
		score = -1;
		rank = "";
		time = -1;
		over = false;
	}

	public boolean over() { return over; }
	/** The boss was beaten. */
	public boolean won() { return time >= 0; }
	/** Hypixel's score, or -1 if it didn't say. */
	public int score() { return score; }
	public String rank() { return rank; }
	/** Hypixel's time for the run in milliseconds, or -1. */
	public long time() { return time; }
}
