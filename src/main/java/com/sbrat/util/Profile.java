package com.sbrat.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which SkyBlock profile you're on ("Apple", "Banana"…): from Hypixel's "You are playing on profile: …" line
 * when you join SkyBlock, or the tab list's "Profile: …" line. Empty until one of them has been seen.
 */
public final class Profile {
	private static final Pattern PLAYING = Pattern.compile("^You are playing on profile: ([A-Za-z]+)");
	private static final Pattern TAB = Pattern.compile("^Profile: ([A-Za-z]+)");

	private static volatile String fromChat = "";

	private Profile() {}

	public static void init() {
		com.sbrat.core.ChatBus.onChat((message, plain) -> {
			String n = fromChat(plain);
			if (!n.isEmpty()) fromChat = n;
		});
	}

	/** "Apple" from "You are playing on profile: Apple (Co-op)", else "". Public for the self-test. */
	public static String fromChat(String plain) {
		Matcher m = PLAYING.matcher(plain.trim());
		return m.find() ? m.group(1) : "";
	}

	/** "Apple" from a tab list line "Profile: Apple ♲", else "". Public for the self-test. */
	public static String fromTab(String line) {
		if (!line.contains("Profile: ")) return ""; // nearly every line
		Matcher m = TAB.matcher(line.trim());
		return m.find() ? m.group(1) : "";
	}

	/** The current profile's name, or "" if not known yet. */
	public static String name() {
		if (!fromChat.isEmpty()) return fromChat;
		for (String line : SkyblockState.tabLines()) {
			String n = fromTab(line);
			if (!n.isEmpty()) return n;
		}
		return "";
	}
}
