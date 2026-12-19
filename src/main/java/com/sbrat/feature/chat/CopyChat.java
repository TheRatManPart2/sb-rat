package com.sbrat.feature.chat;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;


/**
 * Hold Ctrl and click a chat message to copy its text to the clipboard.
 *
 * How it works without a mixin: every incoming message gets its plain text stored on its style's
 * "insertion" field. When you Ctrl+click in the open chat, we ask vanilla's own clickable-text
 * finder which style is under the cursor and copy that style's stored text.
 */
public final class CopyChat {
	private CopyChat() {}

	public static void init() {
		// Tag each message with its plain text so a Ctrl+click can read it back.
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.copyOnClick || plain.isBlank()) return message;
			return Component.empty().withStyle(Style.EMPTY.withInsertion(plain)).append(message);
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!SkyToolsConfig.get().chat.copyOnClick || event.button() != InputConstants.MOUSE_BUTTON_LEFT || !event.hasControlDown()) return true;
				String text = messageAt(mc, (int) event.x(), (int) event.y());
				if (text == null) return true;
				mc.keyboardHandler.setClipboard(text);
				Notify.chat("Copied: " + (text.length() > 60 ? text.substring(0, 57) + "..." : text));
				return false; // handled; don't also fire links/commands
			});
		});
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

	/** Testable core: the insertion we attach to a message. */
	public static Component tag(Component message, String plain) {
		return Component.empty().withStyle(Style.EMPTY.withInsertion(plain)).append(message);
	}
}
