package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.feature.hud.FishingHelper;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.Set;

/**
 * Titles for when fishing needs you: inventory full, a cast that missed the water or lava, no bite for too long, and
 * getting hit or moved. They only tell you; nothing casts, reels or moves for you.
 */
public final class FishingAlerts {
	private static final FishingWatch watch = new FishingWatch();
	private static ClientLevel lastLevel;
	private static int lastHurtTime;

	private FishingAlerts() {}

	/** After {@link FishingHelper#tick}, which finds the bites. */
	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			watch.reset();
		}
		if (mc.player == null || mc.level == null) return;
		boolean hurt = mc.player.hurtTime > lastHurtTime;
		lastHurtTime = mc.player.hurtTime;
		if (!SkyblockState.inSkyblock() || SkyblockState.inDungeon()) return;

		FishingHook hook = mc.player.fishing;
		// the Grappling Hook is a fishing rod too, and it's meant to land on blocks
		if (hook != null && SkyblockItems.skyblockId(mc.player.getMainHandItem()).contains("GRAPPLING")) hook = null;
		BlockPos at = hook == null ? BlockPos.ZERO : hook.blockPosition();
		var o = mc.options;
		boolean steering = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown();
		SkyToolsConfig.Fishing c = SkyToolsConfig.get().fishing;
		Set<FishingWatch.Alert> alerts = watch.tick(new FishingWatch.Tick(System.currentTimeMillis(),
				hook == null ? -1 : hook.getId(),
				hook != null && (fluid(mc, at) || fluid(mc, at.below())),
				hook == null ? 0 : hook.getX(), hook == null ? 0 : hook.getY(), hook == null ? 0 : hook.getZ(),
				hook != null && hook.getHookedIn() != null,
				FishingHelper.biting(), FishingHelper.fishComing(), full(mc), hurt, steering,
				mc.player.getX(), mc.player.getY(), mc.player.getZ()), c.noBiteSeconds, () -> fluidNear(mc, at));
		for (FishingWatch.Alert a : alerts) {
			if (!enabled(c, a)) continue;
			show(a, c.noBiteSeconds);
			break; // one title at a time, the most important first
		}
	}

	private static boolean enabled(SkyToolsConfig.Fishing c, FishingWatch.Alert a) {
		return switch (a) {
			case INVENTORY_FULL -> c.fullAlert;
			case BAD_CAST, HOOKED_SOMETHING -> c.badCastAlert;
			case NO_BITE -> c.noBiteAlert;
			case HURT, MOVED -> c.disturbedAlert;
		};
	}

	private static void show(FishingWatch.Alert a, int noBiteSeconds) {
		switch (a) {
			case INVENTORY_FULL -> title("Inventory full!", "Make room so you don't miss catches", ChatFormatting.RED);
			case BAD_CAST -> title("Bad cast!", "Your bobber isn't in water or lava", ChatFormatting.GOLD);
			case HOOKED_SOMETHING -> title("Bad cast!", "Your bobber is stuck to something", ChatFormatting.GOLD);
			case NO_BITE -> title("No bite", "Nothing for " + noBiteSeconds + " seconds, try casting again", ChatFormatting.YELLOW);
			case HURT -> title("You're taking damage!", "Something is hitting you", ChatFormatting.RED);
			case MOVED -> title("You got moved!", "Check where you're standing", ChatFormatting.RED);
		}
	}

	private static void title(String title, String subtitle, ChatFormatting color) {
		Notify.title(Component.literal(title).withStyle(color, ChatFormatting.BOLD), Component.literal(subtitle).withStyle(ChatFormatting.GRAY), 40);
		Notify.ping();
	}

	private static boolean fluid(Minecraft mc, BlockPos pos) {
		return !mc.level.getFluidState(pos).isEmpty();
	}

	private static boolean fluidNear(Minecraft mc, BlockPos at) {
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -3, -4), at.offset(4, 1, 4))) if (fluid(mc, p)) return true;
		return false;
	}

	private static boolean full(Minecraft mc) {
		var inv = mc.player.getInventory();
		for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) return false;
		return true;
	}
}
