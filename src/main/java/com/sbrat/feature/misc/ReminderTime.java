package com.sbrat.feature.misc;

import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads what you type after /sbr remind: "10m Check the minions", "1h30m", "every 20m Drink a God Potion",
 * "at 18:30 Dark Auction", "6:30pm". No Minecraft classes, so it's unit tested.
 */
public final class ReminderTime {
	public static final long MAX_MS = 30L * 24 * 3600_000L;
	public static final long MIN_REPEAT_MS = 60_000L;
	public static final int MAX_TEXT = 100;
	public static final String DEFAULT_TEXT = "Time's up!";

	/** When it goes off (epoch ms), how often it repeats (0 = once) and what it says. */
	public record Parsed(long atMs, long repeatMs, String text) {}

	/** A message for the player about why the input didn't work. */
	public static final class Bad extends Exception {
		public Bad(String message) {
			super(message);
		}
	}

	private static final Pattern DURATION = Pattern.compile(
			"(?:(\\d+)d)?(?:(\\d+)h)?(?:(\\d+)m(?:ins?)?)?(?:(\\d+)s(?:ecs?)?)?");
	private static final Pattern CLOCK = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?(am|pm)?");

	private ReminderTime() {}

	public static Parsed parse(String input, ZonedDateTime now) throws Bad {
		String[] words = input == null ? new String[0] : input.trim().split("\\s+");
		int i = 0;
		String mode = "";
		if (i < words.length && words[i].matches("(?i)every|in|at")) mode = words[i++].toLowerCase(Locale.ROOT);
		if (i >= words.length || words[i].isEmpty()) throw new Bad(usage());
		String when = words[i++].toLowerCase(Locale.ROOT);
		// "6:30 pm" with a space
		if (i < words.length && words[i].matches("(?i)am|pm") && when.matches("\\d{1,2}(:\\d{2})?")) when += words[i++].toLowerCase(Locale.ROOT);

		long nowMs = now.toInstant().toEpochMilli();
		long at;
		long repeat = 0;
		boolean clock = mode.equals("at") || when.contains(":") || when.endsWith("am") || when.endsWith("pm");
		if (clock && !mode.equals("every")) {
			at = clock(when, now);
			if (at < 0) throw new Bad("\"" + when + "\" isn't a time of day. Try 18:30 or 6:30pm.");
		} else {
			long d = duration(when);
			if (d < 0) throw new Bad("\"" + when + "\" isn't a time. " + usage());
			if (d < 1000) throw new Bad("That's too soon. Give it at least a second.");
			if (d > MAX_MS) throw new Bad("Reminders can be up to 30 days away.");
			if (mode.equals("every")) {
				if (d < MIN_REPEAT_MS) throw new Bad("Repeating reminders need at least a minute between them.");
				repeat = d;
			}
			at = nowMs + d;
		}

		StringBuilder text = new StringBuilder();
		for (; i < words.length; i++) {
			if (text.length() > 0) text.append(' ');
			text.append(words[i]);
		}
		String t = text.toString().replaceAll("[\\p{Cntrl}§]", "").trim();
		if (t.isEmpty()) t = DEFAULT_TEXT;
		if (t.length() > MAX_TEXT) t = t.substring(0, MAX_TEXT);
		return new Parsed(at, repeat, t);
	}

	public static String usage() {
		return "Start with a time like 10m, 1h30m, 18:30 or 6pm (or \"every 20m\" to repeat).";
	}

	/** "10m", "1h30m", "2d", "45s", "90" (minutes) → milliseconds, or -1. */
	public static long duration(String s) {
		if (s == null) return -1;
		s = s.toLowerCase(Locale.ROOT);
		try {
			if (s.matches("\\d{1,6}")) return Long.parseLong(s) * 60_000L;
			Matcher m = DURATION.matcher(s);
			if (s.isEmpty() || !m.matches()) return -1;
			long total = 0;
			long[] unit = {86_400_000L, 3_600_000L, 60_000L, 1_000L};
			for (int g = 1; g <= 4; g++) {
				String v = m.group(g);
				if (v == null) continue;
				if (v.length() > 6) return -1;
				total += Long.parseLong(v) * unit[g - 1];
			}
			return total;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** "18:30", "6:30pm", "6pm" → the next time the clock shows it (today or tomorrow), or -1. */
	public static long clock(String s, ZonedDateTime now) {
		Matcher m = CLOCK.matcher(s.toLowerCase(Locale.ROOT));
		if (!m.matches()) return -1;
		int h = Integer.parseInt(m.group(1));
		int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
		String ampm = m.group(3);
		if (ampm == null && m.group(2) == null) return -1; // a bare number is minutes, not a clock time
		if (min > 59) return -1;
		if (ampm != null) {
			if (h < 1 || h > 12) return -1;
			h = h % 12 + (ampm.equals("pm") ? 12 : 0);
		} else if (h > 23) {
			return -1;
		}
		ZonedDateTime at = now.with(LocalTime.of(h, min));
		if (!at.isAfter(now)) at = at.plusDays(1);
		return at.toInstant().toEpochMilli();
	}

	/** Time left, short: "45s", "12m 5s", "1h 30m", "2d 3h". */
	public static String left(long ms) {
		long s = Math.max(0, (ms + 999) / 1000);
		long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, sec = s % 60;
		if (d > 0) return d + "d " + h + "h";
		if (h > 0) return h + "h " + m + "m";
		if (m > 0) return m + "m " + sec + "s";
		return sec + "s";
	}

	/** How often a repeating reminder goes off: "20m", "1h 30m", "2d". */
	public static String every(long ms) {
		long s = ms / 1000;
		long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, sec = s % 60;
		StringBuilder sb = new StringBuilder();
		if (d > 0) sb.append(d).append("d ");
		if (h > 0) sb.append(h).append("h ");
		if (m > 0) sb.append(m).append("m ");
		if (sec > 0) sb.append(sec).append("s");
		return sb.toString().trim();
	}

	/** The next time a repeating reminder is due after {@code now} (skips the ones missed while the game was closed). */
	public static long nextRepeat(long at, long repeatMs, long now) {
		if (repeatMs <= 0) return at;
		if (at > now) return at;
		long missed = (now - at) / repeatMs + 1;
		return at + missed * repeatMs;
	}
}
