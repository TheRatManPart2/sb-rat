package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Titanium glow: while you have an unfinished titanium commission for the area you're in ("Royal Mines
 * Titanium" in the Royal Mines, or "Titanium Miner" anywhere in the Dwarven Mines), every titanium block
 * (polished diorite) near you is outlined green, through walls.
 */
public final class TitaniumGlow {
	private static final int RADIUS = 20, HEIGHT = 10, MAX = 150;
	private static List<BlockPos> blocks = List.of();

	private TitaniumGlow() {}

	/**
	 * Whether a titanium commission counts where you are: "Titanium Miner" anywhere, "<Area> Titanium" only in
	 * that area. Finished ones don't count. Public for the self-test.
	 */
	public static boolean active(List<Commissions.Commission> commissions, String area) {
		String here = area == null ? "" : area.toLowerCase(Locale.ROOT).trim();
		for (Commissions.Commission c : commissions) {
			if (c.done()) continue;
			String n = c.name().toLowerCase(Locale.ROOT).trim();
			if (n.equals("titanium miner")) return true;
			if (n.endsWith(" titanium") && !here.isEmpty() && n.substring(0, n.length() - " titanium".length()).equals(here)) return true;
		}
		return false;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.tickCount % 10 != 0) return;
		if (!SkyToolsConfig.get().mining.titaniumGlow || !SkyblockState.inSkyblock() || !Locraw.mode().equalsIgnoreCase("mining_3")
				|| !active(Commissions.current(), SkyblockState.location())) {
			blocks = List.of();
			return;
		}
		BlockPos me = mc.player.blockPosition();
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(me.offset(-RADIUS, -HEIGHT, -RADIUS), me.offset(RADIUS, HEIGHT, RADIUS))) {
			if (mc.level.getBlockState(p).is(Blocks.POLISHED_DIORITE)) found.add(p.immutable());
		}
		found.sort(Comparator.comparingDouble(p -> p.distSqr(me)));
		blocks = found.size() > MAX ? List.copyOf(found.subList(0, MAX)) : List.copyOf(found);
	}

	public static void render(Minecraft mc) {
		if (blocks.isEmpty() || mc.level == null) return;
		for (BlockPos p : blocks) {
			// Skip blocks mined since the last scan.
			if (!mc.level.getBlockState(p).is(Blocks.POLISHED_DIORITE)) continue;
			Waypoints.outline(new AABB(p), 0x55FF55, true);
		}
	}
}
