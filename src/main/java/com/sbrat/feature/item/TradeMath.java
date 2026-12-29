package com.sbrat.feature.item;

import com.sbrat.util.Numbers;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The pure parts of the trade value box: reading the menu and its coins, and saying how even a trade is. Unit-tested. */
public final class TradeMath {
	/** The trade window is titled "You", a gap, then the other player's name. */
	private static final Pattern TITLE = Pattern.compile("^You {2,}(\\S.*)$");
	private static final Pattern COINS = Pattern.compile("^([\\d,]+(?:\\.\\d+)?)([kKmMbB]?) coins?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern NUMBER = Pattern.compile("(?<![\\d.,])\\d[\\d,]*(?:\\.\\d+)?(?![\\d.,]*[\\dkKmMbB])");
	/** Within this share of the bigger side, a trade counts as even: prices are never more exact than that. */
	public static final double EVEN = 0.05;

	public enum Side { YOURS, THEIRS, NONE }

	private TradeMath() {}

	/** The other player's name from the menu's title, or "" if it isn't a trade with a player. */
	public static String partner(String title) {
		Matcher m = TITLE.matcher(title.stripTrailing());
		return m.matches() ? m.group(1) : "";
	}

	/** Whose offer a menu slot is in: the left 4 columns are yours, the right 4 theirs; the last row has the buttons. */
	public static Side side(int slot, int menuSlots) {
		if (slot < 0 || slot >= menuSlots - 9) return Side.NONE;
		int col = slot % 9;
		return col < 4 ? Side.YOURS : col > 4 ? Side.THEIRS : Side.NONE;
	}

	/**
	 * How many coins an offered "1.2M coins" is, or NaN if it isn't coins. The name is rounded, so an exact number in
	 * the lore is used when it rounds to that name (and not when it's something else, like the total of several offers).
	 */
	public static double coins(String name, List<String> lore) {
		Matcher m = COINS.matcher(name.trim());
		if (!m.matches()) return Double.NaN;
		String digits = m.group(1), unit = m.group(2);
		double rounded = Numbers.parse(digits + unit);
		if (Double.isNaN(rounded) || unit.isEmpty()) return rounded;
		int dot = digits.indexOf('.');
		double step = Numbers.parse("1" + unit) / Math.pow(10, dot < 0 ? 0 : digits.length() - dot - 1);
		for (String line : lore) {
			Matcher n = NUMBER.matcher(line);
			while (n.find()) {
				double exact = Numbers.parse(n.group());
				if (Math.abs(exact - rounded) < step) return exact;
			}
		}
		return rounded;
	}

	/** "§aYou're up 2.7M (22%)", "§eAbout even"... {@code unknown}: something in the trade has no price. */
	public static String verdict(double give, double get, boolean unknown) {
		String maybe = unknown ? " §8(not counting ?)" : "";
		double diff = get - give, bigger = Math.max(give, get);
		if (bigger <= 0) return "§7No prices known";
		if (Math.abs(diff) <= bigger * EVEN) return "§eAbout even" + (Math.abs(diff) >= 1 ? " §7(" + (diff > 0 ? "+" : "") + Numbers.coins(diff) + ")" : "") + maybe;
		String share = give <= 0 || get <= 0 ? "" : String.format(Locale.ROOT, " (%.0f%%)", Math.abs(diff) / give * 100);
		return (diff > 0 ? "§aYou're up " : "§cYou're down ") + Numbers.coins(Math.abs(diff)) + share + maybe;
	}
}
