package com.sbrat.core;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SB-Rat's last few errors and warnings, kept in memory for the bug report (Tools › Bug report).
 *
 * <p>Bug reports get posted in public, so only what comes from the code itself is kept: the message without the
 * values filled into it, the kind of error, an HTTP status, and which code it happened in. Never an error's own
 * text, which can hold names, chat, links or file paths.
 */
public final class RecentErrors {
	private static final int MAX = 8, MAX_FRAMES = 6;
	/** How {@link ErrorLog} logs; it calls {@link #add} itself, because it knows what failed. */
	static final String ONCE = "{} failed (logged once)";
	private static final Pattern KIND = Pattern.compile("^(?:[\\w$]+\\.)*([\\w$]+(?:Exception|Error))(?=:|$)");
	private static final Pattern STATUS = Pattern.compile("\\b(?:HTTP|status)[ :=]+([1-5]\\d\\d)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLASS_NAME = Pattern.compile("(?:[a-z_]\\w*\\.){2,}[A-Z][\\w$]*(?:/\\S+)?");

	/** Code that's part of the game, Java or their libraries: it doesn't say which mods someone uses. */
	private static final List<String> COMMON = List.of("java.", "javax.", "jdk.", "sun.", "net.minecraft.", "com.mojang.",
			"net.fabricmc.", "org.spongepowered.", "org.lwjgl.", "org.joml.", "org.apache.", "org.slf4j.", "com.google.",
			"it.unimi.", "io.netty.", "kotlin.");

	/** One problem: what happened, where in the code, how often and when last. */
	public record Entry(String what, List<String> where, int times, long lastAt) {}

	private static final Deque<Entry> ENTRIES = new ArrayDeque<>();

	private RecentErrors() {}

	/** Starts listening to SB-Rat's own log. */
	public static void init() {
		if (!(LogManager.getLogger("SB-Rat") instanceof org.apache.logging.log4j.core.Logger logger)) return;
		Listener listener = new Listener();
		listener.start();
		// Added to the settings SB-Rat's log already uses. logger.addAppender would give it settings of its own, and
		// then nothing SB-Rat logs reaches the log file any more.
		logger.getContext().getConfiguration().getLoggerConfig("SB-Rat").addAppender(listener, Level.WARN, null);
	}

	private static final class Listener extends AbstractAppender {
		Listener() {
			super("SB-Rat recent errors", null, null, true, Property.EMPTY_ARRAY);
		}

		@Override
		public void append(LogEvent event) {
			if (!event.getLoggerName().equals("SB-Rat") || !event.getLevel().isMoreSpecificThan(Level.WARN)) return;
			String format = event.getMessage().getFormat();
			if (format == null || format.equals(ONCE)) return;
			add(format + details(event.getMessage().getParameters()), event.getThrown());
		}
	}

	/** The safe part of a message's values: kinds of errors and HTTP statuses, e.g. " (IOException, HTTP 503)". Public for the tests. */
	public static String details(Object[] values) {
		List<String> out = new ArrayList<>();
		if (values != null) {
			for (Object v : values) {
				if (v == null || v instanceof Throwable) continue;
				String s = v.toString();
				Matcher kind = KIND.matcher(s), status = STATUS.matcher(s);
				if (kind.find()) out.add(kind.group(1));
				if (status.find()) out.add("HTTP " + status.group(1));
			}
		}
		return out.isEmpty() ? "" : " (" + String.join(", ", out) + ")";
	}

	/** Remembers a problem. {@code what} must come from the code, never from the game, a player or a server. */
	public static void add(String what, Throwable error) {
		// An addon's box or helper can fail inside SB-Rat's code: then the name in "what" is the addon's, so leave it out.
		String text = error != null && fromOtherMod(error, RecentErrors::isOurs) ? "Something from another mod failed"
				: withoutForeignClasses(what, RecentErrors::isOurs);
		List<String> where = new ArrayList<>();
		if (error != null) {
			Throwable cause = error;
			for (int i = 0; i < 8 && cause.getCause() != null; i++) cause = cause.getCause();
			text += ": " + kind(error) + (cause == error ? "" : ", caused by " + kind(cause));
			where = frames(cause.getStackTrace(), RecentErrors::isOurs);
		}
		remember(new Entry(text, List.copyOf(where), 1, System.currentTimeMillis()));
	}

	/** Whether another mod's code was involved in an error. Public for the tests. */
	public static boolean fromOtherMod(Throwable error, Predicate<String> ours) {
		for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
			for (StackTraceElement f : t.getStackTrace()) {
				if (!ours.test(f.getClassName()) && COMMON.stream().noneMatch(f.getClassName()::startsWith)) return true;
			}
		}
		return false;
	}

