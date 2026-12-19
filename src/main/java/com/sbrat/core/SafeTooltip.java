package com.sbrat.core;

import com.sbrat.SkyTools;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registers a tooltip callback that can't crash the game. Tooltips are built every frame from item lore the
 * server sends, so one odd item must never take the whole client down: a failing callback is skipped for that
 * tooltip and logged once.
 */
public final class SafeTooltip {
	private static final Set<String> reported = ConcurrentHashMap.newKeySet();

	private SafeTooltip() {}

	public static void register(ItemTooltipCallback callback) {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			try {
				callback.getTooltip(stack, context, flag, lines);
			} catch (RuntimeException e) {
				String where = callback.getClass().getName();
				if (reported.add(where)) SkyTools.LOGGER.error("Tooltip helper {} failed (logged once)", where, e);
			}
		});
	}
}
