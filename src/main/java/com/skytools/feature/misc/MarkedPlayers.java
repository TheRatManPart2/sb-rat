package com.skytools.feature.misc;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.Waypoints;
import com.skytools.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.List;

/** Outlines players you marked with /skytools mark. */
public final class MarkedPlayers {
	private MarkedPlayers() {}

	public static void tick(Minecraft mc) {
		SkyToolsConfig config = SkyToolsConfig.get();
		if (!config.misc.markedPlayersHighlight || config.markedPlayers.isEmpty() || mc.level == null) return;
		if (!SkyblockState.onHypixel()) return;
		List<String> marked = config.markedPlayers;
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player) continue;
			String name = p.getGameProfile().name();
			if (marked.stream().anyMatch(n -> n.equalsIgnoreCase(name))) {
				Waypoints.outline(p.getBoundingBox(), 0xFFFF55);
			}
		}
	}

	public static boolean toggle(String name) {
		List<String> marked = SkyToolsConfig.get().markedPlayers;
		boolean removed = marked.removeIf(n -> n.equalsIgnoreCase(name));
		if (!removed) marked.add(name);
		SkyToolsConfig.save();
		return !removed;
	}
}
