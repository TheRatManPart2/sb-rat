package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Etherwarp target: while sneaking with an etherwarp item (Aspect of the Void with the Etherwarp Merger,
 * or an Etherwarp Conduit), outlines the block you'd teleport to — purple if you can land there, red if
 * you can't (no room to stand on top, or nothing in range).
 */
public final class EtherwarpHighlight {
	public static final int VALID = 0xB04DFF;
	public static final int INVALID = 0xFF3333;
	private static final int BASE_RANGE = 57;

	private EtherwarpHighlight() {}

	/** True for an item that etherwarps when you sneak + right-click. Public for the self-test. */
	public static boolean isEtherwarpItem(String id, CompoundTag data) {
		return "ETHERWARP_CONDUIT".equals(id) || data.getIntOr("ethermerge", 0) > 0 || data.getBooleanOr("ethermerge", false);
	}

	/** Etherwarp reach: 57 blocks plus one per Tuned Transmission. Public for the self-test. */
	public static int range(CompoundTag data) {
		return BASE_RANGE + Math.max(0, data.getIntOr("tuned_transmission", 0));
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (!SkyToolsConfig.get().items.etherwarpHighlight || p == null || mc.level == null || !SkyblockState.inSkyblock()) return;
		if (!p.isShiftKeyDown() || mc.gui.screen() != null) return;
		ItemStack held = p.getMainHandItem();
		CompoundTag data = SkyblockItems.customData(held);
		if (!isEtherwarpItem(SkyblockItems.skyblockId(held), data)) return;

		float pt = Waypoints.partialTick();
		Vec3 eye = p.getEyePosition(pt);
		Vec3 end = eye.add(p.getViewVector(pt).scale(range(data)));
		BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.BLOCK) return; // nothing in range: nothing to show
		BlockPos target = hit.getBlockPos();
		int color = canLand(mc.level, target) ? VALID : INVALID;
		var box = Gizmos.cuboid(target, GizmoStyle.strokeAndFill(0xFF000000 | color, 2.5f, 0x55000000 | color));
		box.setAlwaysOnTop();
	}

	/** You land on top of the block: the two blocks above it have to be free to stand in. */
	static boolean canLand(Level level, BlockPos target) {
		return free(level, target.above()) && free(level, target.above(2));
	}

	private static boolean free(Level level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}
}
