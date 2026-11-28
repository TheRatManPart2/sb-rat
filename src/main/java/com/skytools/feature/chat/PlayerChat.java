package com.skytools.feature.chat;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.ChatBus;
import com.skytools.core.Notify;
import com.skytools.core.Waypoints;
import com.skytools.util.SkyblockState;
import com.skytools.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Player-chat tweaks: hide the SkyBlock level prefix, star marked players,
 * turn posted coordinates into waypoints, and remember who last messaged you (for /rboop).
 */
public final class PlayerChat {
	private static final Pattern LEVEL_PREFIX_PLAIN = Pattern.compile("^\\[\\d{1,3}] ");
	/** The same prefix in raw text, allowing colour codes around the digits. */
	private static final Pattern LEVEL_PREFIX_RAW =
			Pattern.compile("^(?:§[0-9a-fk-or])*\\[(?:§[0-9a-fk-or])*\\d{1,3}(?:§[0-9a-fk-or])*](?:§[0-9a-fk-or])* ");
	private static final Pattern COORDS = Pattern.compile(
			"x:? ?(-?\\d{1,7})(?:\\.\\d+)?,? ?y:? ?(-?\\d{1,4})(?:\\.\\d+)?,? ?z:? ?(-?\\d{1,7})", Pattern.CASE_INSENSITIVE);
	private static final Pattern DM_FROM = Pattern.compile("^From (?:\\[[^\\]]+] )?(\\w{1,16}): ");
	private static final Pattern NAME = Pattern.compile("^\\w{1,16}$");

	private static String lastMessager = "";

	private PlayerChat() {}

	public static String lastMessager() {
		return lastMessager;
	}

	public static void init() {
		ChatBus.onChat(PlayerChat::onChat);
		ChatBus.modifyChat(PlayerChat::modify);
	}

	/** Name of the player who sent this chat line, or empty if it isn't player chat. */
	public static String sender(String plain) {
		int colon = plain.indexOf(": ");
		if (colon <= 0 || colon > 80) return "";
		String head = plain.substring(0, colon);
		String[] parts = head.split(" ");
		String last = parts[parts.length - 1].replaceAll("[^\\w]", "");
		return NAME.matcher(last).matches() ? last : "";
	}

	private static void onChat(Component message, String plain) {
		if (!SkyblockState.onHypixel()) return;
		SkyToolsConfig.Chat config = SkyToolsConfig.get().chat;

		Matcher dm = DM_FROM.matcher(plain);
		if (dm.find()) lastMessager = dm.group(1);

		if (config.coordsToWaypoint) {
			String sender = sender(plain);
			if (!sender.isEmpty()) {
				Matcher m = COORDS.matcher(plain.substring(plain.indexOf(": ") + 2));
				if (m.find()) {
					BlockPos pos = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
					Waypoints.addTemporary(sender, pos, 0x55FFFF, config.coordsWaypointSeconds);
				}
			}
		}
	}

	private static Component modify(Component message, String plain) {
		if (!SkyblockState.onHypixel()) return message;
		SkyToolsConfig config = SkyToolsConfig.get();
		Component result = message;

		if (config.chat.hideSkyblockLevel && LEVEL_PREFIX_PLAIN.matcher(plain).find() && !sender(plain).isEmpty()) {
			result = Text.removeMatches(result, LEVEL_PREFIX_RAW);
		}

		if (config.chat.markedPlayersInChat && !config.markedPlayers.isEmpty()) {
			String sender = sender(plain).toLowerCase(Locale.ROOT);
			if (!sender.isEmpty() && config.markedPlayers.stream().anyMatch(n -> n.equalsIgnoreCase(sender))) {
				result = Component.literal("★ ").withStyle(ChatFormatting.YELLOW).append(result);
			}
		}
		return result;
	}

	/** /rboop: boops whoever messaged you last. */
	public static void replyBoop() {
		Minecraft mc = Minecraft.getInstance();
		if (lastMessager.isEmpty() || mc.getConnection() == null) {
			Notify.chat("Nobody has messaged you yet.");
			return;
		}
		mc.getConnection().sendCommand("boop " + lastMessager);
	}
}
