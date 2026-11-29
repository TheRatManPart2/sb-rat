package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Griffin burrows (Diana): a grass block giving off crit and enchant particles is a burrow; it gets a waypoint
 * until you dig it.
 */
public final class Burrows {
	private static final Map<BlockPos, int[]> seen = new LinkedHashMap<>(); // {crit, enchant}

	private Burrows() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return;
			if (plain.contains("Griffin Burrow") || plain.contains("Griffin burrow")) dugNearest();
		});
	}

	static boolean active() {
		return SkyToolsConfig.get().misc.burrowWaypoints && Locraw.mode().equalsIgnoreCase("hub");
	}

	/** Called for every particle (on the game thread): kind 1 = crit, 2 = enchant. */
	public static void onParticle(int kind, double x, double y, double z) {
		if (kind == 0 || !active()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		BlockPos pos = BlockPos.containing(x, y, z).below();
		if (!mc.level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return;
		int[] c = seen.computeIfAbsent(pos.immutable(), p -> new int[2]);
		c[kind - 1]++;
		if (seen.size() > 64) seen.remove(seen.keySet().iterator().next());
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
				.filter(p -> Vec3.atCenterOf(p).distanceTo(me) < 8).ifPresent(seen::remove);
	}

	public static void render(Minecraft mc) {
		if (!active() || mc.player == null) return;
		for (Map.Entry<BlockPos, int[]> e : seen.entrySet()) {
			if (!isBurrow(e.getValue()[0], e.getValue()[1])) continue;
			Waypoints.solid(new AABB(e.getKey()), 0xFFAA00, true);
			Waypoints.text(mc, "Burrow", Vec3.atCenterOf(e.getKey()).add(0, 1, 0), 0xFFAA00);
		}
	}
}
