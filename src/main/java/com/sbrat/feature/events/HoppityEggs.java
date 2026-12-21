package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.ParticlePath;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Hoppity's Hunt Egglocator: right-click it and it shoots a curved trail of green particles toward the nearest
 * egg. SB-Rat follows the curve to its end (see {@link ParticlePath}) and marks the guess with a box, a beam and a
 * line from your crosshair. The mark goes once you find an egg, get close, or after a minute.
 */
public final class HoppityEggs {
	private static final long CAPTURE_MS = 5000, SHOW_MS = 60_000;

	private static final ParticlePath trail = new ParticlePath(3);
	private static long usedAt;
	private static Vec3 guess;
	private static long guessAt;
	private static Object level;

	private HoppityEggs() {}

	static boolean on() {
		return SkyToolsConfig.get().misc.hoppityLocator && SkyblockState.inSkyblock();
	}

	public static void init() {
		UseItemCallback.EVENT.register((player, lvl, hand) -> {
			used(player);
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> {
			used(player);
			return InteractionResult.PASS;
		});
		ChatBus.onChat((message, plain) -> {
			if (plain.startsWith("HOPPITY'S HUNT You found")) clear();
		});
	}

	private static void used(Player player) {
		if (!on() || !SkyblockItems.skyblockId(player.getMainHandItem()).equals("EGGLOCATOR")) return;
		if (System.currentTimeMillis() - usedAt < CAPTURE_MS) return; // still reading the last trail
		trail.reset();
		usedAt = System.currentTimeMillis();
	}

	/** A happy-villager particle (one at a time, no spread) from the server. Called on the game thread. */
	public static void onParticle(double x, double y, double z, int count) {
		if (count != 1 || usedAt == 0 || System.currentTimeMillis() - usedAt > CAPTURE_MS || !on()) return;
		if (!trail.add(x, y, z)) return;
		double[] g = trail.guess();
		if (g == null) return;
		guess = new Vec3(g[0], g[1], g[2]);
		guessAt = System.currentTimeMillis();
	}

	private static void clear() {
		guess = null;
		usedAt = 0;
		trail.reset();
	}

	public static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			clear();
		}
		if (guess == null || mc.player == null) return;
		if (System.currentTimeMillis() - guessAt > SHOW_MS
				|| System.currentTimeMillis() - usedAt > 1500 && mc.player.position().distanceTo(guess) < 4) clear();
	}

	public static void render(Minecraft mc) {
		if (guess == null || !on() || mc.player == null) return;
		AABB box = new AABB(guess.subtract(0.5, 0.5, 0.5), guess.add(0.5, 0.5, 0.5));
		Waypoints.solid(box, 0x55FF55, true);
		Waypoints.beam(net.minecraft.core.BlockPos.containing(guess), 0x55FF55);
		Waypoints.text(mc, "Egg guess", guess.add(0, 1.2, 0), 0x55FF55);
		Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), guess, 0x55FF55, 2f);
	}
}
