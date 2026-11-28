package com.sbrat.util;

import java.util.Locale;
import java.util.Map;

public final class Numbers {
	private static final Map<Character, Integer> ROMAN = Map.of(
			'I', 1, 'V', 5, 'X', 10, 'L', 50, 'C', 100, 'D', 500, 'M', 1000);

	private Numbers() {}

	private static final String[] UNITS = {"", "K", "M", "B", "T"};

	/**
	 * Compact coins: 950 -> "950", 12_345 -> "12.3K", 1_234_567 -> "1.23M", then B and T.
	 * Rounding never shows "1000K" — 999_999 becomes "1M".
	 */
	public static String coins(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) return "?";
		double abs = Math.abs(value);
		String sign = value < 0 ? "-" : "";
		int unit = 0;
		double v = abs;
		while (v >= 1000 && unit < UNITS.length - 1) {
			v /= 1000;
			unit++;
		}
		String s = trim(v, unit <= 1 ? 1 : 2);
		if (Double.parseDouble(s) >= 1000 && unit < UNITS.length - 1) {
			unit++;
			s = trim(v / 1000, unit <= 1 ? 1 : 2);
		}
		return sign + s + UNITS[unit];
	}

	/** 1234567 -> "1,234,567". */
	public static String full(double value) {
		return String.format(Locale.ROOT, "%,.0f", value);
	}

	private static String trim(double v, int decimals) {
		String s = String.format(Locale.ROOT, "%." + decimals + "f", v);
		if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		return s;
	}

	/** Parses "1,234.5", "1.2k", "3m", "4B". Returns NaN if it can't. */
	public static double parse(String text) {
		if (text == null) return Double.NaN;
		String t = text.trim().replace(",", "").toLowerCase(Locale.ROOT);
		if (t.isEmpty()) return Double.NaN;
		double mult = 1;
		char last = t.charAt(t.length() - 1);
		switch (last) {
			case 'k' -> mult = 1e3;
			case 'm' -> mult = 1e6;
			case 'b' -> mult = 1e9;
			case 't' -> mult = 1e12;
			default -> { }
		}
		if (mult != 1) t = t.substring(0, t.length() - 1);
		try {
			return Double.parseDouble(t) * mult;
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	/** "XIV" -> 14. Returns -1 if the text isn't a roman numeral. */
	public static int roman(String text) {
		if (text == null || text.isEmpty()) return -1;
		int total = 0;
		int prev = 0;
		for (int i = text.length() - 1; i >= 0; i--) {
			Integer v = ROMAN.get(text.charAt(i));
			if (v == null) return -1;
			if (v < prev) total -= v;
			else {
				total += v;
				prev = v;
			}
		}
		return total;
	}

	/** Parses either a roman numeral or a plain integer. */
	public static int level(String text) {
		if (text == null) return -1;
		if (text.chars().allMatch(Character::isDigit) && !text.isEmpty()) {
			try {
				return Integer.parseInt(text);
			} catch (NumberFormatException e) {
				return -1;
			}
		}
		return roman(text);
	}

	public static String duration(long millis) {
		long s = Math.max(0, millis / 1000);
		if (s >= 3600) return String.format(Locale.ROOT, "%dh %02dm", s / 3600, (s % 3600) / 60);
		if (s >= 60) return String.format(Locale.ROOT, "%dm %02ds", s / 60, s % 60);
		return s + "s";
	}
}
