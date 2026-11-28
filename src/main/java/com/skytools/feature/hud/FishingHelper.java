package com.skytools.feature.hud;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.HudManager;
import com.skytools.core.HudWidget;
import com.skytools.core.Notify;
import com.skytools.util.SkyblockState;
import com.skytools.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;

/**
 * Bobber timer, and a title + sound when the "!!!" bite marker appears over your bobber.
 * You still reel in yourself; nothing is automated.
 */
public final class FishingHelper extends HudWidget {
	private static int hookId = -1;
	private static long castAt;
	private static boolean alerted;

	public FishingHelper() {
		super("fishing", "Fishing timer", 4, 110);
	}

	public static void init() {
		HudManager.add(new FishingHelper());
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		FishingHook hook = mc.player.fishing;
		if (hook == null) {
			hookId = -1;
			return;
		}
		if (hook.getId() != hookId) {
			hookId = hook.getId();
			castAt = System.currentTimeMillis();
			alerted = false;
		}
		if (alerted || !SkyToolsConfig.get().hud.biteAlert || !SkyblockState.inSkyblock()) return;
		AABB area = hook.getBoundingBox().inflate(1.5, 3, 1.5);
		for (Entity e : mc.level.getEntities((Entity) null, area, en -> en instanceof ArmorStand && en.hasCustomName())) {
			if (Text.strip(e.getCustomName()).trim().equals("!!!")) {
				alerted = true;
				Notify.title(Component.literal("!!!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), null, 15);
				Notify.ping();
				break;
			}
		}
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.fishingTimer;
	}

	@Override
	public List<Component> lines() {
		if (hookId < 0) return List.of();
		double seconds = (System.currentTimeMillis() - castAt) / 1000.0;
		ChatFormatting color = seconds >= 20 ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
		return List.of(Component.literal(String.format(Locale.ROOT, "Bobber: %.1fs", seconds)).withStyle(color));
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(Component.literal("Bobber: 12.3s").withStyle(ChatFormatting.YELLOW));
	}
}
