package com.sbrat.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * SB-Rat's colors and a few drawing helpers shared by the HUD and the settings screen. The colors come from
 * the theme picked in Settings › General ("Original" is SB-Rat's own look).
 */
public final class Theme {
	private Theme() {}

	/** name, accent, second accent, window, sidebar, row, row hover, HUD background. */
	private record Palette(String name, int accent, int second, int bg, int side, int row, int hover, int hud) {}

	private static final java.util.List<Palette> THEMES = java.util.List.of(
			new Palette("Original", 0xFF8C6CFF, 0xFF4FD1C5, 0xF0111118, 0xF00B0B10, 0xFF1A1A24, 0xFF242433, 0xB80C0C14),
			new Palette("Ocean", 0xFF4C9AFF, 0xFF5EE6D0, 0xF00E141E, 0xF0090D15, 0xFF16202D, 0xFF1F2C3E, 0xB80A111B),
			new Palette("Forest", 0xFF5CCB7A, 0xFFE6C35C, 0xF00F1510, 0xF00A0E0A, 0xFF18221A, 0xFF213024, 0xB80B110C),
			new Palette("Ember", 0xFFFF8A4C, 0xFFFFD166, 0xF0161010, 0xF00F0A0A, 0xFF241A18, 0xFF302320, 0xB8130C0B),
			new Palette("Rose", 0xFFFF6FAE, 0xFF9B8CFF, 0xF0161016, 0xF00F0A0F, 0xFF231A23, 0xFF30232F, 0xB8130B12),
			new Palette("Mono", 0xFFB8B8C8, 0xFFFFFFFF, 0xF0101010, 0xF00A0A0A, 0xFF1C1C1C, 0xFF282828, 0xB80C0C0C));

	public static int ACCENT, ACCENT_DIM, TEAL, BG, BG_SIDE, ROW, ROW_HOVER, HUD_BG, HUD_HEADER;
	public static final int GOOD = 0xFF55D88A;
	public static final int BAD = 0xFFFF6B6B;
	public static final int WARN = 0xFFFFC857;

	public static final int TEXT = 0xFFECECF4;
	public static final int MUTED = 0xFF9A9AB2;
	public static final int FAINT = 0xFF5E5E74;
	public static final int LINE = 0x22FFFFFF;

	static {
		apply("Original");
	}

	public static java.util.List<String> names() {
		return THEMES.stream().map(Palette::name).toList();
	}

	/** Switches to a theme by name (unknown names get the original look). */
	public static void apply(String name) {
		Palette p = THEMES.stream().filter(t -> t.name().equalsIgnoreCase(name)).findFirst().orElse(THEMES.getFirst());
		ACCENT = p.accent();
		ACCENT_DIM = mix(p.accent(), 0xFF000000, 0.45f);
		TEAL = p.second();
		BG = p.bg();
		BG_SIDE = p.side();
		ROW = p.row();
		ROW_HOVER = p.hover();
		HUD_BG = p.hud();
		HUD_HEADER = 0x40000000 | (ACCENT & 0x00FFFFFF);
	}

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
