package com.sbrat.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds coordinates in what someone typed, and what they're for. Reads "x: 1, y: 2, z: 3" in any punctuation,
 * the teleport command F3+C copies, and plain numbers ("-123 70 45") when they look like a place and not a price,
 * a date or counting. No game code, so it's unit tested.
 */
public final class ChatCoords {
	/** One spot. The note is the text that goes with it ("Inquisitor"), "" if there's none. */
	public record Found(int x, int y, int z, String note) {}

	private record Span(int start, int end, int x, int y, int z) {}

	/** Most spots taken from one message. */
	public static final int MAX = 5;
	private static final int NOTE_LENGTH = 28;

	private static final String GAP = "[\\s,;|/]{0,4}";
	private static final Pattern LABELLED = Pattern.compile(
			"(?<![a-z0-9])" + axis("x", 7) + GAP + axis("y", 4) + GAP + axis("z", 7) + "(?!\\d)", Pattern.CASE_INSENSITIVE);
	private static final Pattern TELEPORT = Pattern.compile(
			"/?(?:execute in \\S{1,60} run )?tp @s " + number(7) + " " + number(4) + " " + number(7) + "(?: -?[\\d.]{1,12}){0,2}");
	private static final String BETWEEN = "(?:\\s{0,2}[,;|/]\\s{0,2}|\\s{1,2})";
	/** Exactly three numbers: not part of a longer row, a word, a percentage or a price like 5k. */
	private static final Pattern PLAIN = Pattern.compile(
			"(?<![\\w.,:$#+-])(?<!\\d[\\s,;|/]{1,3})" + number(4) + BETWEEN + number(3) + BETWEEN + number(4)
					+ "(?![\\w%]|[.,:]\\d|[\\s,;|/]{1,3}-?\\d)");
	private static final Pattern THOUSANDS = Pattern.compile("\\d{1,3}(?:,\\d{3}){2}");

	/** Words that say the numbers after them are a place. */
	private static final Pattern PLACE_CUE = Pattern.compile("(?:\\b(?:at|coords?|coordinates|cords?|loc|location|waypoint|wp|near)|@)[\\s:=(\\[]*$",
			Pattern.CASE_INSENSITIVE);
	/** Words that say the numbers are money or amounts. */
	private static final Pattern TRADE = Pattern.compile(
			"\\b(?:buy|buying|sell|selling|wts|wtb|price|prices|coins?|lowball\\w*|lbin|bin|each|ea|lvl|level|levels|stacks?|cata)\\b",
			Pattern.CASE_INSENSITIVE);

