package com.sbrat.core;

import com.sbrat.SkyTools;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * One place for every feature that reads, hides or edits incoming server messages.
 * Hypixel sends all chat (including player chat) as "game" messages; the action bar is
 * a game message with overlay=true.
 *
 * Order for each line: listeners see the original text, then filters decide whether to hide it,
 * then modifiers edit it.
 *
 * Fabric fires ALLOW_GAME (show or hide?) before MODIFY_GAME (edit) — so listeners and filters run in
 * ALLOW_GAME on the untouched message, and modifiers run in MODIFY_GAME. If a Fabric version ever calls
 * them the other way round, the same steps still happen once each, in the same order.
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

	/**
	 * ALLOW-first order: ALLOW_GAME just inspected and let a message through, so the MODIFY_GAME that follows
	 * on the same thread only edits it. (A flag, not the message itself, so other mods editing it in between
	 * can't make us inspect it twice.)
	 */
	private static boolean allowedJustNow;
	/** MODIFY-first order: what MODIFY_GAME decided, for the ALLOW_GAME that follows (matched by text). */
	private static Boolean decidedJustNow;
	private static String decidedOriginal = "";
	private static String decidedEdited = "";

	private ChatBus() {}

	public static void onChat(Listener l) { chatListeners.add(l); }
	public static void filter(Filter f) { chatFilters.add(f); }
	public static void modifyChat(Modifier m) { chatModifiers.add(m); }
	public static void onActionBar(Listener l) { actionBarListeners.add(l); }
	public static void modifyActionBar(Modifier m) { actionBarModifiers.add(m); }

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register(ChatBus::allow);
		ClientReceiveMessageEvents.MODIFY_GAME.register(ChatBus::modify);
	}

	private static boolean allow(Component message, boolean overlay) {
		if (decidedJustNow != null) {
			Boolean decided = decidedJustNow;
			decidedJustNow = null;
			String plain = Text.strip(message);
			if (plain.equals(decidedOriginal) || plain.equals(decidedEdited)) return decided;
		}
		boolean show = inspect(message, overlay);
		allowedJustNow = show;
		return show;
	}

	private static Component modify(Component message, boolean overlay) {
		if (allowedJustNow) {
			allowedJustNow = false;
			return edit(message, overlay);
		}
		// MODIFY_GAME came first: inspect here and tell ALLOW_GAME what we decided.
		boolean show = inspect(message, overlay);
		Component result = show ? edit(message, overlay) : message;
		decidedJustNow = show;
		decidedOriginal = Text.strip(message);
		decidedEdited = Text.strip(result);
		return result;
	}

	/**
	 * Runs listeners, then filters. False = hide the message. Never throws: a feature that fails on one line is
	 * logged and skipped, and every other feature still sees the line.
	 */
	private static boolean inspect(Component message, boolean overlay) {
		String plain = Text.strip(message);
		for (Listener l : overlay ? actionBarListeners : chatListeners) {
			try {
				l.onMessage(message, plain);
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("Error while handling a chat message", e);
			}
		}
		if (overlay) return true;
		for (Filter f : chatFilters) {
			try {
				if (f.hide(message, plain)) return false;
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("Error while filtering a chat message", e);
			}
		}
		return true;
	}

	/** Runs the modifiers. Never throws; a modifier that fails is skipped and the others still run. */
	private static Component edit(Component message, boolean overlay) {
		Component result = message;
		for (Modifier m : overlay ? actionBarModifiers : chatModifiers) {
			try {
				Component next = m.modify(result, Text.strip(result));
				if (next != null) result = next;
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("Error while editing a chat message", e);
			}
		}
		return result;
	}
}
