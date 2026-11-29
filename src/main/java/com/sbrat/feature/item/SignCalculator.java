package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.SignEditScreenAccessor;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

import java.util.Locale;

/**
 * Typing maths into a sign (Hypixel uses signs for custom bazaar amounts, auction prices, bank deposits…)
 * shows the answer above it, e.g. "1.5m*64" → "= 96,000,000". You type the number yourself.
 */
public final class SignCalculator {
	private SignCalculator() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractSignEditScreen sign)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (!SkyToolsConfig.get().items.signCalculator || !SkyblockState.inSkyblock()) return;
				String result = preview(((SignEditScreenAccessor) sign).sbrat$messages()[0]);
				if (result == null) return;
				String text = "= " + result;
				int tw = mc.font.width(text);
				int x = (s.width - tw) / 2, y = 30;
				Theme.panel(g, x - 6, y - 4, tw + 12, 16, 0xF0151F18);
				Theme.outline(g, x - 6, y - 4, tw + 12, 16, Theme.withAlpha(Theme.GOOD, 0x99));
				g.text(mc.font, text, x, y, Theme.GOOD, false);
			});
		});
	}

	/** The answer to show for a sign's first line, or null if it's just a number / not maths. Public for the self-test. */
	public static String preview(String line) {
		if (line == null) return null;
		String t = line.trim().toLowerCase(Locale.ROOT);
		if (t.isEmpty() || !t.matches(".*([+\\-*/x^()]|\\d[kmbt]).*")) return null;
		Double v = InventorySearch.calculate(t);
		if (v == null || v.isNaN() || v.isInfinite()) return null;
		return Numbers.full(v) + (Math.abs(v) >= 1000 ? "  (" + Numbers.coins(v) + ")" : "");
	}
}
