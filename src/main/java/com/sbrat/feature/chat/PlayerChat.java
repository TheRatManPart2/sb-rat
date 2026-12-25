package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.ChatWaypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.network.chat.Component;

import java.util.regex.Pattern;

/** Player-chat tweaks: hide the SkyBlock level prefix, and turn posted coordinates into waypoints. */
public final class PlayerChat {
	private static final Pattern LEVEL_PREFIX_PLAIN = Pattern.compile("^\\[\\d{1,3}] ");
	/** The same prefix in raw text, allowing colour codes around the digits. */
	private static final Pattern LEVEL_PREFIX_RAW =
			Pattern.compile("^(?:§[0-9a-fk-or])*\\[(?:§[0-9a-fk-or])*\\d{1,3}(?:§[0-9a-fk-or])*](?:§[0-9a-fk-or])* ");
	private static final Pattern NAME = Pattern.compile("^\\w{1,16}$");

	private PlayerChat() {}

	public static void init() {
		ChatBus.onChat(PlayerChat::onChat);
		ChatBus.modifyChat(PlayerChat::modify);
		ChatBus.modifyChat((message, plain) -> SkyblockState.onHypixel() ? ChatWaypoints.addButton(message) : message);
	}

	/** Name of the player who sent this chat line, or empty if it isn't player chat. */
	public static String sender(String plain) {
		int colon = plain.indexOf(": ");
		if (colon <= 0 || colon > 80) return "";
		// Guild chat puts the guild rank after the name: "Guild > [MVP+] Name [Officer]: hi".
		String head = plain.substring(0, colon).replaceAll("( \\[[^]]*])+$", "");
		String[] parts = head.split(" ");
		String last = parts[parts.length - 1].replaceAll("[^\\w]", "");
		return NAME.matcher(last).matches() ? last : "";
	}

	private static void onChat(Component message, String plain) {
		if (!SkyblockState.onHypixel()) return;
		ChatWaypoints.onChat(plain);
	}

	private static Component modify(Component message, String plain) {
		if (!SkyblockState.onHypixel()) return message;
		if (SkyToolsConfig.get().chat.hideSkyblockLevel && LEVEL_PREFIX_PLAIN.matcher(plain).find() && !sender(plain).isEmpty()) {
			return Text.removeMatches(message, LEVEL_PREFIX_RAW);
		}
		return message;
	}
}
