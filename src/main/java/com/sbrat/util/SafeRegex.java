package com.sbrat.util;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Runs regexes the player wrote themselves (chat rules, custom chat filters) against text other players control.
 *
 * A badly written pattern such as {@code (.*a){20}c} can take minutes on a crafted chat line ("catastrophic
 * backtracking"), and chat is handled on the game thread, so anyone in chat could freeze the game. Here every
 * match gets a small time budget; a match that runs past it counts as "no match" and the pattern is reported
 * once. Pure Java, so it has unit tests.
 */
public final class SafeRegex {
	/** Time one match may take. Normal chat patterns finish in microseconds. */
	public static final long BUDGET_NANOS = 20_000_000L; // 20 ms
	/** Longest pattern accepted from the settings. */
	public static final int MAX_PATTERN_LENGTH = 1000;
	/** Longest text a pattern is run on; the rest of a giant line is ignored. */
	public static final int MAX_INPUT_LENGTH = 8192;

	private static final Set<String> reported = ConcurrentHashMap.newKeySet();
	private static volatile Consumer<String> onSlowPattern = p -> {};

	private SafeRegex() {}

	/** Thrown (and caught here) when a match runs out of time. */
	public static final class TooSlow extends RuntimeException {
		TooSlow() {
			super("regex took too long", null, false, false);
		}
	}

	/** Where to report a pattern that ran out of time (once per pattern). */
	public static void onSlowPattern(Consumer<String> listener) {
		onSlowPattern = listener == null ? p -> {} : listener;
	}

	/** Compiles a pattern from the settings; throws {@link PatternSyntaxException} if it's invalid or too long. */
	public static Pattern compile(String regex) {
		if (regex.length() > MAX_PATTERN_LENGTH) {
			throw new PatternSyntaxException("pattern longer than " + MAX_PATTERN_LENGTH + " characters", regex, MAX_PATTERN_LENGTH);
		}
		return Pattern.compile(regex);
	}

	/**
	 * A matcher whose input stops answering once the budget is spent: any later step of the match throws
	 * {@link TooSlow}. Use {@link #find(Matcher)} to run it.
	 */
	public static Matcher matcher(Pattern pattern, CharSequence input) {
		return matcher(pattern, input, BUDGET_NANOS);
	}

	static Matcher matcher(Pattern pattern, CharSequence input, long budgetNanos) {
		CharSequence text = input.length() > MAX_INPUT_LENGTH ? input.subSequence(0, MAX_INPUT_LENGTH) : input;
		return pattern.matcher(new Deadline(text, System.nanoTime() + budgetNanos));
	}

	/** {@code matcher.find()}, but false (and reported) if it runs out of time. */
	public static boolean find(Matcher matcher) {
		try {
			return matcher.find();
		} catch (TooSlow e) {
			report(matcher.pattern());
			return false;
		}
	}

	/** True if the pattern is found in the text within the time budget. */
	public static boolean find(Pattern pattern, CharSequence input) {
		return find(matcher(pattern, input));
	}

	private static void report(Pattern pattern) {
		if (reported.add(pattern.pattern())) onSlowPattern.accept(pattern.pattern());
	}

	/** The text, checking the clock every so often while the regex engine reads it. */
	private static final class Deadline implements CharSequence {
		private final CharSequence inner;
		private final long deadline;
		private int reads;

		Deadline(CharSequence inner, long deadline) {
			this.inner = inner;
			this.deadline = deadline;
		}

		@Override
		public char charAt(int index) {
			if ((++reads & 0x3FF) == 0 && System.nanoTime() - deadline > 0) throw new TooSlow();
			return inner.charAt(index);
		}

		@Override
		public int length() {
			return inner.length();
		}

		@Override
		public CharSequence subSequence(int start, int end) {
			// Only used to copy out a match or group once matching is done; no clock needed.
			return inner.subSequence(start, end);
		}

		@Override
		public String toString() {
			return inner.toString();
		}
	}
}
