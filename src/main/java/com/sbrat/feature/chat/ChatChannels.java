package com.sbrat.feature.chat;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Theme;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat channel buttons (All / Party / Guild / Co-op / Officer) shown above the chat box, and a colored
 * tag in front of party, guild, co-op, officer and private messages so you can tell them apart at a glance.
 */
public final class ChatChannels {
	public enum Channel {
		ALL("All", "a", 0xFFD0D0DC),
		PARTY("Party", "p", 0xFF6C8CFF),
		GUILD("Guild", "g", 0xFF3DDC84),
		COOP("Co-op", "coop", 0xFF4FD1E0),
		OFFICER("Officer", "o", 0xFF2AA8A8);

		public final String label;
		public final String arg;
		public final int color;

		Channel(String label, String arg, int color) {
			this.label = label;
			this.arg = arg;
			this.color = color;
		}
	}

	private static final Pattern NOW_IN = Pattern.compile("^You are now in the (.+?) channel");
	/** Hypixel's answers when /chat can't switch (not in a party / guild / co-op, or not an officer). */
	private static final Pattern CANT_SWITCH = Pattern.compile(
			"(?i)^(?:You must be in a party|You're not in a party|You are not in a party|You must be in a guild|You're not in a guild"
					+ "|You are not in a guild|You must be in a co-?op|You are not in a co-?op|You don't have permission|You do not have permission"
					+ "|You must be an officer|You're not an officer)");
	private static final Pattern ALREADY_IN = Pattern.compile("(?i)^You're already in this channel");
	private static final int PILL_H = 12;
	private static final int PAD = 6;
	private static final int GAP = 3;

	private static Channel active = Channel.ALL;
	/** When to re-check the channel after joining (0 = nothing pending). */
	private static long syncAt;
	/** Until when the reply to our own /chat is hidden. */
	private static long hideReplyUntil;

	private ChatChannels() {}

	public static Channel active() { return active; }

