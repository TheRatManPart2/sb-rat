package com.sbrat.feature.chat;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the item a Hypixel chat line says you (or a party member) got. Hypixel words these in many ways, so this reads
 * the shape of a line instead of listing every wording:
 * <ul>
 * <li>a banner and the item: "RARE DROP! Scythe Blade (+302% ✯ Magic Find)", "PRISTINE! You found Flawed Ruby Gemstone x4!"
 * <li>a sentence: "Bob found a Wither Catalyst in their Obsidian Chest!", "You received 7x Enchanted Potato for killing a Locust!"
 * <li>an indented row of a reward list: "    Fine Jade Gemstone x2"
 * </ul>
 * It only offers names. {@link DropTooltips} checks them against real items, except after a DROP! banner, where whatever
 * follows is an item. No game code, so it's unit tested.
 */
public final class LootLine {
	/**
	 * What a line may name, most likely first.
	 *
	 * @param sure the line surely names an item, even one SB-Rat has never heard of
	 * @param pet  the item is a pet
	 */
	public record Found(List<String> names, boolean sure, boolean pet) {}

	/** "RARE DROP!", "⛃ GOOD CATCH!", "LOOT SHARE", "Wow!" and the rest of the line. */
	private static final Pattern BANNER = Pattern.compile("^(?:[^\\w\\s\\[(+] ?)?([A-Za-z][A-Za-z' ]{1,30}!|LOOT SHARE) *(.+)$");
	private static final Pattern DROP = Pattern.compile("(?:[A-Z]+ )*(?:DROP|CROP)!");
	/** "(+302% ✯ Magic Find)", "(+1,344☘)" */
	private static final Pattern BONUS = Pattern.compile("(?: +\\(\\+[^()]*\\))+[.!]?$");
	private static final Pattern SENTENCE = Pattern.compile("^(?:\\[[^]]{1,12}] )?(?:You|\\w{1,16})(?: have| has)?(?: just)? "
			+ "(?:found|dug out|dug up|caught|received|obtained|unlocked|got|won|gained|claimed|collected|looted|earned|excavated|uncovered|discovered|charmed) (.+)$");
	/** Where the item's name ends in a sentence. */
	private static final Pattern TAIL = Pattern.compile(" (?:in (?:their|your|the|an?)|with (?:your|the|an?)|gift with|from|for|while|by|as|on the) .*$");
	private static final Pattern GAINED = Pattern.compile(" and gained (.+)$");
	private static final Pattern COUNT = Pattern.compile("^(?:\\+?[\\d,]+ ?[x×]? ?|[x×][\\d,]+ |an? |the )(?=\\D)");
	private static final Pattern COUNT_AFTER = Pattern.compile(" (?:[x×][\\d,]+|\\([x×]?[\\d,]+\\))$");
	private static final Pattern SYMBOL = Pattern.compile("^[^\\w\\s\\[(◆] ?");
	private static final Pattern ROW = Pattern.compile("^(?: {2,}|\\t).*");
	private static final Pattern CHARACTER = Pattern.compile("^\\[(?:NPC|BOSS|STATUE|CROWD|SECRETS)]");

	private LootLine() {}

	/** The item this one line (no newlines) names, or null. */
	public static Found find(String line) {
		String s = line.strip();
		if (s.isEmpty() || s.length() > 160 || CHARACTER.matcher(s).find() || ChatNames.speaker(s) != null) return null;
		boolean row = ROW.matcher(line).matches(), sure = false, pet = false, banner = false;
		Matcher b = BANNER.matcher(s);
		if (b.matches()) {
			if (b.group(1).endsWith("CATCH!") || b.group(1).endsWith("FISH!")) return null; // CatchTooltips does these
			banner = true;
			sure = DROP.matcher(b.group(1)).matches();
			pet = b.group(1).equals("PET DROP!");
			s = b.group(2).strip();
		}
		s = BONUS.matcher(s).replaceFirst("").strip();
		Matcher m = SENTENCE.matcher(s);
		Set<String> names = new LinkedHashSet<>();
		if (m.matches()) {
			String rest = m.group(1);
			Matcher gained = GAINED.matcher(rest);
			if (gained.find()) add(names, gained.group(1));
			add(names, TAIL.matcher(rest).replaceFirst(""));
			add(names, rest);
			if (sure && !s.startsWith("You ")) sure = false; // "Bob found ..." may go on in ways we don't know
		} else if (banner) {
			if (!sure) add(names, TAIL.matcher(s).replaceFirst(""));
			add(names, s);
		} else if (row) {
			add(names, s);
		}
		return names.isEmpty() ? null : new Found(List.copyOf(names), sure, pet);
	}

	/** Adds the bare item name: no "7x", "a", "x4", brackets or "!" around it; and also without a symbol in front or a plural "Shards". */
	private static void add(Set<String> names, String text) {
		String s = text.strip().replaceFirst("[.!]+$", "").strip();
		for (int i = 0; i < 4; i++) {
			String before = s;
			if (s.startsWith("(") && s.endsWith(")")) s = s.substring(1, s.length() - 1).strip();
			s = COUNT.matcher(s).replaceFirst("");
			s = COUNT_AFTER.matcher(s).replaceFirst("").strip();
			if (s.equals(before)) break;
		}
		if (s.isEmpty() || s.length() > 60) return;
		names.add(s);
		String bare = COUNT.matcher(SYMBOL.matcher(s).replaceFirst("")).replaceFirst("").strip();
		if (!bare.isEmpty()) names.add(bare);
		if (bare.endsWith(" Shards")) names.add(bare.substring(0, bare.length() - 1));
	}
}
