package com.sbrat.util;

/**
 * Counts client ticks (20 a second). For things drawn every frame whose contents can't change more often than that:
 * work them out when {@link #now()} changes and draw the same thing until then.
 */
public final class ClientTicks {
	private static int now;

	private ClientTicks() {}

	/** Called first thing every client tick. */
	public static void next() {
		now++;
	}

	public static int now() {
		return now;
	}
}
