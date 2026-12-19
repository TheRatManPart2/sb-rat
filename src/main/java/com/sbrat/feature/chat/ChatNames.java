package com.sbrat.feature.chat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the player a Hypixel chat line is about, for Alt+click to party them. No game code, so it's unit tested. */
public final class ChatNames {
	private static final String RANK = "(?:\\[[A-Z+]+] )?";
	private static final String LEVEL = "(?:\\[\\d{1,3}] )?";
	/** A SkyBlock emblem or badge between the level and the name (one to three symbols). */
	private static final String EMBLEM = "(?:[^\\w\\s\\[]{1,3} )?";
	private static final String NAME = "(\\w{1,16})";

	private static final List<Pattern> PATTERNS = List.of(
			// Player chat: "[230] ♲ [MVP+] Name: hi", "Party > [VIP] Name: hi", "Guild > Name [Officer]: hi", "From [MVP+] Name: hi"
			Pattern.compile("^(?:(?:Party|Guild|Officer|Co-op) > |From |To )?" + LEVEL + EMBLEM + RANK + NAME
					+ "(?: \\[[^]]{1,20}])?(?: [^\\w\\s:]{1,3})?: "),
			// Party, friend and guild notices: "[MVP+] Name has invited you to join their party!", "Name joined the party."
			Pattern.compile("^(?:Party Finder > |Friend > |Guild > )?" + RANK + NAME
					+ " (?:joined|left|has (?:joined|left|invited|disconnected|been removed|requested)|was removed|is visiting|disconnected)\\b"),
			// "You invited [MVP+] Name to the party!" and "The party was transferred to [VIP] Name by ..."
			Pattern.compile("^(?:You invited |The party was transferred to )" + RANK + NAME + "\\b"),
			// Dungeon deaths: " ☠ Name was killed by Withermancer and became a ghost."
			Pattern.compile("^ ?☠ " + NAME + " (?:was|fell|died|burned|suffocated|disconnected)\\b"));

	private ChatNames() {}

	/** The player name in a chat line's plain text, or null when it doesn't look like it names one. */
	public static String playerIn(String plain) {
		if (plain == null) return null;
		String text = plain.stripTrailing();
		for (Pattern p : PATTERNS) {
			Matcher m = p.matcher(text);
			if (m.find()) return m.group(1);
		}
		return null;
	}
}
