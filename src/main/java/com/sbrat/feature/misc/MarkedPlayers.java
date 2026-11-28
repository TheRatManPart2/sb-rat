package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.List;

/** Outlines players you marked with /sbrat mark. */
public final class MarkedPlayers {
	private MarkedPlayers() {}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		SkyToolsConfig config = SkyToolsConfig.get();
		if (!config.misc.markedPlayersHighlight || config.markedPlayers.isEmpty() || mc.level == null) return;
		if (!SkyblockState.onHypixel()) return;
		List<String> marked = config.markedPlayers;
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player) continue;
			String name = p.getGameProfile().name();
			if (marked.stream().anyMatch(n -> n.equalsIgnoreCase(name))) {
				Waypoints.outline(Waypoints.lerpedBox(p), 0xFFFF55);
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
