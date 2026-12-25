package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.feature.party.Party;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Party chat commands: when someone in your party types "!pt" (or !PT, !ptme, !transfer...) the party is
 * transferred to them; "!w" (or !warp, !pw...) runs /party warp. Only reacts to party chat — so only
 * people in your party — never to your own messages, and the whole message has to be the command.
 * "!pt" only works for the players you list, unless you let anyone use it. Each can be turned off in
 * Settings › Chat › Party commands.
 */
public final class PartyCommands {
	/** "Party > [MVP+] Bob: !pt", also with an ironman/stranded icon after the name. */
	private static final Pattern PARTY_LINE = Pattern.compile("^Party > (?:\\[[^\\]]+] )?(\\w{1,16})(?: [^\\w\\s:]{1,3})?: (.+)$");
	private static final Pattern TRANSFER = Pattern.compile("^!(?:pt|ptme|pt me|transfer|ptransfer|party ?transfer|lead|leader)[!.]*$");
	private static final Pattern WARP = Pattern.compile("^!(?:w|warp|pw|pwarp|party ?warp)[!.]*$");
	private static final long COOLDOWN_MS = 3000;

	/** How long before the same player's ignored !pt is mentioned again. */
	private static final long HINT_COOLDOWN_MS = 5 * 60_000L;

	private static long lastRunAt;
	private static final Map<String, Long> hintedAt = new HashMap<>();

	private PartyCommands() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyblockState.onHypixel()) return;
			var player = Minecraft.getInstance().player;
			String me = player == null ? "" : player.getGameProfile().name();
			String command = commandFor(plain, me);
			if (command == null) {
				hint(refusedTransfer(plain, me));
				return;
			}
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
		if (c.partyCommandTransfer && TRANSFER.matcher(text).matches()) return mayTransfer(c, sender) ? "party transfer " + sender : null;
		if (c.partyCommandWarp && WARP.matcher(text).matches()) return "party warp";
		return null;
	}

	private static boolean mayTransfer(SkyToolsConfig.Chat c, String player) {
		return c.partyTransferAnyone || c.partyTransferPlayers.stream().anyMatch(p -> p != null && p.trim().equalsIgnoreCase(player));
	}

	/** Who just asked for the party with !pt without being on your list, or null. Public for the self-test. */
	public static String refusedTransfer(String plain, String me) {
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		if (!c.partyCommands || !c.partyCommandTransfer) return null;
		var m = PARTY_LINE.matcher(plain.trim());
		if (!m.matches() || m.group(1).equalsIgnoreCase(me) || mayTransfer(c, m.group(1))) return null;
		return TRANSFER.matcher(m.group(2).trim().toLowerCase(Locale.ROOT)).matches() ? m.group(1) : null;
	}

	/** Tells you someone asked, with a button to do it yourself. Not when somebody else is known to lead the party. */
	private static void hint(String player) {
		if (player == null) return;
		var self = Minecraft.getInstance().player;
		if (self == null || Party.members().stream().anyMatch(p -> p.role() == Party.Role.LEADER
				&& !p.name().equalsIgnoreCase(self.getGameProfile().name()))) return;
		long now = System.currentTimeMillis();
		Long last = hintedAt.get(player.toLowerCase(Locale.ROOT));
		if (last != null && now - last < HINT_COOLDOWN_MS) return;
		hintedAt.put(player.toLowerCase(Locale.ROOT), now);
		Notify.chatLater(Component.literal(player + " asked for the party with !pt, but isn't on your list. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Transfer]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
						.withClickEvent(new ClickEvent.RunCommand("/party transfer " + player))))
				.append(Component.literal(" Your list: /sbr › Chat › Party commands.").withStyle(ChatFormatting.DARK_GRAY)));
	}
}
