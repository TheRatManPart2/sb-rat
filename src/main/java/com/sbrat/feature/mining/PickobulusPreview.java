package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pickobulus preview: while your Pickobulus is ready and you're holding a mining tool with it, the blocks it
 * would blow up (everything within 3 blocks of the block you're looking at) are shown see-through, so you can
 * aim the throw. Hidden while the ability is cooling down.
 *
 * Readiness comes from chat: "You used your Pickobulus Pickaxe Ability!" starts the cooldown,
 * "Pickobulus is now available!" ends it, and "Your pickaxe ability is on cooldown for Xs." corrects it.
 */
public final class PickobulusPreview {
	/** Pickobulus mines ores within a 3 block radius of where the pickaxe lands. */
	public static final int RADIUS = 3;
	/** How far ahead we look for where the thrown pickaxe would land. */
	private static final double RANGE = 20;
	private static final int COLOR = 0xFFAA00;

	private static final Pattern USED = Pattern.compile("^You used your Pickobulus Pickaxe Ability!$");
	private static final Pattern READY = Pattern.compile("^Pickobulus is now available!$");
	private static final Pattern OTHER_USED = Pattern.compile("^You used your (.+?) Pickaxe Ability!$");
	private static final Pattern ON_COOLDOWN = Pattern.compile("^Your pickaxe ability is on cooldown for ([\\d.]+)s\\.$");
	private static final Pattern LORE_COOLDOWN = Pattern.compile("^Cooldown: ([\\d.]+)s");

	/** Cooldown state, kept apart from Minecraft so it can be unit tested. */
	public static final class Tracker {
		/** When the ability is ready again (ms); 0 = ready / unknown. */
		private long readyAt;
		/** Whether the last pickaxe ability used was Pickobulus (for tools whose lore doesn't name it). */
		private boolean lastWasPickobulus;

		/** Feed one plain chat line. {@code cooldownSeconds} is the held tool's Pickobulus cooldown (≤0 = unknown). */
		public void onChat(String plain, long now, double cooldownSeconds) {
			Matcher m;
			if (USED.matcher(plain).find()) {
				lastWasPickobulus = true;
				// Wait for "is now available"; the timer is a fallback in case that line is missed.
				readyAt = now + (long) ((cooldownSeconds > 0 ? cooldownSeconds : 60) * 1000);
			} else if (READY.matcher(plain).find()) {
				lastWasPickobulus = true;
				readyAt = 0;
			} else if ((m = ON_COOLDOWN.matcher(plain)).find()) {
				readyAt = now + (long) (Double.parseDouble(m.group(1)) * 1000);
			} else if ((m = OTHER_USED.matcher(plain)).find()) {
				// A different pickaxe ability was picked in the Heart of the Mountain.
				lastWasPickobulus = false;
			}
		}

		public boolean ready(long now) {
			return now >= readyAt;
		}

		public boolean lastWasPickobulus() {
			return lastWasPickobulus;
		}
	}

	private static final Tracker tracker = new Tracker();

	private PickobulusPreview() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			Minecraft mc = Minecraft.getInstance();
			double cd = mc.player == null ? -1 : loreCooldown(SkyblockItems.lore(mc.player.getMainHandItem()));
			tracker.onChat(plain.trim(), System.currentTimeMillis(), cd);
		});
	}

	/** Whether a block at this offset from the impact block is inside the blast. Public for the unit test. */
	public static boolean inBlast(int dx, int dy, int dz) {
		return dx * dx + dy * dy + dz * dz <= RADIUS * RADIUS;
	}

	/** True for a pickaxe, drill or gauntlet (the rarity line at the bottom of its lore). Public for the unit test. */
	public static boolean isMiningTool(List<String> lore) {
		for (int i = lore.size() - 1; i >= 0; i--) {
			String line = lore.get(i).trim();
			if (line.isEmpty()) continue;
			// a recombobulated item has a stray letter on each side: "a LEGENDARY DRILL a"
			String upper = " " + line.toUpperCase(Locale.ROOT) + " ";
			return upper.contains(" PICKAXE ") || upper.contains(" DRILL ") || upper.contains(" GAUNTLET ");
		}
		return false;
	}

	/** Whether this lore names Pickobulus as the tool's ability. Public for the unit test. */
	public static boolean namesPickobulus(List<String> lore) {
		for (String line : lore) if (line.toLowerCase(Locale.ROOT).contains("pickobulus")) return true;
		return false;
	}

	/** The cooldown listed under the Pickobulus ability in this lore, or -1. */
	static double loreCooldown(List<String> lore) {
		boolean in = false;
		for (String raw : lore) {
			String line = raw.trim();
			String lower = line.toLowerCase(Locale.ROOT);
			if (lower.contains("ability:")) {
				in = lower.contains("pickobulus");
				continue;
			}
			if (!in) continue;
			Matcher m = LORE_COOLDOWN.matcher(line);
			if (m.find()) return Double.parseDouble(m.group(1));
		}
		return -1;
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		LocalPlayer p = mc.player;
		if (!SkyToolsConfig.get().mining.pickobulusPreview || p == null || mc.level == null || !SkyblockState.inSkyblock()
				|| mc.gui.screen() != null) return;
		if (!tracker.ready(System.currentTimeMillis())) return;
		ItemStack held = p.getMainHandItem();
		if (held.isEmpty()) return;
		List<String> lore = SkyblockItems.lore(held);
		if (!isMiningTool(lore)) return;
		if (!namesPickobulus(lore) && !tracker.lastWasPickobulus()) return;

		float pt = Waypoints.partialTick();
		Vec3 eye = p.getEyePosition(pt);
		Vec3 end = eye.add(p.getViewVector(pt).scale(RANGE));
		BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.BLOCK) return;
		BlockPos center = hit.getBlockPos();

		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dy = -RADIUS; dy <= RADIUS; dy++) {
				for (int dz = -RADIUS; dz <= RADIUS; dz++) {
					if (!inBlast(dx, dy, dz)) continue;
					at.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					if (!breakable(mc.level, at) || !exposed(mc.level, at)) continue;
					Waypoints.ghost(new AABB(at), COLOR);
				}
			}
		}
		Waypoints.outline(new AABB(center), COLOR, false);
	}

	private static boolean breakable(Level level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		return !s.isAir() && s.getFluidState().isEmpty() && s.getDestroySpeed(level, pos) >= 0;
	}

	/** Only draw blocks with a face you could see, so the preview is a clean shell instead of a cube of boxes. */
	private static boolean exposed(Level level, BlockPos pos) {
		for (Direction d : Direction.values()) {
			BlockPos n = pos.relative(d);
			BlockState s = level.getBlockState(n);
			if (s.isAir() || !s.canOcclude()) return true;
		}
		return false;
	}

	/** Used by the unit test and self-test. */
	public static Tracker tracker() {
		return tracker;
	}
}
