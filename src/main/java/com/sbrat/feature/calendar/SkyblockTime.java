package com.sbrat.feature.calendar;

import java.util.Locale;

/**
 * The Hypixel SkyBlock calendar, computed from real time.
 *
 * Constants (Hypixel SkyBlock Wiki): Year 1 began at epoch 1,560,275,700,000 ms; one SkyBlock day is
 * 20 real minutes, a month is 31 days, and a year is 12 months (124 real hours). The whole thing is
 * deterministic, so the current date and any future event time can be computed exactly.
 */
public final class SkyblockTime {
	public static final long EPOCH_MS = 1_560_275_700_000L;
	public static final long YEAR_MS = 446_400_000L;   // 124 real hours
	public static final long MONTH_MS = 37_200_000L;   // YEAR_MS / 12  (10h 20m)
	public static final long DAY_MS = 1_200_000L;      // 20 real minutes
	public static final long HOUR_MS = 50_000L;        // DAY_MS / 24  (50 real seconds)

	/** Month display names, index 0-11 (Hypixel shows the middle month of a season without a prefix). */
	public static final String[] MONTHS = {
			"Early Spring", "Spring", "Late Spring",
			"Early Summer", "Summer", "Late Summer",
			"Early Autumn", "Autumn", "Late Autumn",
			"Early Winter", "Winter", "Late Winter"};

	public record Date(int year, int month, int day, int hour, int minute) {
		public String monthName() {
			return MONTHS[Math.floorMod(month, 12)];
		}

		/** e.g. "Early Spring 1st, Year 1". */
		public String dateString() {
			return monthName() + " " + ordinal(day) + ", Year " + year;
		}

		/** e.g. "3:40am". */
		public String timeString() {
			int h12 = hour % 12;
			if (h12 == 0) h12 = 12;
			return String.format(Locale.ROOT, "%d:%02d%s", h12, minute - minute % 10, hour < 12 ? "am" : "pm");
		}
	}

	private SkyblockTime() {}

	public static Date now() {
		return at(System.currentTimeMillis());
	}

	public static Date at(long realMillis) {
		long e = Math.max(0, realMillis - EPOCH_MS);
		int year = (int) (e / YEAR_MS) + 1;
		long intoYear = e % YEAR_MS;
		int month = (int) (intoYear / MONTH_MS);
		long intoMonth = intoYear % MONTH_MS;
		int day = (int) (intoMonth / DAY_MS) + 1;
		long intoDay = intoMonth % DAY_MS;
		int hour = (int) (intoDay / HOUR_MS);
		int minute = (int) ((intoDay % HOUR_MS) * 60 / HOUR_MS);
		return new Date(year, month, day, hour, minute);
	}

	/** Real epoch-millis of the start of (year, month 0-11, day 1-31). */
	public static long realMillisOf(int year, int month, int day) {
		return EPOCH_MS + (long) (year - 1) * YEAR_MS + (long) month * MONTH_MS + (long) (day - 1) * DAY_MS;
	}

	/** Real millis until the next time the calendar reaches (month, day), from now. Always {@code > 0}. */
	public static long realMillisUntilNext(int month, int day) {
		long now = System.currentTimeMillis();
		int year = now().year();
		long t = realMillisOf(year, month, day);
		if (t <= now) t = realMillisOf(year + 1, month, day);
		return t - now;
	}

	public static String ordinal(int n) {
		int mod100 = n % 100;
		String suffix;
		if (mod100 >= 11 && mod100 <= 13) suffix = "th";
		else suffix = switch (n % 10) {
			case 1 -> "st";
			case 2 -> "nd";
			case 3 -> "rd";
			default -> "th";
		};
		return n + suffix;
	}

	/** "2d 3h 40m" style, from milliseconds. */
	public static String durationShort(long millis) {
		long s = Math.max(0, millis / 1000);
		long d = s / 86400;
		long h = (s % 86400) / 3600;
		long m = (s % 3600) / 60;
		StringBuilder sb = new StringBuilder();
		if (d > 0) sb.append(d).append("d ");
		if (d > 0 || h > 0) sb.append(h).append("h ");
		sb.append(m).append("m");
		return sb.toString().trim();
	}
}
