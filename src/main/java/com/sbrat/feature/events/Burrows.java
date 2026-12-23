package com.sbrat.feature.events;

import com.sbrat.SkyTools;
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
 * Griffin burrows (Diana): a grass block giving off burrow particles gets a waypoint until you dig it, named after
 * its kind: enchanted hits for the start of a chain, crits for a mob, dripping lava for treasure, each along with
 * enchant particles. The server only sends them while you hold a spade. Right-clicking with a Diana spade (its Echo ability) draws a curved trail of dripping-lava
 * particles toward the next burrow; SB-Rat follows the curve to its end (see {@link ParticlePath}) and marks the guess.
 * Marks clean themselves up: when you dig the burrow, when its particles stop, when you change servers, or with time.
 */
public final class Burrows {
	public static final int MOB = 0, START = 1, LAVA = 2, ENCHANT = 3;
	private static final String[] NAMES = {"Mob burrow", "Start burrow", "Treasure burrow"};
	private static final int[] COLORS = {0xFF5555, 0x55FF55, 0xFFAA00};
	private static final long CAPTURE_MS = 5000;
	private static final long GUESS_MS = 180_000, FORGET_MS = 600_000, STRAY_MS = 30_000, SILENT_MS = 10_000, DUG_MS = 30_000;
	/** Further than this from where you used the spade is off the island: a bad fit, not a guess. */
	private static final double MAX_GUESS = 600;
	/** Burrows this close always send you their particles while you hold a spade, so silence means it's gone. */
	private static final double SURE_RANGE = 12;

	/** A grass block that gave off particles: how many of each kind, and when the last one came. */
	private static final class Spot {
		final int[] count = new int[4];
		int centered;
		long last;

		int kind() {
			int best = MOB;
			for (int k = START; k <= LAVA; k++) if (count[k] > count[best]) best = k;
			return best;
		}

		boolean burrow() { return isBurrow(count[kind()], count[ENCHANT], centered); }
	}

	private static final Map<BlockPos, Spot> seen = new LinkedHashMap<>();
	private static final Map<BlockPos, Long> dug = new HashMap<>(); // late particles must not bring a dug burrow back
	private static BlockPos clicked;
	private static final ParticlePath trail = new ParticlePath(3);
	private static Vec3 usedFrom;
	private static long usedAt, trailAt;
	private static Vec3 guess;
	private static BlockPos rawGuess; // where the trail ends, before it's put on the ground
	private static Vec3 lastGuess; // kept after the mark goes, to log how close it was
	private static long heldSince; // 0 while you aren't holding a spade
	private static int logged;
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
		if (!active()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		BlockPos pos = BlockPos.containing(x, y, z).below();
		boolean onGrass = mc.level.getBlockState(pos).is(Blocks.GRASS_BLOCK);
		// a burrow's particles come from the exact middle of its grass block; the spade's trail is dripping lava as well
		boolean centered = Math.abs(x - pos.getX() - 0.5) < 1e-3 && Math.abs(z - pos.getZ() - 0.5) < 1e-3;
		if (kind == LAVA && !(onGrass && centered)) {
			onTrail(mc, x, y, z);
			return;
		}
		if (!onGrass) return;
		if (dug.containsKey(pos)) return;
		Spot spot = seen.computeIfAbsent(pos.immutable(), q -> new Spot());
		spot.count[kind]++;
		if (centered && kind != ENCHANT) spot.centered++;
		spot.last = System.currentTimeMillis();
		if (seen.size() > 64) seen.remove(seen.keySet().iterator().next());
	}

	private static void onTrail(Minecraft mc, double x, double y, double z) {
		long now = System.currentTimeMillis();
		if (usedFrom == null || now - usedAt > CAPTURE_MS) return;
		// the trail starts at you: ignore stray particles before it has begun
		boolean atYou = usedFrom.distanceTo(new Vec3(x, y, z)) < 6;
		if (trail.isEmpty() && !atYou) return;
		if (!trail.add(x, y, z)) {
			// if it began with a stray one, begin again
			if (!atYou || trail.size() > 1 || trail.has(x, y, z)) return;
			trail.reset();
			trail.add(x, y, z);
		}
		trailAt = now;
		double[] g = trail.guess();
		if (g == null || Math.hypot(g[0] - usedFrom.x, g[2] - usedFrom.z) > MAX_GUESS) return;
		rawGuess = BlockPos.containing(g[0], g[1] - 0.5, g[2]);
		guess = lastGuess = Vec3.atCenterOf(ground(mc, rawGuess));
	}

