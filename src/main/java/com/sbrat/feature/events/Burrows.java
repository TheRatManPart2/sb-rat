package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.ParticlePath;
import com.sbrat.util.SkyblockItems;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Griffin burrows (Diana): a grass block giving off crit and enchant particles is a burrow and gets a waypoint
 * until you dig it. Right-clicking with a Diana spade (its Echo ability) draws a curved trail of dripping-lava
 * particles toward the next burrow; SB-Rat follows the curve to its end (see {@link ParticlePath}) and marks the guess.
 * Marks clean themselves up: when you dig the burrow, when its particles stop, when you change servers, or with time.
 */
public final class Burrows {
	public static final int CRIT = 1, ENCHANT = 2, ECHO = 3;
	private static final long CAPTURE_MS = 5000;
	private static final long GUESS_MS = 180_000, FORGET_MS = 600_000, STRAY_MS = 30_000, SILENT_MS = 10_000, DUG_MS = 30_000;
	/** Burrows this close always send you their particles, so silence means it's gone. */
	private static final double SURE_RANGE = 12;

	/** A grass block that gave off particles: how many of each kind, and when the last one came. */
	private static final class Spot {
		int crit, enchant;
		long last;

		boolean burrow() { return isBurrow(crit, enchant); }
	}

	private static final Map<BlockPos, Spot> seen = new LinkedHashMap<>();
	private static final Map<BlockPos, Long> dug = new HashMap<>(); // late particles must not bring a dug burrow back
	private static BlockPos clicked;
	private static final ParticlePath trail = new ParticlePath(3);
	private static Vec3 usedFrom;
	private static long usedAt, trailAt;
	private static Vec3 guess;
	private static Object level;

