package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Titles and sounds for rare drops and server restarts. */
public final class Alerts {
	private static final Pattern RARE_DROP = Pattern.compile(
			"^(RARE DROP!|VERY RARE DROP!|CRAZY RARE DROP!|INSANE DROP!|PRAY TO RNGESUS DROP!|RNGESUS INCARNATE DROP!) (.+?)(?: \\(\\+[\\d,.]+%? ?(?:✯ ?)?Magic Find\\))?$");
	private static final Pattern RESTART = Pattern.compile("^\\[Important] This server will restart soon: (.+)$");

	private static String warnedServer = "";

	private Alerts() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyblockState.onHypixel()) return;
			SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;

			Matcher drop = RARE_DROP.matcher(plain);
			if (c.rareDropAlert && drop.find() && (c.rareDropInDungeons || !SkyblockState.inDungeon())) {
				ChatFormatting color = switch (drop.group(1)) {
					case "RARE DROP!" -> ChatFormatting.BLUE;
					case "VERY RARE DROP!" -> ChatFormatting.DARK_PURPLE;
					case "CRAZY RARE DROP!", "INSANE DROP!" -> ChatFormatting.LIGHT_PURPLE;
					default -> ChatFormatting.GOLD;
				};
				Notify.title(Component.literal(drop.group(1)).withStyle(color, ChatFormatting.BOLD),
						Component.literal(drop.group(2)).withStyle(ChatFormatting.WHITE), 50);
				if (c.rareDropSound) Notify.sound(SoundEvents.PLAYER_LEVELUP, 1.4f);
			}

			Matcher restart = RESTART.matcher(plain);
			if (c.serverRestartAlert && restart.find()) {
				Notify.title(Component.literal("Server restarting").withStyle(ChatFormatting.RED),
						Component.literal(restart.group(1)).withStyle(ChatFormatting.GRAY), 60);
				Notify.ping();
			}
		});
	}

	/** The sidebar shows "Server closing: 01:30" shortly before a restart. */
	public static void tick() {
		if (!SkyToolsConfig.get().chat.serverRestartAlert) return;
		String closing = SkyblockState.closingIn();
		if (closing.isEmpty()) return;
		String key = SkyblockState.serverId();
		if (key.equals(warnedServer)) return;
		warnedServer = key;
		Notify.title(Component.literal("Server closing in " + closing).withStyle(ChatFormatting.RED), null, 60);
		Notify.ping();
	}
}
