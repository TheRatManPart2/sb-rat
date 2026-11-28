package com.sbrat.feature.chat;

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
	private static final int PILL_H = 12;
	private static final int PAD = 6;
	private static final int GAP = 3;

	private static Channel active = Channel.ALL;

	private ChatChannels() {}

	public static Channel active() { return active; }

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			Matcher m = NOW_IN.matcher(plain);
			if (m.find()) {
				Channel c = fromServerName(m.group(1));
				if (c != null) active = c;
			}
		});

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
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (visible()) draw(g, mc.font, s.width, s.height, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!visible() || event.button() != 0) return true;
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
		active = c;
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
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
