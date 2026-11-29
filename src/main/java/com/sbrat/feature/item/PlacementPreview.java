package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where a building item will put blocks, on your island and in the Garden: the Builder's Wand (the whole
 * flat face of matching blocks you're looking at), the Builder's Ruler (a line of dirt, or with sneak the
 * line it removes) and the Infinidirt Wand (one block).
 */
public final class PlacementPreview {
	/** The wand places nothing if the face is bigger than this. */
	public static final int MAX = 241;
	private static final int PLOT = 96, PLOT_OFFSET = 48;

	private PlacementPreview() {}

	private static boolean here() {
		String mode = Locraw.mode().toLowerCase(java.util.Locale.ROOT);
		return SkyblockState.inSkyblock() && (mode.equals("dynamic") || mode.equals("garden"));
	}

	public static void render(Minecraft mc) {
		if (!SkyToolsConfig.get().items.placementPreview || mc.player == null || mc.level == null || !here()) return;
		if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		String id = SkyblockItems.skyblockId(mc.player.getMainHandItem());
		List<BlockPos> blocks = switch (id) {
			case "BUILDERS_WAND" -> wand(mc.level, hit.getBlockPos(), hit.getDirection());
			case "BUILDERS_RULER" -> ruler(mc.level, hit, mc.player.getDirection(), mc.player.isShiftKeyDown());
			case "INFINIDIRT_WAND" -> mc.level.getBlockState(hit.getBlockPos().relative(hit.getDirection())).isAir()
					? List.of(hit.getBlockPos().relative(hit.getDirection())) : List.of();
			default -> List.of();
		};
		boolean removing = id.equals("BUILDERS_RULER") && mc.player.isShiftKeyDown();
		int color = removing ? 0xFF5555 : SkyToolsConfig.get().look.placement;
		for (BlockPos p : blocks) Waypoints.ghost(new AABB(p), color);
	}

	/**
	 * Builder's Wand: every block of the same kind joined to the one you're looking at across its face, with
	 * air in front, gets a block in front of it. Public for the self-test (empty when over {@link #MAX}).
	 */
	public static List<BlockPos> wand(BlockGetter level, BlockPos start, Direction side) {
		if (!level.getBlockState(start.relative(side)).isAir()) return List.of();
		BlockState kind = level.getBlockState(start);
		Set<BlockPos> seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		List<BlockPos> out = new ArrayList<>();
		seen.add(start);
		queue.add(start);
		while (!queue.isEmpty()) {
			BlockPos p = queue.poll();
			out.add(p.relative(side));
			if (out.size() > MAX) return List.of();
			for (Direction d : Direction.values()) {
				if (d.getAxis() == side.getAxis()) continue;
				BlockPos n = p.relative(d);
				if (seen.contains(n) || !level.getBlockState(n).equals(kind) || !level.getBlockState(n.relative(side)).isAir()) continue;
				seen.add(n);
				queue.add(n);
			}
		}
		return out;
	}

	/** Builder's Ruler (Garden): a line of dirt the way you face, or with sneak the line of matching blocks it removes, inside one plot. */
	static List<BlockPos> ruler(BlockGetter level, BlockHitResult hit, Direction facing, boolean sneaking) {
		BlockPos start = sneaking ? hit.getBlockPos() : hit.getBlockPos().relative(hit.getDirection());
		Block remove = level.getBlockState(start).getBlock();
		Direction dir = hit.getDirection().getOpposite();
		if (!sneaking || dir.getAxis() == Direction.Axis.Y) dir = facing;
		List<BlockPos> out = new ArrayList<>();
		BlockPos p = start;
		while (out.size() < MAX && samePlot(start, p) && (sneaking ? level.getBlockState(p).is(remove) : level.getBlockState(p).isAir())) {
			out.add(p);
			p = p.relative(dir);
		}
		return out;
	}

	private static boolean samePlot(BlockPos a, BlockPos b) {
		return Math.floorDiv(a.getX() + PLOT_OFFSET, PLOT) == Math.floorDiv(b.getX() + PLOT_OFFSET, PLOT)
				&& Math.floorDiv(a.getZ() + PLOT_OFFSET, PLOT) == Math.floorDiv(b.getZ() + PLOT_OFFSET, PLOT);
	}
}
