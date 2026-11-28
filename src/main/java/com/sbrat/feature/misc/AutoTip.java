package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;

/**
 * Runs "/tip all" on a timer while on Hypixel, like the classic Autotip mod. Default: every 15 minutes,
 * lined up with Hypixel's booster waves (:00, :15, :30, :45) — the best rate, since each booster can
 * only be tipped once and /tip all does nothing when no new boosters are active.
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

	/** Fixed: every 15 minutes is the best rate, so it isn't a setting. */
	private static final int INTERVAL_MINUTES = 15;
	/** Boosters on Hypixel start in 15-minute waves; tipping just after each wave catches all of them. */
	private static final long WAVE_MS = 15 * 60_000L;
	private static final long WAVE_OFFSET_MS = 30_000L;

	private static long dueAt(SkyToolsConfig.Misc config) {
		if (lastTipSentAt == 0) {
			// First tip a short while after joining (catches the boosters that are already running).
			return (joinedAt == 0 ? System.currentTimeMillis() : joinedAt) + FIRST_TIP_DELAY_MS;
		}
		return nextTipAfter(lastTipSentAt, INTERVAL_MINUTES, config.autoTipAligned);
	}

	/**
	 * When to tip next. Without alignment it's simply last + interval. With alignment it's the next booster
	 * wave (:00 / :15 / :30 / :45, +30s) after the last tip — skipping waves for longer intervals (30 min =
	 * every other wave). Recomputed every tick, so changing the interval takes effect immediately.
	 * Public for the self-test.
	 */
	public static long nextTipAfter(long last, int intervalMinutes, boolean aligned) {
		int minutes = Math.max(15, intervalMinutes);
		if (!aligned) return last + minutes * 60_000L;
		long earliest = last + (minutes - 15) * 60_000L + 1;
		long slot = Math.floorDiv(earliest - WAVE_OFFSET_MS + WAVE_MS - 1, WAVE_MS) * WAVE_MS + WAVE_OFFSET_MS;
		return Math.max(slot, last + 60_000L);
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