	/** Words around coordinates that don't say what's there. */
	private static final Set<String> FILLER = Set.of("at", "here", "come", "coming", "coords", "coord", "coordinates", "cords", "loc",
			"location", "waypoint", "wp", "is", "are", "its", "it's", "im", "i'm", "i", "am", "my", "me", "to", "go", "the", "near", "around",
			"pls", "plz", "please", "quick", "quickly", "fast", "hurry", "now", "asap", "guys", "everyone", "for", "@");
	private static final Pattern ENDING = Pattern.compile(
			"(?:^|\\s+)(?:at|@|here|coords?|coordinates|cords?|loc|location|waypoint|wp|is|are|its|it's|im|i'm|near|around)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern SPAWNED = Pattern.compile("\\s+(?:(?:has|have|just)\\s+){0,2}spawned\\b.*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern ARTICLE = Pattern.compile("^(?:found |there's )?(?:a|an|the) (?=\\S)", Pattern.CASE_INSENSITIVE);

	private ChatCoords() {}

	private static String number(int digits) {
		return "(-?\\d{1," + digits + "})(?:\\.\\d{1,20})?";
	}

	private static String axis(String letter, int digits) {
		return letter + "\\s{0,2}[:=]?\\s{0,2}" + number(digits);
	}

	/** Every spot in a message, in order. {@code plainNumbers}: also accept three numbers without x, y and z. */
	public static List<Found> find(String text, boolean plainNumbers) {
		if (text == null || text.isEmpty() || text.length() > 1000) return List.of();
		List<Span> spans = spans(LABELLED.matcher(text));
		if (spans.isEmpty()) spans = spans(TELEPORT.matcher(text));
		if (spans.isEmpty() && plainNumbers) spans = plain(text);
		if (spans.isEmpty()) return List.of();

		// "temple 1 2 3, divan 4 5 6" names each spot before it, "1 2 3 temple, 4 5 6 divan" after it.
		boolean several = spans.size() > 1;
		boolean namedBefore = several && !before(text.substring(0, spans.get(0).start)).isEmpty();
		List<Found> out = new ArrayList<>(spans.size());
		for (int i = 0; i < spans.size(); i++) {
			Span s = spans.get(i);
			String b = text.substring(i == 0 ? 0 : spans.get(i - 1).end, s.start);
			String a = text.substring(s.end, i + 1 < spans.size() ? spans.get(i + 1).start : text.length());
			String note = several ? namedBefore ? before(b) : after(a) : after(a);
			if (!several && note.isEmpty()) note = before(b);
			out.add(new Found(s.x, s.y, s.z, shorten(note)));
		}
		return out;
	}

	private static List<Span> spans(Matcher m) {
		List<Span> out = new ArrayList<>();
		while (out.size() < MAX && m.find()) out.add(span(m));
		return out;
	}

	private static Span span(Matcher m) {
		return new Span(m.start(), m.end(), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
	}

	private static List<Span> plain(String text) {
		List<Span> out = new ArrayList<>();
		boolean trade = TRADE.matcher(text).find();
		Matcher m = PLAIN.matcher(text);
		while (out.size() < MAX && m.find()) {
			Span s = span(m);
			boolean cue = PLACE_CUE.matcher(text.substring(0, s.start)).find();
			if (looksLikeAPlace(s, m.group(), cue, trade)) out.add(s);
		}
		return out;
	}

	private static boolean looksLikeAPlace(Span s, String written, boolean cue, boolean trade) {
		if (s.y < -64 || s.y > 320) return false;
		int ax = Math.abs(s.x), az = Math.abs(s.z);
		if (Math.max(ax, az) < 10) return false; // "3 2 1"
		if (cue) return true;
		if (trade || THOUSANDS.matcher(written).matches()) return false; // "1,250,000"
		return s.x < 0 || s.z < 0 || ax >= 100 && az >= 100;
	}

	private static String after(String s) {
		return meaningful(tidy(s).replaceAll("^!+\\s*", ""));
	}

	private static String before(String s) {
		String n = SPAWNED.matcher(tidy(s)).replaceFirst("");
		for (int i = 0; i < 4; i++) {
			String next = tidy(ENDING.matcher(n).replaceFirst(""));
			if (next.equals(n)) break;
			n = next;
		}
		return meaningful(ARTICLE.matcher(n).replaceFirst(""));
	}

	/** "" when every word is filler like "come here pls". */
	private static String meaningful(String s) {
		for (String w : s.split("\\s+")) {
			String word = w.toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}@]+|[^\\p{L}\\p{N}@]+$", "");
			if (!word.isEmpty() && !FILLER.contains(word)) return s;
		}
		return "";
	}

	/** Without the separators and brackets left over around coordinates; "(Lapis Corpse)" loses its brackets. */
	private static String tidy(String s) {
		String t = s.replaceAll("^[\\s|,.:;=\\-–—>)\\]}]+", "").replaceAll("[\\s|,:;=\\-–—<(\\[{]+$", "");
		if (t.length() > 2 && (t.startsWith("(") && t.endsWith(")") || t.startsWith("[") && t.endsWith("]"))) {
			t = t.substring(1, t.length() - 1).trim();
		}
		return t;
	}

	private static String shorten(String n) {
		return n.length() > NOTE_LENGTH ? n.substring(0, NOTE_LENGTH - 1).trim() + "…" : n;
	}
}
