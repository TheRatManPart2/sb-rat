package com.sbrat.feature.chat;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;


/**
 * Hold Ctrl and click a chat message to copy its text to the clipboard. Hold Alt and click one that names a player
 * to invite them to your party.
 *
 * How it works without a mixin: every incoming message (and every [SB-Rat] message, see {@link #own}) gets its plain text stored on its style's
 * "insertion" field. When you Ctrl+click in the open chat, we ask vanilla's own clickable-text
 * finder which style is under the cursor and copy that style's stored text.
 */
public final class CopyChat {
	private CopyChat() {}

	public static void init() {
		// Tag each message with its plain text so a Ctrl+click can read it back.
		ChatBus.modifyChat((message, plain) -> {
			SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
			if (!(c.copyOnClick || c.altClickParty) || plain.isBlank()) return message;
			return Component.empty().withStyle(Style.EMPTY.withInsertion(plain)).append(message);
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (event.button() != Keys.MOUSE_BUTTON_LEFT) return true;
				SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
				if (c.altClickParty && event.hasAltDown() && !event.hasControlDown()) return !partyFrom(mc, messageAt(mc, (int) event.x(), (int) event.y()));
				if (!c.copyOnClick || !event.hasControlDown()) return true;
				String text = messageAt(mc, (int) event.x(), (int) event.y());
				if (text == null) return true;
				mc.keyboardHandler.setClipboard(text);
				Notify.chat("Copied: " + (text.length() > 60 ? text.substring(0, 57) + "..." : text));
				return false; // handled; don't also fire links/commands
			});
		});
	}

	/** Alt+click: invite the player the clicked line is about. True if the click was used. */
	private static boolean partyFrom(Minecraft mc, String text) {
		if (text == null) return false;
		String name = ChatNames.playerIn(text);
		var connection = mc.getConnection();
		if (name == null) {
			Notify.chat(Component.literal("No player name in that message.").withStyle(ChatFormatting.GRAY));
			return true;
		}
		if (mc.player != null && name.equalsIgnoreCase(mc.player.getGameProfile().name())) {
			Notify.chat(Component.literal("That's you!").withStyle(ChatFormatting.GRAY));
			return true;
		}
		if (connection == null) return false;
		connection.sendCommand("party invite " + name);
		Notify.chat(Component.literal("Inviting " + name + " to your party...").withStyle(ChatFormatting.GRAY));
		return true;
	}

	/**
	 * The plain text of the chat line under (x, y) in the open chat, or null.
	 * Mirrors vanilla ChatScreen#mouseClicked exactly: the mouse coords go into the finder's
	 * constructor, and captureClickableText takes (finder, screenHeight, guiTicks, displayMode).
	 */
	private static String messageAt(Minecraft mc, int x, int y) {
		try {
			ChatComponent chat = mc.gui.hud.getChat();
			ActiveTextCollector.ClickableStyleFinder finder =
					new ActiveTextCollector.ClickableStyleFinder(mc.font, x, y).includeInsertions(true);
			int screenHeight = mc.getWindow().getGuiScaledHeight();
			int guiTicks = mc.gui.hud.getGuiTicks();
			chat.captureClickableText(finder, screenHeight, guiTicks, ChatComponent.DisplayMode.FOREGROUND);
			Style style = finder.result();
			return fromStyle(style);
		} catch (RuntimeException e) {
			return null; // never break a normal chat click
		}
	}

	/** Testable core: the text a Ctrl+click would copy, given the style the finder resolved. */
	public static String fromStyle(Style style) {
		if (style == null) return null;
		String insertion = style.getInsertion();
		return insertion == null || insertion.isBlank() ? null : insertion;
	}

	/**
	 * SB-Rat's own chat lines are added straight to the chat and never pass through ChatBus, so Notify tags them here.
	 * Buttons in the line keep working: only Ctrl+click copies.
	 */
	public static Component own(Component line) {
		if (!SkyToolsConfig.get().chat.copyOnClick) return line;
		return tag(line, Text.strip(line));
	}

	/** Testable core: the insertion we attach to a message. */
	public static Component tag(Component message, String plain) {
		return Component.empty().withStyle(Style.EMPTY.withInsertion(plain)).append(message);
	}
}
