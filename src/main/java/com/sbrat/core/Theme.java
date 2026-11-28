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
	public static final int HUD_BG = 0x9A0D0D14;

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

	/** HUD box: dark translucent panel with a thin accent line on the left. */
	public static void hudBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panel(g, x, y, w, h, HUD_BG);
		g.fill(x, y + 2, x + 1, y + h - 2, (ACCENT & 0x00FFFFFF) | 0xCC000000);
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
