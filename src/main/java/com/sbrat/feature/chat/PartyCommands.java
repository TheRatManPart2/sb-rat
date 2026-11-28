package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Party chat commands: when someone in your party types "!pt" (or !PT, !ptme, !transfer...) the party is
 * transferred to them; "!w" (or !warp, !pw...) runs /party warp. Only reacts to party chat — so only
 * people in your party — never to your own messages, and the whole message has to be the command.
 * Each can be turned off in Settings › Chat › Party commands.
 */
public final class PartyCommands {
	/** "Party > [MVP+] Bob: !pt", also with an ironman/stranded icon after the name. */
	private static final Pattern PARTY_LINE = Pattern.compile("^Party > (?:\\[[^\\]]+] )?(\\w{1,16})(?: [^\\w\\s:]{1,3})?: (.+)$");
	private static final Pattern TRANSFER = Pattern.compile("^!(?:pt|ptme|pt me|transfer|ptransfer|party ?transfer|lead|leader)[!.]*$");
	private static final Pattern WARP = Pattern.compile("^!(?:w|warp|pw|pwarp|party ?warp)[!.]*$");
	private static final long COOLDOWN_MS = 3000;

	private static long lastRunAt;

	private PartyCommands() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyblockState.onHypixel()) return;
			var player = Minecraft.getInstance().player;
			String me = player == null ? "" : player.getGameProfile().name();
			String command = commandFor(plain, me);
			if (command == null) return;
			long now = System.currentTimeMillis();
			if (now - lastRunAt < COOLDOWN_MS) return;
			lastRunAt = now;
			Minecraft.getInstance().execute(() -> {
				var connection = Minecraft.getInstance().getConnection();
				if (connection == null) return;
				connection.sendCommand(command);
				Notify.chat(Component.literal("Party command: /" + command).withStyle(ChatFormatting.GRAY));
			});
		});
	}

	/**
	 * The command to run for a chat line, or null. {@code me} is your own name (your messages are ignored).
	 * Public for the self-test.
	 */
	public static String commandFor(String plain, String me) {
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		if (!c.partyCommands) return null;
		var m = PARTY_LINE.matcher(plain.trim());
		if (!m.matches()) return null;
		String sender = m.group(1);
		if (sender.equalsIgnoreCase(me)) return null;
		String text = m.group(2).trim().toLowerCase(Locale.ROOT);
		if (c.partyCommandTransfer && TRANSFER.matcher(text).matches()) return "party transfer " + sender;
		if (c.partyCommandWarp && WARP.matcher(text).matches()) return "party warp";
		return null;
	}
}
