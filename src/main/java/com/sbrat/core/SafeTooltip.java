package com.sbrat.core;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;

/**
 * Registers a tooltip callback that can't crash the game. Tooltips are built every frame from item lore the
 * server sends, so one odd item must never take the whole client down: a failing callback is skipped for that
 * tooltip and logged once.
 */
public final class SafeTooltip {
	private SafeTooltip() {}

	public static void register(ItemTooltipCallback callback) {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			try {
				callback.getTooltip(stack, context, flag, lines);
			} catch (RuntimeException e) {
				ErrorLog.once("Tooltip helper " + callback.getClass().getName(), e);
			}
		});
	}
}
