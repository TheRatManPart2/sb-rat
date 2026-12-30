package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Wishing Compass: each use shoots a trail of green particles toward a place. Use it twice from spots at
 * least 8 blocks apart and SB-Rat works out where the two trails cross, and marks it.
 */
public final class WishingCompass {
	private static final long CAPTURE_MS = 1500;

	private static final List<Vec3> trail = new ArrayList<>();
	private static long capturingSince;
	private static long warnedAt;
	private static Vec3[] first; // {point, direction}
	private static Vec3 target;
	private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

	private WishingCompass() {}

	public static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			used(player);
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			used(player);
			return InteractionResult.PASS;
		});
		ChatBus.onChat((message, plain) -> {
			if (plain.equals("The Wishing Compass can't seem to locate anything!")) reset();
		});
	}

	static boolean active() {
		return SkyToolsConfig.get().mining.wishingCompass && Locraw.mode().equalsIgnoreCase("crystal_hollows");
	}

	private static void used(Player player) {
		if (!active() || !SkyblockItems.skyblockId(player.getMainHandItem()).equals("WISHING_COMPASS")) return;
		if (System.currentTimeMillis() - capturingSince < CAPTURE_MS) return; // still reading the last trail
		if (first != null && player.position().distanceTo(first[0]) < 8) {
			boolean again = System.currentTimeMillis() - warnedAt < CAPTURE_MS; // one click can count as two uses, and holding as many
			warnedAt = System.currentTimeMillis();
			if (again) return;
			Notify.chat(Component.literal("Wishing compass: move at least 8 blocks away before the second use.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		trail.clear();
		capturingSince = System.currentTimeMillis();
	}

	/** Called for every particle the server sends (on the game thread). */
	public static void onParticle(boolean happyVillager, double x, double y, double z) {
		if (!happyVillager || capturingSince == 0 || System.currentTimeMillis() - capturingSince > CAPTURE_MS || !active()) return;
		Vec3 p = new Vec3(x, y, z);
		if (!trail.isEmpty() && trail.getLast().distanceTo(p) > 3) return; // not part of this trail
		trail.add(p);
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) { // another lobby has its structures somewhere else
			lastLevel = mc.level;
			reset();
			target = null;
		}
		if (capturingSince == 0 || System.currentTimeMillis() - capturingSince <= CAPTURE_MS) return;
		capturingSince = 0;
		if (trail.size() < 4) return;
		Vec3 start = trail.getFirst();
		Vec3 dir = trail.getLast().subtract(start).normalize();
		if (first == null) {
			first = new Vec3[]{start, dir};
			Notify.chat(Component.literal("Wishing compass: got the first direction. Move 8+ blocks sideways and use it again.").withStyle(ChatFormatting.AQUA));
			return;
		}
		Vec3 hit = crossing(first[0], first[1], start, dir);
		first = null;
		if (hit == null) {
			Notify.chat(Component.literal("Wishing compass: those two trails are almost parallel. Try again from further to the side.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		target = hit;
		Notify.chat(Component.literal("Wishing compass points to ").withStyle(ChatFormatting.AQUA)
				.append(Component.literal((int) hit.x + ", " + (int) hit.y + ", " + (int) hit.z).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
	}

	/**
	 * The point halfway between two lines where they pass closest (each given as a point and a direction), or
	 * null if they're nearly parallel. Public for the self-test.
	 */
	public static Vec3 crossing(Vec3 p1, Vec3 d1, Vec3 p2, Vec3 d2) {
		Vec3 w = p1.subtract(p2);
		double a = d1.dot(d1), b = d1.dot(d2), c = d2.dot(d2), d = d1.dot(w), e = d2.dot(w);
		double den = a * c - b * b;
		if (Math.abs(den) < 1e-4) return null;
		double s = (b * e - c * d) / den, t = (a * e - b * d) / den;
		Vec3 q1 = p1.add(d1.scale(s)), q2 = p2.add(d2.scale(t));
		return q1.add(q2).scale(0.5);
	}

	private static void reset() {
		trail.clear();
		capturingSince = 0;
		first = null;
	}

	public static void render(Minecraft mc) {
		if (target == null || !active() || mc.player == null) return;
		if (mc.player.position().distanceTo(target) < 6) {
			target = null;
			return;
		}
		Waypoints.solid(new AABB(target.subtract(1, 1, 1), target.add(1, 1, 1)), 0x55FF55, true);
		Waypoints.text(mc, "Wishing compass", target.add(0, 1.5, 0), 0x55FF55);
		Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), target, 0x55FF55, 2f);
	}
}
