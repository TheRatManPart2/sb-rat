package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Ender node ESP for The End. Hypixel marks an Ender Node by spraying portal and witch particles a quarter block
 * off each open face of the block, so we count both kinds per face. Once every open face has had enough of each,
 * the block is a node and gets a box through walls; it fades a few seconds after the particles stop (mined, or
 * moved away). Same idea as Skyblocker's ender node helper.
 */
public final class EnderNodes {
	/** Particles of each kind per open face before a block counts as a node. */
	static final int NEEDED = 5;
	/** How long a box stays after the last time the node was confirmed. */
	private static final long SHOW_MS = 5000;
	/**
	 * The server only sends particles within about 32 blocks, so past this a node's particles "stop" just because
	 * you walked away. A node confirmed earlier stays boxed out there (up to the ESP range) for {@link #FAR_SHOW_MS}.
	 */
	static final double PARTICLE_RANGE = 28;
	private static final long FAR_SHOW_MS = 120_000;

	private static final class Node {
		final int[] portal = new int[6];
		final int[] witch = new int[6];
		final long seen = System.currentTimeMillis();
		long confirmed;
	}

	private static final Map<BlockPos, Node> nodes = new HashMap<>();
	private static ClientLevel lastLevel;

	private EnderNodes() {}

	private static boolean active() {
		return SkyToolsConfig.get().end.enderNodeEsp && SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("combat_3");
	}

	/** The block and face a particle a quarter block off a face belongs to, or null. Public for the self-test. */
	public static Map.Entry<BlockPos, Direction> faceOf(double x, double y, double z) {
		double fx = frac(x), fy = frac(y), fz = frac(z);
		if (fy == 0.25) return Map.entry(BlockPos.containing(x, y - 1, z), Direction.UP);
		if (fy == 0.75) return Map.entry(BlockPos.containing(x, y + 1, z), Direction.DOWN);
		if (fx == 0.25) return Map.entry(BlockPos.containing(x - 1, y, z), Direction.EAST);
		if (fx == 0.75) return Map.entry(BlockPos.containing(x + 1, y, z), Direction.WEST);
		if (fz == 0.25) return Map.entry(BlockPos.containing(x, y, z - 1), Direction.SOUTH);
		if (fz == 0.75) return Map.entry(BlockPos.containing(x, y, z + 1), Direction.NORTH);
		return null;
	}

	private static double frac(double v) {
		return v - Math.floor(v);
	}

	/** A portal or witch particle from the server (game thread, from ParticleMixin). */
	public static void onParticle(boolean portal, double x, double y, double z) {
		if (!active()) return;
		Map.Entry<BlockPos, Direction> f = faceOf(x, y, z);
		if (f == null) return;
		if (nodes.size() > 512 && !nodes.containsKey(f.getKey())) return;
		Node n = nodes.computeIfAbsent(f.getKey(), p -> new Node());
		int i = f.getValue().ordinal();
		if (portal) n.portal[i]++;
		else n.witch[i]++;
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel || !active()) {
			lastLevel = mc.level;
			nodes.clear();
			return;
		}
		if (mc.player == null || mc.level == null || mc.player.tickCount % 20 != 0) return;
		long now = System.currentTimeMillis();
		for (Iterator<Map.Entry<BlockPos, Node>> it = nodes.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<BlockPos, Node> e = it.next();
			BlockPos pos = e.getKey();
			Node n = e.getValue();
			if (mc.level.getBlockState(pos).isAir()) {
				it.remove();
				continue;
			}
			boolean all = true;
			for (Direction d : Direction.values()) {
				int i = d.ordinal();
				boolean open = mc.level.getBlockState(pos.relative(d)).isAir();
				if (open && (n.portal[i] < NEEDED || n.witch[i] < NEEDED)) {
					all = false;
					break;
				}
			}
			if (all) {
				n.confirmed = now;
				java.util.Arrays.fill(n.portal, 0);
				java.util.Arrays.fill(n.witch, 0);
			} else if (now - Math.max(n.seen, n.confirmed) > (n.confirmed > 0 && far(mc, pos) ? FAR_SHOW_MS : 30_000)) {
				it.remove(); // not a node, or its particles stopped long ago
			}
		}
	}

	private static boolean far(Minecraft mc, BlockPos pos) {
		return mc.player != null && mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > PARTICLE_RANGE * PARTICLE_RANGE;
	}

	/**
	 * Whether a node confirmed at {@code confirmed} gets a box: for a few seconds after its particles stop while you're
	 * close enough to see them, and for up to two minutes while you're out of particle range but inside the ESP range.
	 * Public for the self-test.
	 */
	public static boolean shows(long confirmed, long now, double dist, int espRange) {
		if (confirmed <= 0) return false;
		if (confirmed + SHOW_MS >= now) return true;
		return dist > PARTICLE_RANGE && dist <= espRange && now - confirmed < FAR_SHOW_MS;
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (nodes.isEmpty() || !active()) return;
		long now = System.currentTimeMillis();
		int rgb = SkyToolsConfig.get().look.enderNodes;
		for (Map.Entry<BlockPos, Node> e : nodes.entrySet()) {
			if (!shows(e.getValue().confirmed, now, mc.player == null ? 0 : Math.sqrt(mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(e.getKey()))),
					SkyToolsConfig.get().misc.espRange())) continue;
			AABB box = new AABB(e.getKey()).inflate(0.002);
			Waypoints.solid(box, rgb, true);
		}
	}
}