	public static void init() {
		active = saved();
		ChatBus.onChat((message, plain) -> {
			Matcher m = NOW_IN.matcher(plain);
			if (m.find()) {
				Channel c = fromServerName(m.group(1));
				if (c != null) remember(c);
			} else if (System.currentTimeMillis() < hideReplyUntil && CANT_SWITCH.matcher(plain).find()) {
				// The channel we tried to go back to isn't available any more (left the party, etc.).
				remember(Channel.ALL);
			}
		});
		// Hide Hypixel's reply to SB-Rat's own re-check, so joining isn't noisy.
		ChatBus.filter((message, plain) -> System.currentTimeMillis() < hideReplyUntil
				&& (NOW_IN.matcher(plain).find() || ALREADY_IN.matcher(plain).find() || CANT_SWITCH.matcher(plain).find()));
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) ->
				syncAt = System.currentTimeMillis() + 4000);

		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.channelTags || !SkyblockState.onHypixel()) return message;
			int color = tagColor(plain);
			if (color == 0) return message;
			return Component.empty()
					.append(Component.literal("▍").withStyle(s -> s.withColor(TextColor.fromRgb(color & 0xFFFFFF))))
					.append(message);
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (visible()) draw(g, mc.font, s.width, s.height, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!visible() || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
				Channel c = pillAt(mc.font, s.width, s.height, (int) event.x(), (int) event.y());
				if (c == null) return true;
				switchTo(mc, c);
				return false;
			});
		});
	}

	private static boolean visible() {
		return SkyToolsConfig.get().chat.channelButtons && SkyblockState.onHypixel();
	}

	/** Server name in "You are now in the X channel" -> channel. Public for the self-test. */
	public static Channel fromServerName(String name) {
		String n = name.toUpperCase(Locale.ROOT);
		if (n.contains("CO-OP") || n.contains("COOP")) return Channel.COOP;
		if (n.contains("OFFICER")) return Channel.OFFICER;
		if (n.contains("PARTY")) return Channel.PARTY;
		if (n.contains("GUILD")) return Channel.GUILD;
		if (n.equals("ALL")) return Channel.ALL;
		return null;
	}

	/** The tag color for a chat line, or 0 for no tag. Public for the self-test. */
	public static int tagColor(String plain) {
		if (plain.startsWith("Party > ")) return Channel.PARTY.color;
		if (plain.startsWith("Guild > ")) return Channel.GUILD.color;
		if (plain.startsWith("Co-op > ")) return Channel.COOP.color;
		if (plain.startsWith("Officer > ")) return Channel.OFFICER.color;
		if (plain.startsWith("From ") && plain.contains(": ")) return 0xFFFF77E0;
		if (plain.startsWith("To ") && plain.contains(": ")) return 0xFFB05FA0;
		return 0;
	}

	private static void switchTo(Minecraft mc, Channel c) {
		if (mc.player == null) return;
		mc.player.connection.sendCommand("chat " + c.arg);
		remember(c);
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
	}

	/**
	 * A few seconds after joining Hypixel: put you back in the channel you last used, so the buttons always
	 * show the channel you're really in (Hypixel answers "You are now in the X channel", which SB-Rat hides).
	 */
	public static void tick(Minecraft mc) {
		if (syncAt == 0 || System.currentTimeMillis() < syncAt) return;
		if (mc.player == null) return;
		if (!SkyblockState.onHypixel()) {
			// Not recognised as Hypixel yet (or not Hypixel at all): try again shortly, give up after a while.
			if (System.currentTimeMillis() - syncAt > 30_000) syncAt = 0;
			return;
		}
		syncAt = 0;
		if (!SkyToolsConfig.get().chat.keepChannel) return;
		Channel c = saved();
		hideReplyUntil = System.currentTimeMillis() + 5000;
		active = c;
		mc.player.connection.sendCommand("chat " + c.arg);
	}

	private static void remember(Channel c) {
		active = c;
		var cfg = SkyToolsConfig.get().chat;
		if (!c.name().equals(cfg.lastChannel)) {
			cfg.lastChannel = c.name();
			SkyToolsConfig.save();
		}
	}

	private static Channel saved() {
		try {
			return Channel.valueOf(SkyToolsConfig.get().chat.lastChannel);
		} catch (RuntimeException e) {
			return Channel.ALL;
		}
	}

	private static int pillWidth(Font font, Channel c) {
		return font.width(c.label) + PAD * 2;
	}

	private static int totalWidth(Font font) {
		int w = 0;
		for (Channel c : Channel.values()) w += pillWidth(font, c) + GAP;
		return w - GAP;
	}

	/** Pills sit at the bottom right, just above the chat input box. */
	private static int rowY(int screenH) {
		return screenH - 14 - PILL_H - 3;
	}

	private static Channel pillAt(Font font, int screenW, int screenH, int mx, int my) {
		int y = rowY(screenH);
		if (my < y || my >= y + PILL_H) return null;
		int x = screenW - 4 - totalWidth(font);
		for (Channel c : Channel.values()) {
			int w = pillWidth(font, c);
			if (mx >= x && mx < x + w) return c;
			x += w + GAP;
		}
		return null;
	}

	private static void draw(GuiGraphicsExtractor g, Font font, int screenW, int screenH, int mx, int my) {
		int y = rowY(screenH);
		int x = screenW - 4 - totalWidth(font);
		Channel hovered = pillAt(font, screenW, screenH, mx, my);
		for (Channel c : Channel.values()) {
			int w = pillWidth(font, c);
			boolean on = c == active;
			boolean hover = c == hovered;
			int bg = on ? Theme.withAlpha(c.color, 0xC8) : hover ? 0xD0262633 : 0xB0101018;
			Theme.panel(g, x, y, w, PILL_H, bg);
			if (!on) Theme.outline(g, x, y, w, PILL_H, Theme.withAlpha(c.color, hover ? 0xFF : 0x90));
			int text = on ? 0xFF0B0B10 : hover ? 0xFFFFFFFF : c.color;
			g.text(font, Component.literal(c.label), x + (w - font.width(c.label)) / 2, y + 2, text, false);
			x += w + GAP;
		}
	}
}
