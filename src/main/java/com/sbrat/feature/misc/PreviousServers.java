package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * "You were on this server 12 minutes ago" when you land on a SkyBlock server you visited recently. Not on a
 * private island: you go back to the same one all the time, so it would say so every visit.
 */
public final class PreviousServers {
	private static final long WINDOW_MS = 60 * 60_000L;
	/** How long to wait for the tab list to say which area a new server is before deciding anyway. */
	private static final long AREA_WAIT_MS = 5_000L;
	private static final Map<String, Long> leftAt = new LinkedHashMap<>();
	private static String current = "";
	/** A server you just landed on, waiting to learn its area before saying anything. */
	private static String pending = "";
	private static long arrivedAt;

	private PreviousServers() {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 20 != 0) return;
		String id = SkyblockState.inSkyblock() ? SkyblockState.serverId() : "";
		long now = System.currentTimeMillis();
		if (!id.equals(current)) {
			if (!current.isEmpty()) leftAt.put(current, now);
			current = id;
			pending = id;
			arrivedAt = now;
			leftAt.entrySet().removeIf(e -> now - e.getValue() > WINDOW_MS);
			return; // decide a second later, once the tab list shows the new server's area
		}
		if (pending.isEmpty()) return;
		String area = SkyblockState.area();
		if (area.isEmpty() && now - arrivedAt < AREA_WAIT_MS) return;
		String server = pending;
		pending = "";
		if (isPrivateIsland(area, com.sbrat.util.Locraw.mode())) return;
		String note = note(leftAt.get(server), arrivedAt);
		if (note != null && SkyToolsConfig.get().misc.previousServers) {
			Notify.chat(Component.literal(note).withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(" (" + server + ")").withStyle(ChatFormatting.DARK_GRAY)));
		}
	}

	/** Whether you're on a private island (yours or one you're visiting). Public for the self-test. */
	public static boolean isPrivateIsland(String area, String locrawMode) {
		if (area != null && !area.isEmpty()) return area.equalsIgnoreCase("Private Island");
		return "dynamic".equalsIgnoreCase(locrawMode);
	}

	/** The note for a server you left at {@code leftAt} (null = never / too long ago). Public for the self-test. */
	public static String note(Long leftAt, long now) {
		if (leftAt == null || now - leftAt > WINDOW_MS) return null;
		long min = (now - leftAt) / 60_000L;
		return "You were on this server " + (min < 1 ? "less than a minute" : min + (min == 1 ? " minute" : " minutes")) + " ago.";
	}
}
