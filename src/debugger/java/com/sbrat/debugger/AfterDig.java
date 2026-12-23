package com.sbrat.debugger;

import com.sbrat.util.Locraw;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Notes every entity that appears near you around a burrow dig, with all the data the server sent for it, to find
 * out how Hypixel draws the arrow it shows then. (Particles, titles and chat are always recorded.)
 */
final class AfterDig {
	private static final long BEFORE_MS = 1500, AFTER_MS = 8000;
	private static final int NEAR = 40, LINES_EACH = 12;

	private static final class Seen {
		final long since;
		String last = "";
		int lines;

		Seen(long since) {
			this.since = since;
		}
	}

	private static final Map<Integer, Seen> seen = new HashMap<>();
	private static Object level;
	private static long dugAt;
	private static int ticks;

	private AfterDig() {}

	static void start() {
		dugAt = System.currentTimeMillis();
	}

	static void tick(Minecraft mc, long now) {
		if (mc.level != level) {
			level = mc.level;
			seen.clear();
			dugAt = 0;
		}
		if (mc.level == null || mc.player == null || !Locraw.mode().equalsIgnoreCase("hub")) return;
		boolean watching = dugAt != 0 && now - dugAt < AFTER_MS;
		// what's already around must be known before a dig, to tell what's new
		boolean write = watching && ++ticks % 4 == 0;
		Map<Integer, Boolean> here = new HashMap<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Player || e.distanceTo(mc.player) > NEAR) continue;
			here.put(e.getId(), true);
			Seen s = seen.computeIfAbsent(e.getId(), id -> new Seen(now));
			if (!write || s.since < dugAt - BEFORE_MS || s.lines >= LINES_EACH) continue;
			String text = Values.entity(e) + " #" + e.getId() + " at " + Values.vec(e.position())
					+ " rotation " + Math.round(e.getYRot()) + " " + Math.round(e.getXRot()) + Values.details(e);
			if (text.equals(s.last)) continue;
			s.last = text;
			s.lines++;
			Recorder.event("after dig", Privacy.clean(text, Recorder.ownName()));
		}
		seen.keySet().removeIf(id -> !here.containsKey(id));
	}
}