	private static String kind(Throwable t) {
		String name = t.getClass().getName();
		return isOurs(name) || COMMON.stream().anyMatch(name::startsWith)
				? t.getClass().getSimpleName() : "an error from another mod";
	}

	private static synchronized void remember(Entry e) {
		for (Entry old : ENTRIES) {
			if (!old.what().equals(e.what()) || !old.where().equals(e.where())) continue;
			ENTRIES.remove(old);
			e = new Entry(e.what(), e.where(), old.times() + 1, e.lastAt());
			break;
		}
		ENTRIES.addLast(e);
		if (ENTRIES.size() > MAX) ENTRIES.removeFirst();
	}

	/** The problems so far, newest first. */
	public static synchronized List<Entry> all() {
		List<Entry> out = new ArrayList<>(ENTRIES);
		java.util.Collections.reverse(out);
		return out;
	}

	/** Whether a class is part of SB-Rat itself (not of an addon or another mod). */
	private static boolean isOurs(String className) {
		if (!className.startsWith("com.sbrat.")) return false;
		int end = className.indexOf('$');
		// Ours come from the same jar (or folder, while developing) as this class.
		String home = home(RecentErrors.class.getName());
		return !home.isEmpty() && home.equals(home(end < 0 ? className : className.substring(0, end)));
	}

	/** The jar or folder a class comes from, or "". */
	private static String home(String className) {
		String file = className.replace('.', '/') + ".class";
		java.net.URL url = RecentErrors.class.getClassLoader().getResource(file);
		return url == null || !url.toString().endsWith(file) ? "" : url.toString().substring(0, url.toString().length() - file.length());
	}

	/** Where it happened, as short lines. Code of other mods is only called that, never named. Public for the tests. */
	public static List<String> frames(StackTraceElement[] trace, Predicate<String> ours) {
		List<String> out = new ArrayList<>();
		for (StackTraceElement f : trace) {
			String c = f.getClassName();
			String line;
			if (ours.test(c) || COMMON.stream().anyMatch(c::startsWith)) {
				// mixins add methods to Minecraft's classes, with the mod's id in the name
				boolean added = f.getMethodName().indexOf('$') >= 0 && !f.getMethodName().contains("sbrat$")
						&& !f.getMethodName().startsWith("lambda$");
				line = c.replaceFirst("\\$\\$Lambda.*", "") + "." + (added ? "(another mod)" : f.getMethodName())
						+ (f.getLineNumber() > 0 ? ":" + f.getLineNumber() : "");
			} else {
				line = "(another mod)";
			}
			if (out.isEmpty() || !out.getLast().equals(line)) out.add(line);
			if (out.size() >= MAX_FRAMES) break;
		}
		return out;
	}

	/** Replaces full class names that aren't SB-Rat's own with "another mod". Public for the tests. */
	public static String withoutForeignClasses(String text, Predicate<String> ours) {
		return CLASS_NAME.matcher(text).replaceAll(m -> {
			String name = m.group().replaceFirst("(\\$\\$Lambda|/).*", "");
			return Matcher.quoteReplacement(ours.test(name) ? name : "another mod");
		});
	}
}
