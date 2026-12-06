package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Crystal Hollows: a warning when you get close to the bedrock border (the floor and outer walls you can't
 * mine through). One title and sound when you come within {@link #WARN} blocks; it won't repeat until you've
 * moved {@link #RADIUS}+ blocks away. While you're close, the bedrock near you is outlined red.
 */
public final class BedrockWarning {
	public static final int WARN = 3, RADIUS = 5;
	private static final int MAX_OUTLINES = 60;
	private static List<BlockPos> near = List.of();
	private static boolean warned;

	private BedrockWarning() {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.tickCount % 5 != 0) return;
		if (!SkyToolsConfig.get().mining.bedrockWarning || !Locraw.mode().equalsIgnoreCase("crystal_hollows")) {
			near = List.of();
			warned = false;
			return;
		}
		BlockPos feet = mc.player.blockPosition();
		List<BlockPos> close = new ArrayList<>();
		BlockPos closest = null;
		int best = Integer.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(feet.offset(-RADIUS, -RADIUS, -RADIUS), feet.offset(RADIUS, RADIUS + 1, RADIUS))) {
			if (!mc.level.getBlockState(p).is(Blocks.BEDROCK)) continue;
			int d = distance(feet, p);
			if (d <= WARN && close.size() < MAX_OUTLINES) close.add(p.immutable());
			if (d < best) {
				best = d;
				closest = p.immutable();
			}
		}
		near = close;
		if (closest == null) {
			warned = false; // far enough away: the next approach warns again
			return;
		}
		if (best <= WARN && !warned) {
			warned = true;
			Notify.title(Component.literal("Bedrock close!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					Component.literal(describe(feet, closest)).withStyle(ChatFormatting.GRAY), 30);
			Notify.ping();
		}
	}

	public static void render(Minecraft mc) {
		for (BlockPos p : near) Waypoints.outline(new AABB(p), 0xFF5555, true);
	}

	/**
	 * How many blocks a block is from you, counting your 2-block height: 1 means it's right next to you
	 * (or under your feet / over your head). Public for the self-test.
	 */
	public static int distance(BlockPos feet, BlockPos p) {
		int dy = p.getY() < feet.getY() ? feet.getY() - p.getY() : p.getY() > feet.getY() + 1 ? p.getY() - feet.getY() - 1 : 0;
		return Math.max(dy, Math.max(Math.abs(p.getX() - feet.getX()), Math.abs(p.getZ() - feet.getZ())));
	}

	/** "2 blocks below", "1 block east"… Public for the self-test. */
	public static String describe(BlockPos feet, BlockPos p) {
		int d = distance(feet, p);
		int dx = p.getX() - feet.getX(), dz = p.getZ() - feet.getZ();
		int dy = p.getY() < feet.getY() ? feet.getY() - p.getY() : p.getY() > feet.getY() + 1 ? p.getY() - feet.getY() - 1 : 0;
		String where;
		if (dy >= Math.max(Math.abs(dx), Math.abs(dz))) where = p.getY() < feet.getY() ? "below" : "above";
		else if (Math.abs(dx) >= Math.abs(dz)) where = dx > 0 ? "east" : "west";
		else where = dz > 0 ? "south" : "north";
		return d + (d == 1 ? " block " : " blocks ") + where;
	}
}
