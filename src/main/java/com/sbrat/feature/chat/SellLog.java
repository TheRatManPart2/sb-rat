package com.sbrat.feature.chat;

import com.sbrat.util.Numbers;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads "You sold..." chat lines and adds up what you earned, per item. The hover is in {@link SellTooltips}. No game
 * code, so it's unit tested.
 */
public final class SellLog {
	/** One line's sale. Buying something back is a sale with a negative amount and coins. */
	public record Sale(String item, long amount, double coins) {}

	/** What an item earned so far. */
	public record Entry(String item, long amount, double coins) {}

	private static final String COINS = "(?<coins>\\d[\\d,]*(?:\\.\\d+)?) [Cc]oins?";
	private static final List<Pattern> SOLD = List.of(
			// "You sold your [Lvl 1] Ghoul to George for 25,000 Coins!", "You sold Enchanted Coal x5 for 1,000 Coins!"
			Pattern.compile("^You sold (?:your |an? )?(?<item>.+?)(?: [x×](?<after>[\\d,]+))?(?: to .+)? for " + COINS + "[!.]?$"),
			// "[Bazaar] Sold 64x Enchanted Coal for 5,678.9 coins!"
			Pattern.compile("^\\[Bazaar] Sold (?<before>[\\d,]+)[x×] (?<item>.+) for " + COINS + "[!.]?$"),
			// "[Bazaar] Claimed 1,000 coins from selling 5x Enchanted Coal at 200 each!"
			Pattern.compile("^\\[Bazaar] Claimed " + COINS + " from selling (?<before>[\\d,]+)[x×] (?<item>.+) at .+$"),
			// "You collected 5,000 coins from selling Aspect of the End to [VIP] Alice_8 in an auction!"
			Pattern.compile("^You collected " + COINS + " from selling (?<item>.+?)(?: [x×](?<after>[\\d,]+))? to .+ in an auction[!.]?$"));
	private static final Pattern BOUGHT_BACK = Pattern.compile(
			"^You bought back (?:your |an? )?(?<item>.+?)(?: [x×](?<after>[\\d,]+))? for " + COINS + "[!.]?$");
	private static final Pattern LEVEL = Pattern.compile("^\\[Lvl \\d+] ");

	private final Map<String, Entry> entries = new HashMap<>();

	/** The sale in a chat line (no color codes), or null if it isn't one. */
	public static Sale parse(String plain) {
		String s = plain.strip();
		for (Pattern p : SOLD) {
			Matcher m = p.matcher(s);
			if (m.matches()) return sale(m, 1);
		}
		return null;
	}

	/** Adds what a chat line says you sold, or takes off what it says you bought back. */
	public void read(String plain) {
		Sale sale = parse(plain);
		if (sale == null) {
			Matcher m = BOUGHT_BACK.matcher(plain.strip());
			if (m.matches()) sale = sale(m, -1);
		}
		if (sale == null) return;
		// Pets of every level count as one item.
		String item = LEVEL.matcher(sale.item()).replaceFirst("");
		Entry old = entries.getOrDefault(item, new Entry(item, 0, 0));
		Entry now = new Entry(item, old.amount() + sale.amount(), old.coins() + sale.coins());
		// Nothing left: all bought back, or it was sold before this session.
		if (now.amount() <= 0) entries.remove(item);
		else entries.put(item, now);
	}

	/** Everything sold, the most coins first. */
	public List<Entry> entries() {
		return entries.values().stream()
				.sorted(Comparator.comparingDouble(Entry::coins).reversed().thenComparing(Entry::item)).toList();
	}

	public double total() {
		return entries.values().stream().mapToDouble(Entry::coins).sum();
	}

	private static Sale sale(Matcher m, int sign) {
		String count = null;
		for (String group : List.of("before", "after")) {
			if (m.namedGroups().containsKey(group)) count = m.group(group);
		}
		double amount = count == null ? 1 : Numbers.parse(count);
		double coins = Numbers.parse(m.group("coins"));
		if (Double.isNaN(amount) || Double.isNaN(coins)) return null;
		return new Sale(m.group("item"), sign * (long) amount, sign * coins);
	}
}
