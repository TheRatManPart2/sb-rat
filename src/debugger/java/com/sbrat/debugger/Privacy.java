package com.sbrat.debugger;

import java.util.regex.Pattern;

/**
 * Keeps private things out of reports, since they're made to be shared: what players say in chat, your name, and
 * anything that looks like an ID, a key or an email address.
 */
public final class Privacy {
	private static final Pattern CHANNEL = Pattern.compile("^(From|To|Party|P|Guild|G|Officer|O|Co-op)( >)? .*");
	/** Lines the game itself writes with a "name: text" shape. */
	private static final Pattern GAME_SPEAKER = Pattern.compile("^\\[(NPC|BOSS|CROWD|STATUE|MVP Statue|SKULL)] .*");
	private static final Pattern UUID = Pattern.compile("(?i)\\b[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}\\b");
	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+");
	private static final Pattern LONG_CODE = Pattern.compile("[A-Za-z0-9_\\-]{48,}");

	private Privacy() {}

	/** A chat line as it goes in the report. The words of player messages are left out; game messages stay. */
	public static String chat(String plain, String ownName) {
		String line = plain.strip();
		int colon = line.indexOf(": ");
		if (colon >= 0 && !GAME_SPEAKER.matcher(line).matches()) {
			String speaker = line.substring(0, colon);
			return CHANNEL.matcher(line).matches() ? "(private or group message left out)"
					: clean(speaker, ownName) + ": (text left out)";
		}
		return clean(line, ownName);
	}

	/** Only the command itself: what follows can be a message or a name. */
	public static String command(String command) {
		int space = command.indexOf(' ');
		return "/" + (space < 0 ? command : command.substring(0, space) + " (rest left out)");
	}

	/** Masks IDs, keys, email addresses and your own name. */
	public static String clean(String text, String ownName) {
		String out = UUID.matcher(text).replaceAll("(id)");
		out = EMAIL.matcher(out).replaceAll("(email)");
		out = LONG_CODE.matcher(out).replaceAll("(code)");
		if (ownName != null && ownName.length() >= 3) {
			out = out.replaceAll("(?i)\\b" + Pattern.quote(ownName) + "\\b", "(you)");
		}
		return out;
	}
}
