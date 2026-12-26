package com.sbrat.core;

import com.sbrat.SkyTools;
import com.sbrat.compat.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Player skins by name, and a flat front view of one (16×32 skin pixels). */
public final class Skins {
	/** How long to wait before asking again for a skin that didn't come. */
	private static final long RETRY_MS = 60_000;

	private record Lookup(CompletableFuture<Optional<PlayerSkin>> skin, long at) {
		boolean stale() {
			return System.currentTimeMillis() - at > RETRY_MS && skin.isDone() && skin.join().isEmpty();
		}
	}

	private static final Map<String, Lookup> LOOKED_UP = new ConcurrentHashMap<>();

	private Skins() {}

	/** The player's skin: from your lobby's tab list, else looked up the way player heads are. A default one until it's here. */
	public static PlayerSkin of(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(name);
			if (info != null) return info.getSkin();
		}
		if (name.matches("\\w{1,16}")) {
			Lookup lookup = LOOKED_UP.compute(name.toLowerCase(Locale.ROOT), (n, old) -> old == null || old.stale() ? lookUp(mc, name) : old);
			Optional<PlayerSkin> found = lookup.skin().getNow(Optional.empty());
			if (found.isPresent()) return found.get();
		}
		return DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)));
	}

	private static Lookup lookUp(Minecraft mc, String name) {
		return new Lookup(CompletableFuture
				.supplyAsync(() -> mc.services().profileResolver().fetchByName(name))
				.thenCompose(p -> p.isEmpty() ? CompletableFuture.completedFuture(Optional.<PlayerSkin>empty()) : mc.getSkinManager().get(p.get()))
				.exceptionally(e -> {
					SkyTools.LOGGER.info("No skin for {}: {}", name, e.toString());
					return Optional.empty();
				}), System.currentTimeMillis());
	}

	/** Draws a skin from the front, {@code scale} GUI pixels per skin pixel. {@code tint} is multiplied in (white = as is). */
	public static void front(GuiGraphicsExtractor g, PlayerSkin skin, int x, int y, int scale, int tint) {
		Identifier t = skin.body().texturePath();
		int arm = skin.model() == PlayerModelType.SLIM ? 3 : 4;
		part(g, t, x, y, scale, 4, 0, 8, 8, 8, 8, 40, 8, tint);
		part(g, t, x, y, scale, 4, 8, 20, 20, 8, 12, 20, 36, tint);
		part(g, t, x, y, scale, 4 - arm, 8, 44, 20, arm, 12, 44, 36, tint);
		part(g, t, x, y, scale, 12, 8, 36, 52, arm, 12, 52, 52, tint);
		part(g, t, x, y, scale, 4, 20, 4, 20, 4, 12, 4, 36, tint);
		part(g, t, x, y, scale, 8, 20, 20, 52, 4, 12, 4, 52, tint);
	}

	/** One body part and the outer layer over it. */
	private static void part(GuiGraphicsExtractor g, Identifier t, int x, int y, int s, int px, int py, int u, int v, int w, int h,
							 int overU, int overV, int tint) {
		Compat.blit(g, t, x + px * s, y + py * s, u, v, w * s, h * s, w, h, 64, 64, tint);
		Compat.blit(g, t, x + px * s, y + py * s, overU, overV, w * s, h * s, w, h, 64, 64, tint);
	}
}
