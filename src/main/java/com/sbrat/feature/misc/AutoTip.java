package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;

/**
 * Runs "/tip all" on a timer while on Hypixel, like the classic Autotip mod.
 * Off by default. (Autotip's online "tip other Autotip users" service is not included:
 * it logs in to a third-party server with your Minecraft session.)
 */
public final class AutoTip {
	private static final long FIRST_TIP_DELAY_MS = 60_000L;
	private static final long HIDE_WINDOW_MS = 10_000L;

	private static long joinedAt;
	private static long lastTipSentAt;

	private AutoTip() {}

	public static void init() {
		ChatBus.filter((message, plain) -> shouldHide(plain));
	}

	public static void onJoin() {
		joinedAt = System.currentTimeMillis();
		lastTipSentAt = 0;
	}

	/** Milliseconds until the next tip, or -1 if autotip is off / not applicable. */
	public static long millisUntilNextTip() {
		SkyToolsConfig.Misc config = SkyToolsConfig.get().misc;
		if (!config.autoTip || !SkyblockState.onHypixel()) return -1;
		return Math.max(0, dueAt(config) - System.currentTimeMillis());
	}

	private static long dueAt(SkyToolsConfig.Misc config) {
		long intervalMs = Math.max(1, config.autoTipIntervalMinutes) * 60_000L;
		// First tip a short while after joining, then exactly every set interval. Recomputed each
		// tick from the last tip, so changing the interval in settings takes effect immediately.
		return lastTipSentAt == 0
				? (joinedAt == 0 ? System.currentTimeMillis() : joinedAt) + FIRST_TIP_DELAY_MS
				: lastTipSentAt + intervalMs;
	}

	public static void tick(Minecraft mc) {
		SkyToolsConfig.Misc config = SkyToolsConfig.get().misc;
		if (!config.autoTip || !SkyblockState.onHypixel() || mc.getConnection() == null) return;
		if (System.currentTimeMillis() < dueAt(config)) return;

		mc.getConnection().sendCommand("tip all");
		lastTipSentAt = System.currentTimeMillis();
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
