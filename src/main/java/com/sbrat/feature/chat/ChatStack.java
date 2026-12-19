package com.sbrat.feature.chat;

/**
 * Chat stacking: when the same message arrives again right after itself, the old copy goes and the new one gets
 * a gray "(x2)", "(x3)"... on the end, so spam takes one line instead of a screenful. The game side is in
 * {@link com.sbrat.mixin.ChatHistoryMixin}; this class holds the parts that don't need a running game.
 */
public final class ChatStack {
	/** Most messages chat keeps; also the most lines it keeps on screen. */
	public static final int MIN_HISTORY = 100;
	public static final int MAX_HISTORY = 5000;

	private ChatStack() {}

	/** What two messages must share to stack: their text, ignoring spaces at the ends. Null = never stacks (blank lines). */
	public static String key(String plain) {
		if (plain == null) return null;
		String k = plain.strip();
		return k.isEmpty() ? null : k;
	}

	/** The text added to the end of a message seen {@code count} times in a row ("" the first time). */
	public static String suffix(int count) {
		return count < 2 ? "" : " (x" + count + ")";
	}

	/** History size from the setting, kept between {@link #MIN_HISTORY} and {@link #MAX_HISTORY}. */
	public static int clampHistory(int lines) {
		return Math.max(MIN_HISTORY, Math.min(MAX_HISTORY, lines));
	}
}
