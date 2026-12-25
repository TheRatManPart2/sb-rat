package com.sbrat.feature.chat;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the player a Hypixel chat line is about, for Alt+click to party them. No game code, so it's unit tested. */
public final class ChatNames {
	/** "[MVP+] ", "[YOUTUBE] ", staff's "[ዞ] "... but not the tags Hypixel puts on characters that aren't players. */
	private static final String RANK = "(?:\\[(?!(?:NPC|BOSS|STATUE|CROWD|SECRETS)])[\\p{Lu}\\p{Lo}+]+] )?";
	private static final String LEVEL = "(?:\\[\\d{1,3}] )?";
	/** A SkyBlock emblem or badge between the level and the name (one to three symbols). */
	private static final String EMBLEM = "(?:[^\\w\\s\\[]{1,3} )?";
	private static final String NAME = "(\\w{1,16})";
	private static final String PLAYER = RANK + NAME;

	/** Player chat: "[230] ♲ [MVP+] Name: hi", "Party > [VIP] Name: hi", "Guild > Name [Officer]: hi", "From [MVP+] Name: hi" */
	private static final Pattern CHAT = Pattern.compile(
			"^(?:(?:Party|Guild|Officer|Co-op) > |From |To )?" + LEVEL + EMBLEM + PLAYER
					+ "(?: \\[[^]]{1,20}])?(?: [^\\w\\s:]{1,3})?: ");

	/** Hypixel's own lines, tried in order: where two players are named, the one the line is about comes first. */
	private static final List<Pattern> NOTICES = List.of(
			// Friends: "You are now friends with [MVP] Name", "Friend request from [MVP+] Name"
			Pattern.compile("^(?:You are (?:now|already|no longer) friends with |Friend request from |You (?:sent|have sent) a friend request to "
					+ "|Your friend request to )" + PLAYER + "\\b"),
			Pattern.compile("^You removed " + PLAYER + " from your friends list\\b"),
			Pattern.compile("^You (?:denied|declined|accepted) " + PLAYER + "'s? friend request\\b"),
			// Party: "You have joined [MVP+] Name's party!", "The party leader, [VIP] Name has disconnected, ..."
			Pattern.compile("^You have joined " + PLAYER + "'s? party\\b"),
			Pattern.compile("^(?:You'll be partying with: |Party Leader: |The party leader, |The party invite to "
					+ "|The party was transferred to |You have been kicked from the party by |Kicked )" + PLAYER + "\\b"),
			// "[VIP] A invited [MVP] B to the party!", "[VIP] A has promoted [MVP] B to Party Moderator"
			Pattern.compile("^" + RANK + "\\w{1,16} (?:invited|has promoted|has demoted) " + PLAYER + " to (?:the party|Party )"),
			Pattern.compile("^You invited " + PLAYER + "\\b"),
			// Trades and auctions
			Pattern.compile("^(?:You (?:have )?sent a trade request to |Trade completed with |(?:Your|The) trade request (?:to|from) "
					+ "|(?:Your|The) trade with |You are (?:now|already) trading with )" + PLAYER + "\\b"),
			Pattern.compile("^You (?:denied|declined|accepted|cancell?ed) " + PLAYER + "'s? trade request\\b"),
			Pattern.compile("^You collected .* to " + PLAYER + " in an auction!"),
			Pattern.compile("^\\[Auction] " + PLAYER + " bought "),
			// Dungeons and drops: "☠ Name was killed by ...", "PUZZLE FAIL! Name ...", "LOOT SHARE You received loot for assisting Name!"
			Pattern.compile("^☠ " + NAME + " (?:was|fell|died|burned|suffocated|disconnected)\\b"),
			Pattern.compile("^❣ " + NAME + " was revived\\b"),
			Pattern.compile("^PUZZLE (?:FAIL|SOLVED)! " + NAME + " "),
			Pattern.compile("^LOOT SHARE .* for assisting " + PLAYER + "!"),
			// Anything a player did: "[MVP+] Name has invited you to join their party!", "Friend > Name joined.",
			// "[SkyBlock] [VIP] Name is visiting Your Island!", ">>> [MVP++] Name joined the lobby! <<<"
			Pattern.compile("^(?:Party Finder > |Friend > |Guild > |\\[SkyBlock] |>>> )?" + PLAYER
					+ " (?:joined|left|removed you from their friends list|cancell?ed the trade|(?:accepted|declined|denied) your trade request|opened a WITHER door|set their class to"
					+ "|(?:spooked|slid|sled) into the lobby"
					+ "|has (?:joined|left|invited|disconnected|rejoined|been removed|requested|disbanded|obtained"
					+ "|sent you|declined|denied|accepted)"
					+ "|was (?:removed|kicked|promoted|demoted)"
					+ "|is (?:visiting|now ready|no longer ready|now a best friend|no longer a best friend|currently offline|already in|not online)"
					+ "|isn't on your friends list|disconnected)\\b"),
			// Any other line with a player rank in it: the word after the rank is a name.
			Pattern.compile("^(?!\\[(?:NPC|BOSS|STATUE|CROWD)]).*?\\[(?:VIP\\+?|MVP\\+{0,2}|YOUTUBE|ADMIN|GM|ዞ|PIG\\+{3})] " + NAME + "\\b"));

	/** Words that start Hypixel's own sentences ("You left the party."), so they aren't taken for a name. */
	private static final Set<String> NOT_NAMES = Set.of("you", "your", "the", "this", "that", "they", "party", "guild",
			"everyone", "someone", "player", "a", "an", "all");

	private ChatNames() {}

	/** Who typed this chat line, or null if it isn't a player talking (an NPC, a notice from Hypixel). */
	public static String speaker(String plain) {
		Matcher chat = CHAT.matcher(plain.strip());
		return chat.find() ? chat.group(1) : null;
	}

	/**
	 * The player name in a chat message's plain text, or null when it doesn't look like it names one. Hypixel sends
	 * some notices (friend requests, party invites) as one message with dashes above and below, so each line is tried.
	 */
	public static String playerIn(String plain) {
		if (plain == null) return null;
		for (String raw : plain.split("\n")) {
			String line = raw.strip();
			if (line.isEmpty()) continue;
			Matcher chat = CHAT.matcher(line);
			if (chat.find()) return chat.group(1);
			for (Pattern p : NOTICES) {
				Matcher m = p.matcher(line);
				if (m.find() && !NOT_NAMES.contains(m.group(1).toLowerCase(Locale.ROOT))) return m.group(1);
			}
		}
		return null;
	}
}
