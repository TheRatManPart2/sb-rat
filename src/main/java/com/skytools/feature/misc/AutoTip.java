package com.skytools.feature.misc;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.ChatBus;
import com.skytools.util.SkyblockState;
import net.minecraft.client.Minecraft;

/**
 * Runs "/tip all" on a timer while on Hypixel, like the classic Autotip mod.
 * Off by default. (Autotip's online "tip other Autotip users" service is not included:
 * it logs in to a third-party server with your Minecraft session.)
 */
public final class AutoTip {
	private static final long FIRST_TIP_DELAY_MS = 60_000L;
	private static final long HIDE_WINDOW_MS = 10_000L;

	private static long nextTipAt;
	private static long lastTipSentAt;

	private AutoTip() {}

	public static void init() {
		ChatBus.filter((message, plain) -> shouldHide(plain));
	}

	public static void onJoin() {
		nextTipAt = System.currentTimeMillis() + FIRST_TIP_DELAY_MS;
	}

	public static void tick(Minecraft mc) {
		SkyToolsConfig.Misc config = SkyToolsConfig.get().misc;
		if (!config.autoTip || !SkyblockState.onHypixel() || mc.getConnection() == null) return;

		long now = System.currentTimeMillis();
		if (nextTipAt == 0) nextTipAt = now + FIRST_TIP_DELAY_MS;
		if (now < nextTipAt) return;

		mc.getConnection().sendCommand("tip all");
		lastTipSentAt = now;
		nextTipAt = now + config.autoTipIntervalMinutes * 60_000L;
	}

	private static boolean shouldHide(String plain) {
		SkyToolsConfig.Misc config = SkyToolsConfig.get().misc;
		if (!config.autoTip || !config.hideTipMessages) return false;
		if (System.currentTimeMillis() - lastTipSentAt > HIDE_WINDOW_MS) return false;
		return plain.startsWith("You tipped ")
				|| plain.startsWith("You already tipped ")
				|| plain.startsWith("No one to tip")
				|| plain.startsWith("You've already tipped ");
	}
}
