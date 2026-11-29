package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** "You were on this server 12 minutes ago" when you land on a SkyBlock server you visited recently. */
public final class PreviousServers {
	private static final long WINDOW_MS = 60 * 60_000L;
	private static final Map<String, Long> leftAt = new LinkedHashMap<>();
	private static String current = "";

	private PreviousServers() {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 20 != 0) return;
		String id = SkyblockState.inSkyblock() ? SkyblockState.serverId() : "";
		if (id.equals(current)) return;
		long now = System.currentTimeMillis();
		if (!current.isEmpty()) leftAt.put(current, now);
		current = id;
		if (id.isEmpty()) return;
		String note = note(leftAt.get(id), now);
		if (note != null && SkyToolsConfig.get().misc.previousServers) {
			Notify.chat(Component.literal(note).withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(" (" + id + ")").withStyle(ChatFormatting.DARK_GRAY)));
		}
		leftAt.entrySet().removeIf(e -> now - e.getValue() > WINDOW_MS);
	}

	/** The note for a server you left at {@code leftAt} (null = never / too long ago). Public for the self-test. */
	public static String note(Long leftAt, long now) {
		if (leftAt == null || now - leftAt > WINDOW_MS) return null;
		long min = (now - leftAt) / 60_000L;
		return "You were on this server " + (min < 1 ? "less than a minute" : min + (min == 1 ? " minute" : " minutes")) + " ago.";
	}
}
