package com.sbrat.feature.tooltip;

import com.sbrat.config.SkyToolsConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.List;

/**
 * Keeps a tall tooltip inside the screen by showing only the window of lines that fit, and slides that
 * window as you scroll — so the box stays put and the text scrolls inside it. Used by
 * {@link com.sbrat.mixin.GuiGraphicsExtractorMixin}.
 */
public final class TooltipScroll {
	private static final int MARGIN = 10;   // keep a little space above and below the tooltip
	private static final int GAP = 2;       // approximate spacing between tooltip lines

	/** Scroll position, in lines from the top. */
	private static int scrollLines;
	private static int maxScrollLines;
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
				// wheel up (vertical > 0) -> up a line; wheel down -> down a line
				scrollLines = clamp(scrollLines - (int) Math.signum(vertical), 0, maxScrollLines);
				return false; // consume so the inventory doesn't scroll too
			});
			ScreenEvents.remove(screen).register(s -> reset());
		});
	}

	private static void reset() {
		scrollLines = 0;
		maxScrollLines = 0;
		needsScroll = false;
		lastKey = Integer.MIN_VALUE;
	}

	private static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/**
	 * The sub-list of lines to actually draw. If the whole tooltip fits, returns it unchanged; otherwise a
	 * window starting at the current scroll position, as many lines as fit on screen.
	 */
	public static List<ClientTooltipComponent> window(List<ClientTooltipComponent> all, Font font, int screenHeight) {
		int n = all.size();
		int[] h = new int[n];
		int total = 0;
		for (int i = 0; i < n; i++) {
			h[i] = all.get(i).getHeight(font) + GAP;
			total += h[i];
		}
		int budget = screenHeight - 2 * MARGIN;
		if (total <= budget) {
			needsScroll = false;
			maxScrollLines = 0;
			scrollLines = 0;
			return all;
		}
		needsScroll = true;

		// How many lines fit counting from the bottom -> the furthest we can scroll.
		int fitFromBottom = 0;
		int acc = 0;
		for (int i = n - 1; i >= 0; i--) {
			acc += h[i];
			if (acc > budget && fitFromBottom > 0) break;
			fitFromBottom++;
		}
		maxScrollLines = Math.max(0, n - fitFromBottom);

		int key = n * 31 + total;
		if (key != lastKey) {
			scrollLines = 0;
			lastKey = key;
		}
		scrollLines = clamp(scrollLines, 0, maxScrollLines);

		// Build the window downward from scrollLines until the budget is used.
		int start = scrollLines;
		int used = 0;
		int end = start;
		while (end < n) {
			int next = used + h[end];
			if (next > budget && end > start) break;
			used = next;
			end++;
		}
		return all.subList(start, end);
	}
}
