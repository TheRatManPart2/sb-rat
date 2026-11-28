package com.skytools.core;

import com.skytools.SkyTools;
import com.skytools.util.Text;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * One place for every feature that reads, hides or edits incoming server messages.
 * Hypixel sends all chat (including player chat) as "game" messages; the action bar is
 * a game message with overlay=true.
 *
 * Order for each chat line: listeners see the original text, then filters decide whether
 * to hide it, then modifiers edit it.
 */
public final class ChatBus {
	@FunctionalInterface public interface Listener { void onMessage(Component message, String plain); }
	@FunctionalInterface public interface Filter { boolean hide(Component message, String plain); }
	@FunctionalInterface public interface Modifier { Component modify(Component message, String plain); }

	private static final List<Listener> chatListeners = new ArrayList<>();
	private static final List<Filter> chatFilters = new ArrayList<>();
	private static final List<Modifier> chatModifiers = new ArrayList<>();
	private static final List<Listener> actionBarListeners = new ArrayList<>();
	private static final List<Modifier> actionBarModifiers = new ArrayList<>();

	/** The component instance we decided to hide; ALLOW_GAME receives the same instance. */
	private static Component pendingHide;

	private ChatBus() {}

	public static void onChat(Listener l) { chatListeners.add(l); }
	public static void filter(Filter f) { chatFilters.add(f); }
	public static void modifyChat(Modifier m) { chatModifiers.add(m); }
	public static void onActionBar(Listener l) { actionBarListeners.add(l); }
	public static void modifyActionBar(Modifier m) { actionBarModifiers.add(m); }

	public static void register() {
		ClientReceiveMessageEvents.MODIFY_GAME.register(ChatBus::process);
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (message == pendingHide) {
				pendingHide = null;
				return false;
			}
			return true;
		});
	}

	private static Component process(Component message, boolean overlay) {
		String plain = Text.strip(message);
		try {
			if (overlay) {
				for (Listener l : actionBarListeners) l.onMessage(message, plain);
				Component result = message;
				for (Modifier m : actionBarModifiers) result = m.modify(result, Text.strip(result));
				return result;
			}

			for (Listener l : chatListeners) l.onMessage(message, plain);
			for (Filter f : chatFilters) {
				if (f.hide(message, plain)) {
					pendingHide = message;
					return message;
				}
			}
			Component result = message;
			for (Modifier m : chatModifiers) result = m.modify(result, Text.strip(result));
			return result;
		} catch (RuntimeException e) {
			SkyTools.LOGGER.error("Error while handling a chat message", e);
			return message;
		}
	}
}
