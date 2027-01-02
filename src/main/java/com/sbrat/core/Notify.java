package com.sbrat.core;

import com.sbrat.feature.chat.CopyChat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Chat messages, titles and sounds shown to the local player only. */
public final class Notify {
	private Notify() {}

	public static MutableComponent prefix() {
		return Component.literal("[SB-Rat] ").withStyle(ChatFormatting.AQUA);
	}

	/** Adds a client-side message to chat (never sent to the server). Call on the main thread. */
	public static void chat(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null || mc.gui.hud == null) return;
		mc.gui.hud.getChat().addClientSystemMessage(CopyChat.own(prefix().append(message)));
	}

	public static void chat(String message) {
		chat(Component.literal(message).withStyle(ChatFormatting.GRAY));
	}

	/** Same as {@link #chat(Component)} but safe to call from a background thread. */
	public static void chatLater(Component message) {
		Minecraft.getInstance().execute(() -> chat(message));
	}

	/** Shows a short line above the hotbar (the action bar). Call on the main thread. */
	public static void actionBar(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null || mc.gui.hud == null) return;
		mc.gui.hud.setOverlayMessage(message, false);
	}

	public static void title(Component title, Component subtitle, int stayTicks) {
		title(title, subtitle, 5, stayTicks);
	}

	public static void title(Component title, Component subtitle, int fadeInTicks, int stayTicks) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui == null || mc.gui.hud == null) return;
		mc.gui.hud.setTimes(fadeInTicks, stayTicks, 10);
		mc.gui.hud.setTitle(title);
		mc.gui.hud.setSubtitle(subtitle == null ? Component.empty() : subtitle);
	}

	public static void title(String title, int stayTicks) {
		title(Component.literal(title), null, stayTicks);
	}

	public static void ping() {
		sound(SoundEvents.NOTE_BLOCK_PLING, 2.0f);
	}

	public static void sound(Holder<SoundEvent> sound, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
	}

	public static void sound(SoundEvent sound, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
	}
}
