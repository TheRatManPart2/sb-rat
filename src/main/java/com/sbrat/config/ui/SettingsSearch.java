package com.sbrat.config.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How well a setting matches what's typed in the settings search. Every word has to be found somewhere (the name,
 * the section, the page or the description), in any order; matches in the name count the most.
 */
public final class SettingsSearch {
	/** Words people type for things the settings call something else. */
	private static final Map<String, List<String>> ALSO = Map.ofEntries(
			Map.entry("colour", List.of("color")), Map.entry("colours", List.of("color")),
			Map.entry("customize", List.of("customise")), Map.entry("customization", List.of("customisation")),
			Map.entry("ah", List.of("auction")), Map.entry("bz", List.of("bazaar")),
			Map.entry("lbin", List.of("lowest bin")), Map.entry("gui", List.of("hud", "menu")),
			Map.entry("overlay", List.of("hud", "outline")), Map.entry("sidebar", List.of("scoreboard")),
			Map.entry("esp", List.of("outline", "glow")), Map.entry("glow", List.of("outline", "esp")),
			Map.entry("highlight", List.of("outline", "glow")), Map.entry("cd", List.of("cooldown")),
			Map.entry("keybind", List.of("hotkey")), Map.entry("keybinds", List.of("hotkey")),
			Map.entry("shortcut", List.of("hotkey")), Map.entry("wp", List.of("waypoint")),
			Map.entry("noise", List.of("sound")), Map.entry("notification", List.of("alert")),
			Map.entry("armor", List.of("wardrobe")), Map.entry("armour", List.of("armor", "wardrobe")));

	private SettingsSearch() {}

	/** The words of a search, lower case. */
	public static List<String> words(String query) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		return q.isEmpty() ? List.of() : List.of(q.split("\\s+"));
	}

	/**
	 * How well a setting fits (higher is better), or 0 if a word isn't in it at all. With {@code typos}, a word
	 * that's a letter or two off still counts, but only against names and titles.
	 */
	public static int score(List<String> words, boolean typos, String name, String description, String section, String category) {
		if (words.isEmpty()) return 0;
		String n = name.toLowerCase(Locale.ROOT), d = description.toLowerCase(Locale.ROOT);
		String s = section.toLowerCase(Locale.ROOT), c = category.toLowerCase(Locale.ROOT);
		int total = 0;
		for (String w : words) {
			int best = word(w, n, d, s, c);
			for (String other : ALSO.getOrDefault(w, List.of())) best = Math.max(best, word(other, n, d, s, c) * 4 / 5);
			if (best == 0 && typos && (nearlyIn(w, n) || nearlyIn(w, s) || nearlyIn(w, c))) best = 20;
			if (best == 0) return 0;
			total += best;
		}
		String phrase = String.join(" ", words);
		if (n.equals(phrase)) total += 200;
		else if (n.startsWith(phrase)) total += 60;
		return total;
	}

	private static int word(String w, String name, String desc, String section, String category) {
		return Math.max(Math.max(in(w, name, 100, 80, 50), in(w, section, 45, 40, 35)),
				Math.max(in(w, category, 30, 25, 20), in(w, desc, 15, 12, 8)));
	}

	/** Points for a word in a text: standing on its own, starting a word, or inside one (not for 1 or 2 letters). */
	private static int in(String w, String text, int whole, int start, int inside) {
		int best = 0;
		for (int i = text.indexOf(w); i >= 0; i = text.indexOf(w, i + 1)) {
			boolean starts = i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
			int end = i + w.length();
			boolean ends = end == text.length() || !Character.isLetterOrDigit(text.charAt(end));
			if (starts && ends) return whole;
			if (starts) best = Math.max(best, start);
			else if (w.length() > 2) best = Math.max(best, inside);
		}
		return best;
	}

	/** Whether a word (4+ letters) is one letter off (two from 8 letters) one of the text's words, or its beginning. */
	static boolean nearlyIn(String w, String text) {
		if (w.length() < 4) return false;
		int allowed = w.length() >= 8 ? 2 : 1;
		for (String t : text.split("[^\\p{L}\\p{N}]+")) {
			if (t.length() < 3) continue;
			if (distance(w, t) <= allowed) return true;
			if (t.length() > w.length() && distance(w, t.substring(0, w.length())) <= allowed) return true;
		}
		return false;
	}

	/** Letters to add, drop, change or swap with their neighbour to get from one word to the other. */
	static int distance(String a, String b) {
		int[][] d = new int[a.length() + 1][b.length() + 1];
		for (int i = 0; i <= a.length(); i++) d[i][0] = i;
		for (int j = 0; j <= b.length(); j++) d[0][j] = j;
		for (int i = 1; i <= a.length(); i++) {
			for (int j = 1; j <= b.length(); j++) {
				int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
				d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + cost);
				if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
					d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
				}
			}
		}
		return d[a.length()][b.length()];
	}

	/** A setting that matches, and where it is. */
	public record Hit(int category, int section, Setting setting, int score) {}

	/** The matching settings of one section, best first. */
	public record Group(int category, int section, List<Hit> hits) {}

	/** Everything that matches, the section with the best match first. Typos only count when nothing matches as typed. */
	static List<Group> find(List<Setting.Category> categories, String query) {
		List<String> words = words(query);
		List<Group> found = find(categories, words, false);
		return found.isEmpty() ? find(categories, words, true) : found;
	}

	private static List<Group> find(List<Setting.Category> categories, List<String> words, boolean typos) {
		List<Group> out = new ArrayList<>();
		for (int ci = 0; ci < categories.size(); ci++) {
			Setting.Category c = categories.get(ci);
			for (int si = 0; si < c.sections().size(); si++) {
				Setting.Section sec = c.sections().get(si);
				if (sec.title().equals(SettingsRegistry.QUICK_SWITCHES)) continue; // copies of rows on other pages
				List<Hit> hits = new ArrayList<>();
				for (Setting s : sec.settings()) {
					if (s instanceof Setting.Info) continue;
					int score = score(words, typos, s.name, s.description, sec.title(), c.name());
					if (score > 0) hits.add(new Hit(ci, si, s, score));
				}
				if (hits.isEmpty()) continue;
				hits.sort((a, b) -> b.score() - a.score()); // stable: equal ones stay in page order
				out.add(new Group(ci, si, hits));
			}
		}
		out.sort((a, b) -> b.hits().getFirst().score() - a.hits().getFirst().score());
		return out;
	}
}
