package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Griffin burrows (Diana): a grass block giving off crit and enchant particles is a burrow and gets a waypoint
 * until you dig it. After digging one, the dust trail it leaves points toward the next; using the Ancestral
 * Spade's echo draws a second line — where the two cross is marked as the guess for the next burrow.
 */
public final class Burrows {
	public static final int CRIT = 1, ENCHANT = 2, DUST = 3, ECHO = 4;
	private static final Map<BlockPos, int[]> seen = new LinkedHashMap<>(); // {crit, enchant}
	private static Vec3 lastDug;
	private static long lastDugAt, echoAt;
	private static final List<Vec3> dust = new ArrayList<>();
	private static final List<Vec3> echo = new ArrayList<>();
	private static Vec3 guess;

	private Burrows() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return;
			if (plain.contains("Griffin Burrow") || plain.contains("Griffin burrow")) dugNearest();
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (active() && SkyblockItems.skyblockId(player.getMainHandItem()).equals("ANCESTRAL_SPADE")) {
				echoAt = System.currentTimeMillis();
				echo.clear();
			}
			return InteractionResult.PASS;
		});
	}

	static boolean active() {
		return SkyToolsConfig.get().misc.burrowWaypoints && Locraw.mode().equalsIgnoreCase("hub");
	}

	/** Called for every relevant particle (on the game thread). */
	public static void onParticle(int kind, double x, double y, double z) {
		if (kind == 0 || !active()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		long now = System.currentTimeMillis();
		Vec3 p = new Vec3(x, y, z);
		if (kind == DUST) {
			if (lastDug != null && now - lastDugAt < 10_000 && horizontal(p, lastDug) < 40) {
				dust.add(p);
				updateGuess(mc);
			}
			return;
		}
		if (kind == ECHO) {
			if (now - echoAt < 10_000) {
				echo.add(p);
				if (echo.size() > 2) echo.removeFirst();
				updateGuess(mc);
			}
			return;
		}
		BlockPos pos = BlockPos.containing(x, y, z).below();
		if (!mc.level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return;
		int[] c = seen.computeIfAbsent(pos.immutable(), q -> new int[2]);
		c[kind - 1]++;
		if (seen.size() > 64) seen.remove(seen.keySet().iterator().next());
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		return Math.hypot(a.x - b.x, a.z - b.z);
	}

	private static void updateGuess(Minecraft mc) {
		if (dust.size() < 2 || echo.size() < 2 || lastDug == null) return;
		Vec3 d1 = dust.getLast().subtract(dust.getFirst());
		Vec3 d2 = echo.get(1).subtract(echo.get(0));
		double[] hit = intersect(lastDug.x, lastDug.z, d1.x, d1.z, echo.get(0).x, echo.get(0).z, d2.x, d2.z);
		if (hit == null) return;
		int y = mc.level.getChunkSource().hasChunk((int) Math.floor(hit[0]) >> 4, (int) Math.floor(hit[1]) >> 4)
				? mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, (int) Math.floor(hit[0]), (int) Math.floor(hit[1])) : (int) lastDug.y;
		guess = new Vec3(hit[0], y, hit[1]);
	}

	/** Where two lines cross on the ground (point + direction each), or null if they're parallel. Public for the self-test. */
	public static double[] intersect(double px, double pz, double dx, double dz, double qx, double qz, double ex, double ez) {
		double den = dx * ez - dz * ex;
		if (Math.abs(den) < 1e-6) return null;
		double t = ((qx - px) * ez - (qz - pz) * ex) / den;
		return new double[]{px + t * dx, pz + t * dz};
	}

	/** Whether a block has had enough of both particles to be a burrow. Public for the self-test. */
	public static boolean isBurrow(int crit, int enchant) {
		return crit >= 5 && enchant >= 5;
	}

	private static void dugNearest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 me = mc.player.position();
		seen.keySet().stream().min(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(me)))
				.filter(p -> Vec3.atCenterOf(p).distanceTo(me) < 8).ifPresent(p -> {
					seen.remove(p);
					lastDug = Vec3.atCenterOf(p);
				});
		if (lastDug == null) lastDug = me;
		lastDugAt = System.currentTimeMillis();
		dust.clear();
		guess = null;
	}

	public static void render(Minecraft mc) {
		if (!active() || mc.player == null) return;
		for (Map.Entry<BlockPos, int[]> e : seen.entrySet()) {
			if (!isBurrow(e.getValue()[0], e.getValue()[1])) continue;
			Waypoints.solid(new AABB(e.getKey()), 0xFFAA00, true);
			Waypoints.text(mc, "Burrow", Vec3.atCenterOf(e.getKey()).add(0, 1, 0), 0xFFAA00);
		}
		if (guess != null) {
			if (mc.player.position().distanceTo(guess) < 4) {
				guess = null;
				return;
			}
			Waypoints.outline(new AABB(guess.x - 1, guess.y - 1, guess.z - 1, guess.x + 1, guess.y + 1, guess.z + 1), 0xFF55FF, true);
			Waypoints.text(mc, "Next burrow (guess)", guess.add(0, 1.5, 0), 0xFF55FF);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), guess, 0xFF55FF, 1.5f);
		}
	}
}
