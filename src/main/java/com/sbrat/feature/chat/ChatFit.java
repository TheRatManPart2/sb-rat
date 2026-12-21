package com.sbrat.feature.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Fit chat lines to the chat box. Hypixel draws its messages for the default chat width: separator lines of dashes
 * and lines centered (or spread out) with spaces. In a narrower chat, or with a bigger font or GUI scale, those lines
 * are a few pixels too wide and Minecraft wraps them, so a separator becomes two lines and "Neutral ... Friendly"
 * ends up on two lines.
 * <p>
 * Before a message is wrapped, each of its lines that is too wide gets fixed here: a separator is cut to the chat
 * width, and any other line loses spaces from its longest run of spaces (centering, gaps) until it fits. A line that
 * still doesn't fit with single spaces is left for Minecraft to wrap as usual. The game side is in
 * {@link com.sbrat.mixin.ChatHistoryMixin}; this class doesn't need a running game.
 */
public final class ChatFit {
	/** Characters a separator line is made of. */
	private static final String SEPARATOR_CHARS = "-=_▬━─▔▁▃⎯";
	/** A separator has at least this many of them (so "- - -" or "-->" in normal chat doesn't count). */
	private static final int MIN_SEPARATOR = 8;

	private ChatFit() {}

	/** A piece of a line: its text (may hold legacy § codes) and its style. */
	public record Seg<S>(String text, S style) {}

	/**
	 * Fit one line (no newlines in it) to {@code maxWidth}.
	 *
	 * @param width  how wide a line is drawn, in pixels
	 * @param struck whether a style is strikethrough (separators made of struck-through spaces)
	 * @return the same list when nothing changed, else the fitted line
	 */
	public static <S> List<Seg<S>> fitLine(List<Seg<S>> line, int maxWidth, ToIntFunction<List<Seg<S>>> width, Predicate<S> struck) {
		if (maxWidth <= 0 || line.isEmpty() || width.applyAsInt(line) <= maxWidth) return line;
		List<StringBuilder> texts = new ArrayList<>();
		for (Seg<S> s : line) texts.add(new StringBuilder(s.text()));
		boolean separator = isSeparator(line, struck);
		// Safety cap: every round removes one character, so this can't loop more than the line is long.
		int rounds = 0;
		for (Seg<S> s : line) rounds += s.text().length();
		boolean changed = false;
		while (rounds-- > 0) {
			int[] pos = separator ? lastVisible(texts) : spaceToRemove(texts);
			if (pos == null) break;
			texts.get(pos[0]).deleteCharAt(pos[1]);
			changed = true;
			if (width.applyAsInt(build(line, texts)) <= maxWidth) break;
		}
		return changed ? build(line, texts) : line;
	}

	/** A line of separator characters (at least {@link #MIN_SEPARATOR}), or of struck-through spaces. */
	static <S> boolean isSeparator(List<Seg<S>> line, Predicate<S> struck) {
		int dashes = 0, struckSpaces = 0;
		boolean legacyStrike = false;
		for (Seg<S> s : line) {
			String t = s.text();
			boolean strike = struck.test(s.style());
			for (int i = 0; i < t.length(); i++) {
				char c = t.charAt(i);
				if (c == '§' && i + 1 < t.length()) {
					char code = Character.toLowerCase(t.charAt(++i));
					if (code == 'm') legacyStrike = true;
					else if (code == 'r' || isColor(code)) legacyStrike = false;
					continue;
				}
				if (SEPARATOR_CHARS.indexOf(c) >= 0) dashes++;
				else if (c == ' ') {
					if (strike || legacyStrike) struckSpaces++;
				} else return false;
			}
		}
		return dashes + struckSpaces >= MIN_SEPARATOR;
	}

	/** Where the last drawn character is (skipping § codes), or null if there's none. */
	private static int[] lastVisible(List<StringBuilder> texts) {
		int[] last = null;
		for (int seg = 0; seg < texts.size(); seg++) {
			StringBuilder t = texts.get(seg);
			for (int i = 0; i < t.length(); i++) {
				if (t.charAt(i) == '§' && i + 1 < t.length()) { i++; continue; }
				last = new int[] {seg, i};
			}
		}
		return last;
	}

	/**
	 * One space to take out: from the longest run of spaces that can shrink. A run at the start or end of the line
	 * can shrink to nothing, a run inside it to one space. Null when there's none left to take.
	 */
	private static int[] spaceToRemove(List<StringBuilder> texts) {
		// The drawn characters in order, as {segment, index}, skipping § codes.
		List<int[]> chars = new ArrayList<>();
		for (int seg = 0; seg < texts.size(); seg++) {
			StringBuilder t = texts.get(seg);
			for (int i = 0; i < t.length(); i++) {
				if (t.charAt(i) == '§' && i + 1 < t.length()) { i++; continue; }
				chars.add(new int[] {seg, i});
			}
		}
		int[] best = null;
		int bestShrink = 0;
		for (int i = 0; i < chars.size(); ) {
			if (!isSpace(texts, chars.get(i))) { i++; continue; }
			int end = i;
			while (end < chars.size() && isSpace(texts, chars.get(end))) end++;
			int len = end - i;
			int shrink = i == 0 || end == chars.size() ? len : len - 1;
			if (shrink > bestShrink) {
				best = chars.get(i);
				bestShrink = shrink;
			}
			i = end;
		}
		return best;
	}

	private static boolean isSpace(List<StringBuilder> texts, int[] pos) {
		return texts.get(pos[0]).charAt(pos[1]) == ' ';
	}

	private static <S> List<Seg<S>> build(List<Seg<S>> line, List<StringBuilder> texts) {
		List<Seg<S>> out = new ArrayList<>(line.size());
		for (int i = 0; i < line.size(); i++) {
			if (!texts.get(i).isEmpty()) out.add(new Seg<>(texts.get(i).toString(), line.get(i).style()));
		}
		return out;
	}

	/**
	 * The legacy § codes still in effect at the end of {@code text}: the last color (or nothing after a §r) and any
	 * format codes after it. Used to carry them onto the next line when a message is split at its newlines.
	 */
	public static String activeCodes(String text) {
		StringBuilder codes = new StringBuilder();
		for (int i = 0; i + 1 < text.length(); i++) {
			if (text.charAt(i) != '§') continue;
			char code = Character.toLowerCase(text.charAt(i + 1));
			if (code == 'r') codes.setLength(0);
			else if (isColor(code)) { codes.setLength(0); codes.append('§').append(code); }
			else if (code >= 'k' && code <= 'o') codes.append('§').append(code);
			i++;
		}
		return codes.toString();
	}

	private static boolean isColor(char code) {
		return (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f');
	}
}
