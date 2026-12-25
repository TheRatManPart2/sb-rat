package com.sbrat.feature.tooltip;

import com.sbrat.config.SkyToolsConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps a tall tooltip inside the screen: the item name stays pinned at the top, and only the lines that
 * fit are shown below it. Scrolling slides that window, so the box stays put and the text scrolls inside
 * it. Hold Shift to scroll faster. Used by {@link com.sbrat.mixin.GuiGraphicsExtractorMixin}.
 */
public final class TooltipScroll {
	private static final int MARGIN = 8;    // keep a little space above and below the tooltip
	private static final int PADDING = 8;   // tooltip border + inner padding (top + bottom)
	private static final int TITLE_GAP = 2; // vanilla adds this under the first line

	/** Scroll position, in lines from the top of the body. */
	private static int scrollLines;
	private static int maxScrollLines;
	private static boolean needsScroll;
	private static int lastKey = Integer.MIN_VALUE;
	/** A too-tall tooltip drawn longer ago than this isn't on screen any more. */
	private static final long GONE_AFTER_MS = 250;
	private static long drawnAt;

	private TooltipScroll() {}

	/** Whether the wheel belongs to a tooltip now. Once it's gone, the screen (chat, a list) scrolls again. */
	public static boolean takesWheel() {
		return enabled() && needsScroll && System.currentTimeMillis() - drawnAt < GONE_AFTER_MS;
	}

	public static boolean enabled() {
		return SkyToolsConfig.get().items.scrollableTooltips;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			reset();
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> {
				if (vertical == 0 || !takesWheel()) return true;
				int step = Minecraft.getInstance().hasShiftDown() ? 5 : 1;
				// wheel up (vertical > 0) -> towards the top; wheel down -> further down
				scrollLines = clamp(scrollLines - (int) Math.signum(vertical) * step, 0, maxScrollLines);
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
	 * The lines to actually draw. If the whole tooltip fits, returns it unchanged; otherwise the pinned title
	 * followed by the window of body lines starting at the scroll position.
	 */
	public static List<ClientTooltipComponent> window(List<ClientTooltipComponent> all, Font font, int screenHeight) {
		int n = all.size();
		int[] h = new int[n];
		int total = TITLE_GAP + PADDING;
		for (int i = 0; i < n; i++) {
			h[i] = all.get(i).getHeight(font);
			total += h[i];
		}
		int budget = screenHeight - 2 * MARGIN;
		if (total <= budget || n < 3) {
			needsScroll = false;
			maxScrollLines = 0;
			scrollLines = 0;
			return all;
		}
		needsScroll = true;
		drawnAt = System.currentTimeMillis();

		int bodyBudget = Math.max(font.lineHeight + 1, budget - PADDING - h[0] - TITLE_GAP);
		int bodyCount = n - 1;

		// How many body lines fit counting from the bottom -> the furthest we can scroll.
		int fitFromBottom = 0;
		int acc = 0;
		for (int i = n - 1; i >= 1; i--) {
			acc += h[i];
			if (acc > bodyBudget && fitFromBottom > 0) break;
			fitFromBottom++;
		}
		maxScrollLines = Math.max(0, bodyCount - fitFromBottom);

		int key = n * 31 + total;
		if (key != lastKey) {
			scrollLines = 0;
			lastKey = key;
		}
		scrollLines = clamp(scrollLines, 0, maxScrollLines);

		// Build the window downward from the scroll position until the budget is used.
		int start = 1 + scrollLines;
		int used = 0;
		int end = start;
		while (end < n) {
			int next = used + h[end];
			if (next > bodyBudget && end > start) break;
			used = next;
			end++;
		}

		List<ClientTooltipComponent> out = new ArrayList<>(end - start + 1);
		out.add(all.get(0));
		out.addAll(all.subList(start, end));
		return out;
	}
}
