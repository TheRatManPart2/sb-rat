package com.sbrat.util;

import java.util.Locale;
import java.util.Set;

/** A little joke: ask the inventory or settings search "what is the meaning of life" and SB-Rat answers. */
public final class EasterEgg {
	private static final Set<String> QUESTIONS = Set.of("what is the meaning of life", "whats the meaning of life");
	private static final String SHORT_ANSWER = "Rats.";
	private static final String LONG_ANSWER = "The meaning of life? Rats.";

	private EasterEgg() {}

	/** A short reply for this search text, or null. Public for the self-test. */
	public static String reply(String text) {
		return isQuestion(text) ? SHORT_ANSWER : null;
	}

	/** A longer reply for this search text, or null. */
	public static String longReply(String text) {
		return isQuestion(text) ? LONG_ANSWER : null;
	}

	private static boolean isQuestion(String text) {
		if (text == null || text.length() > 64) return false;
		String normalized = text.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z ]", " ").replaceAll("\\s+", " ").trim();
		return QUESTIONS.contains(normalized);
	}
}
