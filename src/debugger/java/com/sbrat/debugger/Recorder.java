package com.sbrat.debugger;

import com.sbrat.compat.Compat;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;

/**
 * The last few minutes of what happened, kept in memory only. Nothing is written until you save a report. All of it
 * runs on the game thread.
 */
public final class Recorder {
	public record Event(long time, String kind, String text) {}
	public record Particle(long time, String type, int count, double x, double y, double z) {}
	public record Sound(long time, String name, float pitch, float volume) {}

	/** Separate limits, so a burst of particles can't push the chat out. */
	static final Ring<Event> events = new Ring<>(6000);
	static final Ring<Event> actionBar = new Ring<>(600);
	static final Ring<Event> menus = new Ring<>(20);
	static final Ring<Particle> particles = new Ring<>(20000);
	static final Ring<Sound> sounds = new Ring<>(3000);

	private static String lastBar = "", lastText = "";
	private static long lastTextAt;

	private Recorder() {}

	static String ownName() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? null : mc.player.getGameProfile().name();
	}

	/** Adds a line to the timeline. The same line again within a second is skipped (holding a mouse button). */
	static void event(String kind, String text) {
		long now = System.currentTimeMillis();
		if (text.equals(lastText) && now - lastTextAt < 1000) return;
		lastText = text;
		lastTextAt = now;
		events.add(new Event(now, kind, text));
	}

	static void chat(String plain) {
		if (!plain.isBlank()) events.add(new Event(System.currentTimeMillis(), "chat", Privacy.chat(plain, ownName())));
	}

	static void bar(String plain) {
		if (plain.equals(lastBar)) return;
		lastBar = plain;
		actionBar.add(new Event(System.currentTimeMillis(), "bar", Privacy.clean(plain, ownName())));
	}

	/** Called from the particle mixin, on the game thread. */
	public static void particle(Compat.Particle p) {
		var id = BuiltInRegistries.PARTICLE_TYPE.getKey(p.type());
		particles.add(new Particle(System.currentTimeMillis(), id == null ? "unknown" : id.getPath(), p.count(), p.x(), p.y(), p.z()));
	}

	/** Called from the sound mixin, on the game thread. */
	public static void sound(SoundEvent sound, float pitch, float volume) {
		sounds.add(new Sound(System.currentTimeMillis(), sound.location().getPath(), pitch, volume));
	}

	/** Called from the title mixin, on the game thread. */
	public static void title(String which, Component text) {
		String plain = Text.strip(text);
		if (!plain.isBlank()) event(which, Privacy.clean(plain, ownName()));
	}

	static void clear() {
		events.clear();
		actionBar.clear();
		menus.clear();
		particles.clear();
		sounds.clear();
		lastBar = "";
		lastText = "";
	}
}
