package com.sbrat.feature.chat;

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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Hold Ctrl and click a chat message to copy its text to the clipboard.
 *
 * How it works without a mixin: every incoming message gets its plain text stored on its style's
 * "insertion" field. When you Ctrl+click in the open chat, we ask vanilla's own clickable-text
 * finder which style is under the cursor and copy that style's stored text. It also keeps the last
 * messages so {@code /sbrat copy [n]} works even without clicking.
 */
public final class CopyChat {
	private static final int BUFFER = 100;
	private static final Deque<String> recent = new ArrayDeque<>();

	private CopyChat() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.isBlank()) return;
			recent.addLast(plain);
			while (recent.size() > BUFFER) recent.removeFirst();
		});

		// Tag each message with its plain text so a Ctrl+click can read it back.
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.copyOnClick || plain.isBlank()) return message;
			return Component.empty().withStyle(Style.EMPTY.withInsertion(plain)).append(message);
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!SkyToolsConfig.get().chat.copyOnClick || event.button() != 0 || !event.hasControlDown()) return true;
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

	/** Copies the nth-from-latest message (1 = most recent). Used by /sbrat copy. */
	public static void copyRecent(int n) {
		List<String> list = new ArrayList<>(recent);
		if (list.isEmpty()) {
			Notify.chat("No recent chat messages to copy.");
			return;
		}
		int index = list.size() - Math.max(1, n);
		if (index < 0) {
			Notify.chat("Only " + list.size() + " messages are remembered.");
			return;
		}
		String text = list.get(index);
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
		Notify.chat("Copied: " + (text.length() > 60 ? text.substring(0, 57) + "..." : text));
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
