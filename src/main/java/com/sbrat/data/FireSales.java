package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tells you in chat when a fire sale starts (Hypixel public fire sale endpoint). */
public final class FireSales {
	private static final Set<String> announced = new HashSet<>();
	private static volatile long lastFetch;
	private static final AtomicBoolean fetching = new AtomicBoolean();

	private FireSales() {}

	public static void tick() {
		if (!SkyToolsConfig.get().misc.fireSaleNotify || !SkyblockState.inSkyblock()) return;
		if (System.currentTimeMillis() - lastFetch > 10 * 60_000L) refresh();
	}

	private static void refresh() {
		if (!fetching.compareAndSet(false, true)) return;
		lastFetch = System.currentTimeMillis();
		Http.get(Http.Endpoints.FIRESALES)
				.thenAccept(body -> {
					JsonObject root = JsonParser.parseString(body).getAsJsonObject();
					if (!root.has("sales")) return;
					long now = System.currentTimeMillis();
					for (JsonElement el : root.getAsJsonArray("sales")) {
						JsonObject sale = el.getAsJsonObject();
						String id = sale.get("item_id").getAsString();
						long start = sale.get("start").getAsLong();
						long end = sale.get("end").getAsLong();
						String key = id + "@" + start;
						if (end < now || !announced.add(key)) continue;
						String name = ItemRepo.displayName(id);
						String when = start <= now
								? "is live now, ends in " + Numbers.duration(end - now)
								: "starts in " + Numbers.duration(start - now);
						Notify.chatLater(Component.literal("Fire sale: ").withStyle(ChatFormatting.GOLD)
								.append(Component.literal(name).withStyle(ChatFormatting.YELLOW))
								.append(Component.literal(" (" + Numbers.full(sale.get("price").getAsDouble()) + " gems, "
										+ Numbers.full(sale.get("amount").getAsDouble()) + " available) " + when)
										.withStyle(ChatFormatting.GRAY)));
					}
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Fire sale download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> fetching.set(false));
	}
}
