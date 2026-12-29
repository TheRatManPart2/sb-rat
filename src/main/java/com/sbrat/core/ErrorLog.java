package com.sbrat.core;

import com.sbrat.SkyTools;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Logs an error from something that runs every frame or tick once, instead of filling the log with the same
 * stack trace dozens of times a second. A different kind of error from the same place is logged too.
 */
public final class ErrorLog {
	private static final Set<String> reported = ConcurrentHashMap.newKeySet();

	private ErrorLog() {}

	/** Logs {@code e} the first time {@code what} fails this way. */
	public static void once(String what, Throwable e) {
		if (firstTime(what, e)) {
			SkyTools.LOGGER.error(RecentErrors.ONCE, what, e);
			RecentErrors.add(what + " failed", e);
		}
	}

	/** Whether this is the first error of this kind from {@code what}. Public for the self-test. */
	public static boolean firstTime(String what, Throwable e) {
		return reported.add(what + "|" + e.getClass().getName());
	}
}
