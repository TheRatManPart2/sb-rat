package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Mining alerts: a title for a Glacite Mineshaft portal, a Suspicious Scrap, a Golden or Diamond Goblin, and
 * Crystal Hollows worm spawns (which are counted for the powder HUD).
 */
public final class MiningAlerts {
	private static int worms;
	private static long lastWormAt;

	private MiningAlerts() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return; // someone typing it
			String[] alert = alertFor(plain.trim());
			if (alert == null) return;
			if (alert[0].equals("Worm")) {
				worms++;
				lastWormAt = System.currentTimeMillis();
			}
			if (!SkyToolsConfig.get().mining.miningAlerts) return;
			Notify.title(Component.literal(alert[0] + "!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
					Component.literal(alert[1]).withStyle(ChatFormatting.GRAY), 40);
			Notify.ping();
		});
	}

	/** {title, subtitle} for a mining event message, or null. Public for the self-test. */
	public static String[] alertFor(String plain) {
		return switch (plain) {
			case "WOW! You found a Glacite Mineshaft portal!" -> new String[]{"Mineshaft", "a Glacite Mineshaft portal"};
			case "EXCAVATOR! You found a Suspicious Scrap!" -> new String[]{"Suspicious Scrap", "from the excavator"};
			case "A Golden Goblin has spawned!" -> new String[]{"Golden Goblin", "spawned nearby"};
			case "A Diamond Goblin has spawned!" -> new String[]{"Diamond Goblin", "spawned nearby"};
			case "You hear the sound of something approaching..." -> new String[]{"Worm", "a worm or Scatha is coming"};
			default -> null;
		};
	}

	/** Worms (and Scathas) spawned this session. */
	public static int worms() {
		return worms;
	}

	/** Seconds since the last worm, or -1. */
	public static long secondsSinceWorm() {
		return lastWormAt == 0 ? -1 : (System.currentTimeMillis() - lastWormAt) / 1000;
	}
}
