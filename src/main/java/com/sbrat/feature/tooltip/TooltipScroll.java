package com.sbrat.feature.tooltip;

import com.sbrat.config.SkyToolsConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;

/**
 * State and input handling for {@link com.sbrat.mixin.GuiGraphicsExtractorMixin}.
 * The mixin asks {@link #computeOffset} how far to shift the current tooltip; scrolling the mouse
 * wheel over a too-tall tooltip changes that amount instead of scrolling the inventory.
 */
public final class TooltipScroll {
	private static final int STEP = 12;
	private static final int PADDING = 12;

	private static int scrollOffset;
	private static int maxOffset;
	private static boolean needsScroll;
	private static int lastKey = Integer.MIN_VALUE;

	private TooltipScroll() {}

	public static boolean enabled() {
		return SkyToolsConfig.get().items.scrollableTooltips;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			reset();
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
				if (!enabled() || !needsScroll || vertical == 0) return true;
				// wheel up (vertical > 0) moves toward the top, wheel down toward the bottom
				scrollOffset = clamp(scrollOffset - (int) Math.signum(vertical) * STEP, 0, maxOffset);
				return false; // consume so the inventory doesn't scroll too
			});
			ScreenEvents.remove(screen).register(s -> reset());
		});
	}

	private static void reset() {
		scrollOffset = 0;
		maxOffset = 0;
		needsScroll = false;
		lastKey = Integer.MIN_VALUE;
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/**
	 * @param contentHeight summed height of the tooltip's components
	 * @param screenHeight  current scaled screen height
	 * @param key           identity of the tooltip content, so a different tooltip starts at the top
	 * @return the y pixel offset to translate the tooltip by (0 or negative), 0 if it fits
	 */
	public static float computeOffset(int contentHeight, int screenHeight, int key) {
		int overflow = contentHeight + PADDING - screenHeight;
		if (overflow <= 0) {
			needsScroll = false;
			maxOffset = 0;
			scrollOffset = 0;
			return 0f;
		}
		needsScroll = true;
		maxOffset = overflow;
		if (key != lastKey) {
			scrollOffset = 0;
			lastKey = key;
		}
		scrollOffset = clamp(scrollOffset, 0, maxOffset);
		return -scrollOffset;
	}
}
