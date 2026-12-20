package com.sbrat.feature.party;

import com.sbrat.core.ChatBus;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What SB-Rat knows about your party, read from Hypixel's "/party list" output: who's in it, their role,
 * and whether each one is online (Hypixel's green / red dot). The party panel asks for the list when it
 * opens and hides that reply from chat; a list you type yourself updates it too.
 */
public final class Party {
	public enum Role { LEADER, MODERATOR, MEMBER }

	/** {@code online}: true / false from the dot's color, null if unknown. */
	public record Member(String name, String rank, Role role, Boolean online) {}

	private static final Pattern HEADER = Pattern.compile("^Party Members \\((\\d+)\\)$");
	private static final Pattern ROLE_LINE = Pattern.compile("^Party (Leader|Moderators|Members): (.*)$");
	private static final Pattern PERSON = Pattern.compile("(?:\\[([^\\]]+)] )?(\\w{1,16}) ●");
	private static final Pattern SEPARATOR = Pattern.compile("^-{10,}$");
	private static final Pattern CHANGED = Pattern.compile(
			"(?i)(joined the party|left the party|has been removed from the party|disbanded|transferred to|promoted|demoted|kicked)");

	/** Lines that mean you're no longer in any party, so the old member list must go (party chat would fail). */
	private static final Pattern GONE = Pattern.compile(
			"^(You left the party\\.|You have been kicked from the party by .+|(?:\\[[^\\]]+] )?\\w{1,16} has disbanded the party!"
					+ "|The party was disbanded .+|You are not in a party.*)$");

	private static volatile List<Member> members = List.of();
	private static volatile boolean inParty;
	private static volatile long updatedAt;
	private static volatile long changedAt;
	private static List<Member> building;
	private static long hideUntil;

	private Party() {}

	public static List<Member> members() { return members; }
	public static boolean inParty() { return inParty; }
	public static long updatedAt() { return updatedAt; }
	/** When chat last said the party changed (someone joined, left, was promoted...). */
	public static long changedAt() { return changedAt; }

	public static void init() {
		ChatBus.onChat((message, plain) -> read(message, plain));
		ChatBus.filter((message, plain) -> System.currentTimeMillis() < hideUntil && isListLine(plain));
	}

	/** Asks Hypixel for the party list; its reply is read and kept out of chat. */
	public static void requestList() {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		hideUntil = System.currentTimeMillis() + 3000;
		connection.sendCommand("party list");
	}

	private static boolean isListLine(String plain) {
		String t = plain.trim();
		return t.isEmpty() || SEPARATOR.matcher(t).matches() || HEADER.matcher(t).matches()
				|| ROLE_LINE.matcher(t).matches() || t.equals("You are not currently in a party.");
	}

	/** Reads one chat line. Public for the self-test. */
	public static void read(Component message, String plain) {
		String t = plain.trim();
		if (t.equals("You are not currently in a party.") || (!t.contains(": ") && GONE.matcher(t).matches())) {
			members = List.of();
			inParty = false;
			updatedAt = System.currentTimeMillis();
			building = null;
			return;
		}
		if (HEADER.matcher(t).matches()) {
			building = new ArrayList<>();
			return;
		}
		Matcher role = ROLE_LINE.matcher(t);
		if (role.matches() && building != null) {
			Role r = switch (role.group(1)) {
				case "Leader" -> Role.LEADER;
				case "Moderators" -> Role.MODERATOR;
				default -> Role.MEMBER;
			};
			building.addAll(people(message, r));
			// Hypixel ends the list with a separator line; publish as we go so a missed separator still works.
			members = List.copyOf(building);
			inParty = true;
			updatedAt = System.currentTimeMillis();
			return;
		}
		if (SEPARATOR.matcher(t).matches()) {
			building = null;
			return;
		}
		if (!t.contains(": ") && CHANGED.matcher(t).find()) changedAt = System.currentTimeMillis();
	}

	/** Names on a "Party Members: ..." line, with online status from each dot's color. */
	static List<Member> people(Component line, Role role) {
		StringBuilder text = new StringBuilder();
		List<Style> styles = new ArrayList<>();
		line.getVisualOrderText().accept((index, style, codepoint) -> {
			int before = text.length();
			text.appendCodePoint(codepoint);
			for (int k = before; k < text.length(); k++) styles.add(style);
			return true;
		});
		String s = text.toString();
		int colon = s.indexOf(": ");
		List<Member> out = new ArrayList<>();
		Matcher m = PERSON.matcher(s);
		while (m.find()) {
			if (m.start() < colon) continue;
			int dot = m.end() - 1;
			Boolean online = null;
			var color = dot < styles.size() ? styles.get(dot).getColor() : null;
			if (color != null) {
				int rgb = color.getValue() & 0xFFFFFF;
				int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF;
				if (g > 150 && r < 150) online = true;
				else if (r > 150 && g < 150) online = false;
			}
			out.add(new Member(m.group(2), m.group(1) == null ? "" : m.group(1), role, online));
		}
		return out;
	}

	/** Self-test only. */
	public static void resetForTest() {
		members = List.of();
		inParty = false;
		building = null;
		hideUntil = 0;
	}

	public static void hideRepliesForTest() {
		hideUntil = System.currentTimeMillis() + 3000;
	}
}
