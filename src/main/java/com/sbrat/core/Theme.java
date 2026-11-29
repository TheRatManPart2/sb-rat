package com.sbrat.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** SB-Rat's colors and a few drawing helpers shared by the HUD and the settings screen. */
public final class Theme {
	private Theme() {}

	public static final int ACCENT = 0xFF8C6CFF;      // rat purple
	public static final int ACCENT_DIM = 0xFF5B4799;
	public static final int TEAL = 0xFF4FD1C5;
	public static final int GOOD = 0xFF55D88A;
	public static final int BAD = 0xFFFF6B6B;
	public static final int WARN = 0xFFFFC857;

	public static final int TEXT = 0xFFECECF4;
	public static final int MUTED = 0xFF9A9AB2;
	public static final int FAINT = 0xFF5E5E74;

	public static final int BG = 0xF0111118;         // window
	public static final int BG_SIDE = 0xF00B0B10;    // sidebar
	public static final int ROW = 0xFF1A1A24;
	public static final int ROW_HOVER = 0xFF242433;
	public static final int LINE = 0x22FFFFFF;
	public static final int HUD_BG = 0xB80C0C14;
	public static final int HUD_HEADER = 0x40000000 | (ACCENT & 0x00FFFFFF);

	/** A filled box with 1px-rounded corners. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 2 || h <= 2) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		g.fill(x + 1, y, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** A 1px outline with rounded corners. */
	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/**
	 * HUD box: a dark panel with a soft accent border, a bright purple-to-teal bar down the left and a glow
	 * line along the top, so boxes stand out against any background.
	 */
	public static void hudBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panel(g, x - 1, y - 1, w + 2, h + 2, 0x50000000);
		panel(g, x, y, w, h, HUD_BG);
		outline(g, x, y, w, h, withAlpha(ACCENT, 0x55));
		vgrad(g, x, y + 1, 2, h - 2, ACCENT, TEAL);
		hgrad(g, x + 2, y, w - 3, 1, withAlpha(ACCENT, 0xDD), withAlpha(TEAL, 0x00));
	}

	/** A tinted band behind a HUD box's title line. */
	public static void hudHeader(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		hgrad(g, x + 2, y + 1, w - 3, h, HUD_HEADER, withAlpha(ACCENT, 0x00));
	}

	/** Left-to-right gradient (drawn in thin strips). */
	public static void hgrad(GuiGraphicsExtractor g, int x, int y, int w, int h, int from, int to) {
		if (w <= 0 || h <= 0) return;
		int step = Math.max(1, w / 24);
		for (int i = 0; i < w; i += step) {
			int end = Math.min(w, i + step);
			g.fill(x + i, y, x + end, y + h, mix(from, to, w <= 1 ? 0 : (float) i / (w - 1)));
		}
	}

	/** Top-to-bottom gradient. */
	public static void vgrad(GuiGraphicsExtractor g, int x, int y, int w, int h, int from, int to) {
		if (w <= 0 || h <= 0) return;
		int step = Math.max(1, h / 24);
		for (int i = 0; i < h; i += step) {
			int end = Math.min(h, i + step);
			g.fill(x, y + i, x + w, y + end, mix(from, to, h <= 1 ? 0 : (float) i / (h - 1)));
		}
	}

	public static int withAlpha(int color, int alpha) {
		return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
	}

	/** Linear blend between two ARGB colors, t in 0..1. */
	public static int mix(int a, int b, float t) {
		t = Math.max(0, Math.min(1, t));
		int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
		int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
				| (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
	}
}
