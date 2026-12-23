package com.sbrat.feature.safety;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The pure parts of the known-scammer check: reading the list, telling ratters from scammers, and finding the
 * player a chat line is about. No Minecraft or network code here, so it's unit-tested.
 */
public final class ScamCheck {
	/** What the list says about one player. */
	public record Entry(String reason, boolean ratter) {}

	/** "[MVP+] Name has invited you to join their party!" (also without a rank). */
	private static final Pattern PARTY_INVITE = Pattern.compile("^(?:\\[[^]]+] )?(\\w{1,16}) has invited you to join .*party!");
	/** "[VIP] Name joined the party." */
	private static final Pattern PARTY_JOIN = Pattern.compile("^(?:\\[[^]]+] )?(\\w{1,16}) joined the party\\.$");
	/** "Name has sent you a trade request. Click here to accept!" */
	private static final Pattern TRADE = Pattern.compile("^(?:\\[[^]]+] )?(\\w{1,16}) has sent you a trade request");
	/** "You have sent a trade request to Name." */
	private static final Pattern TRADE_OUT = Pattern.compile("^You have sent a trade request to (?:\\[[^]]+] )?(\\w{1,16})\\.");
	/** "Friend request from [MVP+] Name" */
	private static final Pattern FRIEND = Pattern.compile("^Friend request from (?:\\[[^]]+] )?(\\w{1,16})");
	/** "You are now friends with [MVP] Name" */
	private static final Pattern FRIENDED = Pattern.compile("^You are now friends with (?:\\[[^]]+] )?(\\w{1,16})");
	private static final Pattern NAME = Pattern.compile("^\\w{1,16}$");
	/** Words in a list reason that mean the player spreads account-stealing mods or links. */
	private static final Pattern RAT_WORDS = Pattern.compile(
			"(?i)\\b(rat|rats|ratt?er|ratt?ers|ratt?ing|ratt?ed|malware|virus|token ?(?:logger|grabber|stealer)|"
					+ "session ?(?:id|stealer|logger)|logger|grabber|stealer|stole (?:an? |their |his |her )?account|"
					+ "account (?:theft|stealing)|hacked (?:an? |their |his |her )?account|backdoor)\\b");

	private ScamCheck() {}

	/**
	 * Reads the SkyblockZ scammer list ({@code {"<uuid>": {"reason": "...", ...}, ...}}) into uuid -> entry.
	 * UUIDs are stored lowercase without dashes. Bad rows are skipped; a broken file throws.
	 */
	public static Map<String, Entry> parse(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		Map<String, Entry> out = new HashMap<>(root.size() * 2);
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			String uuid = normalizeUuid(e.getKey());
			if (uuid == null || !e.getValue().isJsonObject()) continue;
			JsonObject o = e.getValue().getAsJsonObject();
			String reason = o.has("reason") && o.get("reason").isJsonPrimitive() ? o.get("reason").getAsString() : "";
			reason = cleanReason(reason);
			out.put(uuid, new Entry(reason, isRatter(reason)));
		}
		return out;
	}

	/** "0a1b-..." or "0A1B..." -> 32 lowercase hex digits, or null if it isn't a UUID. */
	public static String normalizeUuid(String raw) {
		if (raw == null) return null;
		String u = raw.replace("-", "").trim().toLowerCase(Locale.ROOT);
		return u.matches("[0-9a-f]{32}") ? u : null;
	}

	/** True when the list's reason says the player rats (steals accounts) rather than "just" scams. */
	public static boolean isRatter(String reason) {
		return reason != null && RAT_WORDS.matcher(reason).find();
	}

	/** Strips formatting codes and control characters from list text and keeps it to one short line. */
	static String cleanReason(String reason) {
		String r = reason.replaceAll("§.", "").replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").trim();
		return r.length() > 120 ? r.substring(0, 117) + "..." : r;
	}

	/**
	 * The player a chat line comes from or is about: the sender of a chat / party / guild / private message, or
	 * the player in a party invite, party join, trade request, friend request or new friendship. Empty if none.
	 * Hypixel puts dashes around some of these inside one message, so each line of it is tried.
	 */
	public static String playerIn(String plain) {
		for (String line : plain.split("\n")) {
			for (Pattern p : new Pattern[]{PARTY_INVITE, PARTY_JOIN, TRADE, TRADE_OUT, FRIEND, FRIENDED}) {
				Matcher m = p.matcher(line.strip());
				if (m.find()) return m.group(1);
			}
		}
		return chatSender(plain);
	}

	/**
	 * Sender of a player chat line ("[86] [MVP+] Name: hi", "Party > [VIP] Name: hi", "From [MVP+] Name: hi").
	 * Lines from the server itself ("[NPC] Name: ...", "[BOSS] ...", "[SECRETS] ...") are not player chat.
	 */
	public static String chatSender(String plain) {
		int colon = plain.indexOf(": ");
		if (colon <= 0 || colon > 80) return "";
		// Guild chat puts the guild rank after the name: "Guild > [MVP+] Name [Officer]: hi".
		String head = plain.substring(0, colon).replaceAll("( \\[[^]]*])+$", "");
		if (head.startsWith("[NPC]") || head.startsWith("[BOSS]") || head.contains("[SECRETS]") || head.startsWith("To ")) return "";
		String[] parts = head.split(" ");
		String last = parts[parts.length - 1].replaceAll("[^\\w]", "");
		// Hypixel's own lines with a colon ("Area: Hub", "Profile ID: ...", "RARE DROP! ...") have spaces or no
		// rank/channel marker; real chat has either a rank, a level, a channel, or is a single word.
		if (!NAME.matcher(last).matches()) return "";
		if (parts.length > 1 && !head.contains("[") && !head.contains(">") && !head.startsWith("From ")) return "";
		return last;
	}
}