	private Burrows() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return;
			if (plain.contains("cleared your griffin burrows")) clear();
			else if (plain.contains("Griffin Burrow") || plain.contains("Griffin burrow")) dugOne();
		});
		UseItemCallback.EVENT.register((player, lvl, hand) -> {
			used(player);
			return InteractionResult.PASS;
		});
		// a shovel used on grass never gets as far as the item callback
		UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> {
			used(player);
			clicked = hit.getBlockPos().immutable();
			return InteractionResult.PASS;
		});
		AttackBlockCallback.EVENT.register((player, lvl, hand, pos, side) -> {
			clicked = pos.immutable();
			return InteractionResult.PASS;
		});
	}

	/** Whether a SkyBlock id is one of the spades with the Echo ability. Public for the self-test. */
	public static boolean isSpade(String id) {
		return id.equals("ANCESTRAL_SPADE") || id.equals("ARCHAIC_SPADE") || id.equals("DEIFIC_SPADE");
	}

	private static void used(Player player) {
		if (!active() || !isSpade(SkyblockItems.skyblockId(player.getMainHandItem()))) return;
		long now = System.currentTimeMillis();
		// one click can fire both callbacks, and clicks during the cooldown must not cut off a trail being drawn
		if (now - usedAt < 900 || now - trailAt < 500) return;
		trail.reset();
		usedAt = now;
		usedFrom = player.getEyePosition();
	}

	static boolean active() {
		return SkyToolsConfig.get().misc.burrowWaypoints && Locraw.mode().equalsIgnoreCase("hub");
	}

	/** Called for every relevant particle (on the game thread). */
	public static void onParticle(int kind, double x, double y, double z) {
		if (kind == 0 || !active()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		BlockPos pos = BlockPos.containing(x, y, z).below();
		boolean onGrass = mc.level.getBlockState(pos).is(Blocks.GRASS_BLOCK);
		if (kind == ECHO) {
			// treasure burrows drip lava too, always from the exact middle of their grass block
			boolean burrowDrip = onGrass && Math.abs(x - pos.getX() - 0.5) < 1e-3 && Math.abs(z - pos.getZ() - 0.5) < 1e-3;
			if (!burrowDrip) onTrail(mc, x, y, z);
			return;
		}
		if (!onGrass) return;
		if (dug.containsKey(pos)) return;
		Spot spot = seen.computeIfAbsent(pos.immutable(), q -> new Spot());
		if (kind == CRIT) spot.crit++;
		else spot.enchant++;
		spot.last = System.currentTimeMillis();
		if (seen.size() > 64) seen.remove(seen.keySet().iterator().next());
	}

	private static void onTrail(Minecraft mc, double x, double y, double z) {
		long now = System.currentTimeMillis();
		if (usedFrom == null || now - usedAt > CAPTURE_MS) return;
		// the trail starts at you: ignore stray particles before it has begun
		if (trail.isEmpty() && usedFrom.distanceTo(new Vec3(x, y, z)) > 6) return;
		if (!trail.add(x, y, z)) return;
		trailAt = now;
		double[] g = trail.guess();
		if (g != null) guess = Vec3.atCenterOf(ground(mc, BlockPos.containing(g[0], g[1] - 0.5, g[2])));
	}

	/** The grass block nearest above or below a guess, or the guess itself if there's none (or it isn't loaded). */
	private static BlockPos ground(Minecraft mc, BlockPos pos) {
		if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return pos;
		for (int d = 0; d <= 4; d++) {
			if (mc.level.getBlockState(pos.below(d)).is(Blocks.GRASS_BLOCK)) return pos.below(d);
			if (mc.level.getBlockState(pos.above(d)).is(Blocks.GRASS_BLOCK)) return pos.above(d);
		}
		return pos;
	}

	/** Whether a block has had enough of both particles to be a burrow. Public for the self-test. */
	public static boolean isBurrow(int crit, int enchant) {
		return crit >= 5 && enchant >= 5;
	}

	/** You dug a burrow: forget the one you clicked, or else the closest one to you. */
	private static void dugOne() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 me = mc.player.position();
		BlockPos pos = clicked != null && seen.containsKey(clicked) && seen.get(clicked).burrow() ? clicked
				: seen.entrySet().stream().filter(e -> e.getValue().burrow()).map(Map.Entry::getKey)
						.filter(p -> Vec3.atCenterOf(p).distanceTo(me) < 8)
						.min(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(me))).orElse(clicked);
		if (pos != null) {
			seen.remove(pos);
			dug.put(pos, System.currentTimeMillis());
		}
		clicked = null;
		clearGuess();
	}

	/** Forgets every burrow and the guess. */
	public static void clear() {
		seen.clear();
		dug.clear();
		clicked = null;
		clearGuess();
	}

	private static void clearGuess() {
		guess = null;
		usedFrom = null;
		usedAt = 0;
		trailAt = 0;
		trail.reset();
	}

	public static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			clear();
		}
		if (mc.player == null) return;
		long now = System.currentTimeMillis();
		Vec3 me = mc.player.position();
		dug.values().removeIf(at -> now - at > DUG_MS);
		seen.entrySet().removeIf(e -> expired(e.getValue().burrow(), now - e.getValue().last, Vec3.atCenterOf(e.getKey()).distanceTo(me)));
		// the guess goes once it's old, you're there or the real burrow shows up; not while the trail is still being
		// read, or a burrow right next to you would flicker
		if (guess != null && now - trailAt > 1500
				&& (now - trailAt > GUESS_MS || me.distanceTo(guess) < 4 || burrowNear(guess))) guess = null;
	}

	/** Whether a block that last gave off particles `silent` ms ago should be forgotten. Public for the self-test. */
	public static boolean expired(boolean burrow, long silent, double distance) {
		if (!burrow) return silent > STRAY_MS;
		return silent > FORGET_MS || distance < SURE_RANGE && silent > SILENT_MS;
	}

	private static boolean burrowNear(Vec3 p) {
		return seen.entrySet().stream().anyMatch(e -> e.getValue().burrow() && Vec3.atCenterOf(e.getKey()).distanceTo(p) < 5);
	}

	public static void render(Minecraft mc) {
		if (!active() || mc.player == null) return;
		for (Map.Entry<BlockPos, Spot> e : seen.entrySet()) {
			if (!e.getValue().burrow()) continue;
			Waypoints.solid(new AABB(e.getKey()), 0xFFAA00, true);
			Waypoints.text(mc, "Burrow", Vec3.atCenterOf(e.getKey()).add(0, 1, 0), 0xFFAA00);
		}
		if (guess != null) {
			Waypoints.outline(new AABB(guess.x - 1, guess.y - 1, guess.z - 1, guess.x + 1, guess.y + 1, guess.z + 1), 0xFF55FF, true);
			Waypoints.beam(BlockPos.containing(guess), 0xFF55FF);
			Waypoints.text(mc, "Next burrow (guess)", guess.add(0, 1.5, 0), 0xFF55FF);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), guess, 0xFF55FF, 1.5f);
		}
	}
}