	/** The grass block nearest to a guess (its own column first, then up to 2 blocks to the side), or the guess itself if there's none (or it isn't loaded). */
	private static BlockPos ground(Minecraft mc, BlockPos pos) {
		if (!mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return pos;
		for (int side = 0; side <= 2; side++) {
			BlockPos best = null;
			for (BlockPos p : BlockPos.betweenClosed(pos.offset(-side, -5, -side), pos.offset(side, 5, side))) {
				if (mc.level.getBlockState(p).is(Blocks.GRASS_BLOCK) && (best == null || p.distSqr(pos) < best.distSqr(pos))) best = p.immutable();
			}
			if (best != null) return best;
		}
		return pos;
	}

	/**
	 * Whether a block has had enough particles to be a burrow: its kind's and enchant ones, or plenty of its kind's
	 * from exactly the middle. Public for the self-test.
	 */
	public static boolean isBurrow(int ofKind, int enchant, int centered) {
		return ofKind >= 5 && enchant >= 5 || centered >= 10;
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
			logMiss(pos);
		}
		clicked = null;
		// digging another chain's burrow on the way doesn't make the guess wrong
		if (guess == null || horizontal(guess, pos == null ? me : Vec3.atCenterOf(pos)) < 25) clearGuess();
	}

	/** Notes in the log how far off the guess was, with the trail if it missed, so a bad guess can be looked into. */
	private static void logMiss(BlockPos pos) {
		if (lastGuess == null || logged >= 20) return;
		double off = horizontal(lastGuess, Vec3.atCenterOf(pos));
		if (off > 60) return; // most likely another burrow
		logged++;
		SkyTools.LOGGER.info("Diana guess was {} blocks off (dug {}, {} trail particles){}", Math.round(off * 10) / 10.0,
				pos.toShortString(), trail.size(), off > 2 ? ": " + trail : "");
		lastGuess = null;
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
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
		rawGuess = null;
		lastGuess = null;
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
		if (!active() || !isSpade(SkyblockItems.skyblockId(mc.player.getMainHandItem()))) heldSince = 0;
		else if (heldSince == 0) heldSince = now;
		long held = heldSince == 0 ? 0 : now - heldSince;
		seen.entrySet().removeIf(e -> expired(e.getValue().burrow(), now - e.getValue().last, held, Vec3.atCenterOf(e.getKey()).distanceTo(me)));
		// the ground there may only have loaded now that you're closer
		if (guess != null && rawGuess != null && now - trailAt > 1500) guess = lastGuess = Vec3.atCenterOf(ground(mc, rawGuess));
		// the guess goes once it's old, you're there or the real burrow shows up; not while the trail is still being
		// read, or a burrow right next to you would flicker
		if (guess != null && now - trailAt > 1500
				&& (now - trailAt > GUESS_MS || horizontal(me, guess) < 4 || burrowNear(guess))) guess = null;
	}

	/**
	 * Whether a block that last gave off particles `silent` ms ago should be forgotten, when you've been holding a
	 * spade for `held` ms (burrows are silent without one). Public for the self-test.
	 */
	public static boolean expired(boolean burrow, long silent, long held, double distance) {
		if (!burrow) return silent > STRAY_MS;
		return silent > FORGET_MS || distance < SURE_RANGE && Math.min(silent, held) > SILENT_MS;
	}

	private static boolean burrowNear(Vec3 p) {
		return seen.entrySet().stream().anyMatch(e -> e.getValue().burrow() && Vec3.atCenterOf(e.getKey()).distanceTo(p) < 5);
	}

	public static void render(Minecraft mc) {
		if (!active() || mc.player == null) return;
		for (Map.Entry<BlockPos, Spot> e : seen.entrySet()) {
			if (!e.getValue().burrow()) continue;
			int kind = e.getValue().kind();
			Waypoints.solid(new AABB(e.getKey()), COLORS[kind], true);
			Waypoints.text(mc, NAMES[kind], Vec3.atCenterOf(e.getKey()).add(0, 1, 0), COLORS[kind]);
		}
		if (guess != null) {
			Waypoints.outline(new AABB(guess.x - 1, guess.y - 1, guess.z - 1, guess.x + 1, guess.y + 1, guess.z + 1), 0xFF55FF, true);
			Waypoints.beam(BlockPos.containing(guess), 0xFF55FF);
			Waypoints.text(mc, "Next burrow (guess) " + Math.round(mc.player.position().distanceTo(guess)) + "m", guess.add(0, 1.5, 0), 0xFF55FF);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), guess, 0xFF55FF, 1.5f);
		}
	}
}
