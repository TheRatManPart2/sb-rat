package com.sbrat.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * SB-Rat's colors and a few drawing helpers shared by the HUD and the settings screen. The colors come from
 * the theme picked in Settings › General ("Original" is SB-Rat's own look).
 */
public final class Theme {
	private Theme() {}

	/**
	 * name, a short description, accent, second accent (gradients run from one to the other), window, sidebar,
	 * row, row hover, HUD background.
	 */
	private record Palette(String name, String blurb, int accent, int second, int bg, int side, int row, int hover, int hud) {}

	private static final java.util.List<Palette> THEMES = java.util.List.of(
			new Palette("Original", "violet into teal, SB-Rat's own look", 0xFF8C6CFF, 0xFF4FD1C5, 0xF0111118, 0xF00B0B10, 0xFF1A1A24, 0xFF242433, 0xB80C0C14),
			new Palette("Ocean", "deep blue with a sea-green shimmer", 0xFF4C9AFF, 0xFF5EE6D0, 0xF00E141E, 0xF0090D15, 0xFF16202D, 0xFF1F2C3E, 0xB80A111B),
			new Palette("Forest", "moss green with golden light", 0xFF5CCB7A, 0xFFE6C35C, 0xF00F1510, 0xF00A0E0A, 0xFF18221A, 0xFF213024, 0xB80B110C),
			new Palette("Ember", "warm orange fading to gold", 0xFFFF8A4C, 0xFFFFD166, 0xF0161010, 0xF00F0A0A, 0xFF241A18, 0xFF302320, 0xB8130C0B),
			new Palette("Rose", "pink into lavender", 0xFFFF6FAE, 0xFF9B8CFF, 0xF0161016, 0xF00F0A0F, 0xFF231A23, 0xFF30232F, 0xB8130B12),
			new Palette("Mono", "clean greys, no color", 0xFFB8B8C8, 0xFFFFFFFF, 0xF0101010, 0xF00A0A0A, 0xFF1C1C1C, 0xFF282828, 0xB80C0C0C),
			new Palette("Midnight", "inky navy with electric cyan", 0xFF5B6CFF, 0xFF38E1FF, 0xF00A0C1A, 0xF0060812, 0xFF131733, 0xFF1C2147, 0xB8080A18),
			new Palette("Aurora", "northern lights, green into violet", 0xFF3EE6A0, 0xFFB57CFF, 0xF00B1416, 0xF0070E10, 0xFF132226, 0xFF1B2F34, 0xB8091214),
			new Palette("Sunset", "coral into a purple dusk", 0xFFFF7A59, 0xFFC86BFF, 0xF0170E14, 0xF0100A0E, 0xFF261821, 0xFF33202C, 0xB8140B11),
			new Palette("Sakura", "cherry blossom pink on soft green", 0xFFFF9CC8, 0xFF9EE6A8, 0xF0151114, 0xF00E0B0E, 0xFF221B21, 0xFF2F252D, 0xB8120E11),
			new Palette("Frost", "icy blue and snow white", 0xFF8FD3FF, 0xFFE8F6FF, 0xF00D1319, 0xF0080C11, 0xFF172029, 0xFF212D39, 0xB80A1016),
			new Palette("Royal", "rich gold on deep purple", 0xFFFFC857, 0xFFA77BFF, 0xF012101A, 0xF00C0A12, 0xFF1E1A2A, 0xFF2A2439, 0xB80F0C16));

	public static int ACCENT, ACCENT_DIM, TEAL, BG, BG_SIDE, ROW, ROW_HOVER, HUD_BG, HUD_HEADER;
	/** The window's gradient (top and bottom), and the header's (left and right). */
	public static int BG_TOP, BG_BOTTOM, HEADER_FROM, HEADER_TO;
	public static final int GOOD = 0xFF55D88A;
	public static final int BAD = 0xFFFF6B6B;
	public static final int WARN = 0xFFFFC857;

	/** Text colors, very slightly tinted toward the theme's accent so each theme feels like one piece. */
	public static int TEXT = 0xFFECECF4;
	public static int MUTED = 0xFF9A9AB2;
	public static int FAINT = 0xFF5E5E74;
	public static final int LINE = 0x22FFFFFF;

	private static String blurb = "";

	static {
		apply("Original");
	}

	public static java.util.List<String> names() {
		return THEMES.stream().map(Palette::name).toList();
	}

	/** A few words about the current theme, for the settings screen. */
	public static String blurb() {
		return blurb;
	}

	/** Switches to a theme by name (unknown names get the original look). */
	public static void apply(String name) {
		Palette p = THEMES.stream().filter(t -> t.name().equalsIgnoreCase(name)).findFirst().orElse(THEMES.getFirst());
		blurb = p.blurb();
		ACCENT = p.accent();
		ACCENT_DIM = mix(p.accent(), 0xFF000000, 0.45f);
		TEAL = p.second();
		BG = p.bg();
		BG_SIDE = p.side();
		ROW = p.row();
		ROW_HOVER = p.hover();
		HUD_BG = p.hud();
		HUD_HEADER = 0x40000000 | (ACCENT & 0x00FFFFFF);
		// a faint wash of the accent at the top of the window, the second color at the bottom
		BG_TOP = (p.bg() & 0xFF000000) | (mix(p.bg(), p.accent(), 0.07f) & 0x00FFFFFF);
		BG_BOTTOM = (p.bg() & 0xFF000000) | (mix(p.bg(), p.second(), 0.035f) & 0x00FFFFFF);
		HEADER_FROM = (p.side() & 0xFF000000) | (mix(p.side(), p.accent(), 0.16f) & 0x00FFFFFF);
		HEADER_TO = (p.side() & 0xFF000000) | (mix(p.side(), p.second(), 0.06f) & 0x00FFFFFF);
		TEXT = mix(0xFFECECF4, p.accent() | 0xFF000000, 0.04f);
		MUTED = mix(0xFF9A9AB2, p.accent() | 0xFF000000, 0.10f);
		FAINT = mix(0xFF5E5E74, p.accent() | 0xFF000000, 0.12f);
	}

	/**
	 * A themed window: a soft layered shadow, a body that fades from the accent's tint at the top to the second
	 * color's at the bottom, a thin highlight along the top edge and a hairline border.
	 */
	public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panel(g, x - 4, y - 2, w + 8, h + 8, 0x14000000);
		panel(g, x - 3, y - 1, w + 6, h + 6, 0x1C000000);
		panel(g, x - 1, y, w + 2, h + 3, 0x30000000);
		panel(g, x - 2, y - 2, w + 4, h + 4, withAlpha(ACCENT, 0x10)); // the faintest glow in the accent color
		panel(g, x, y, w, h, BG_BOTTOM);
		vgrad(g, x + 1, y + 1, w - 2, h - 2, BG_TOP, BG_BOTTOM);
		outline(g, x, y, w, h, 0x30FFFFFF);
		hgrad(g, x + 2, y, w - 4, 1, withAlpha(ACCENT, 0x70), withAlpha(TEAL, 0x30));
	}

	/** A 1px line that runs from the accent into the second color and fades out. */
	public static void accentLine(GuiGraphicsExtractor g, int x, int y, int w) {
		int half = w / 2;
		hgrad(g, x, y, half, 1, withAlpha(ACCENT, 0xCC), withAlpha(mix(ACCENT, TEAL, 0.5f), 0x99));
		hgrad(g, x + half, y, w - half, 1, withAlpha(mix(ACCENT, TEAL, 0.5f), 0x99), withAlpha(TEAL, 0x00));
	}

	/** The main button look: an accent-to-second gradient with a light top edge. */
	public static void accentButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover) {
		int from = hover ? mix(ACCENT, 0xFFFFFFFF, 0.15f) : ACCENT;
		int to = hover ? mix(mix(ACCENT, TEAL, 0.45f), 0xFFFFFFFF, 0.15f) : mix(ACCENT, TEAL, 0.45f);
		panel(g, x, y, w, h, from);
		hgrad(g, x + 1, y + 1, w - 2, h - 2, from, to);
		g.fill(x + 1, y, x + w - 1, y + 1, withAlpha(0xFFFFFFFF, hover ? 0x70 : 0x45));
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

	/** A filled box with 2px-rounded corners (a softer, glassier corner than {@link #panel}). */
	public static void soft(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 4 || h <= 4) {
			panel(g, x, y, w, h, color);
			return;
		}
		g.fill(x + 2, y, x + w - 2, y + 1, color);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
		g.fill(x, y + 2, x + w, y + h - 2, color);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
	}

	/** A 1px outline that follows {@link #soft}'s rounded corners. */
	public static void softOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 4 || h <= 4) {
			outline(g, x, y, w, h, color);
			return;
		}
		g.fill(x + 2, y, x + w - 2, y + 1, color);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
		g.fill(x, y + 2, x + 1, y + h - 2, color);
		g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
		g.fill(x + 1, y + 1, x + 2, y + 2, color);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
		g.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
		g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
	}

	/**
	 * Frosted glass: a soft shadow, a translucent body tinted faintly with the accent, a white sheen across the
	 * top half, a light rim along the top edge and a thin hairline border. Used by HUD boxes, the scoreboard
	 * and the tab list.
	 */
	public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h, int body) {
		soft(g, x - 1, y, w + 2, h + 2, 0x16000000);
		soft(g, x, y + 1, w, h + 1, 0x22000000);
		soft(g, x, y, w, h, body);
		if (h > 6) vgrad(g, x + 1, y + 1, w - 2, Math.max(2, Math.min(h / 2, 16)), 0x14FFFFFF, 0x00FFFFFF);
		softOutline(g, x, y, w, h, 0x24FFFFFF);
		g.fill(x + 2, y, x + w - 2, y + 1, 0x40FFFFFF);
	}

	/** HUD box: frosted glass over the theme's HUD tint. */
	public static void hudBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		glass(g, x, y, w, h, (HUD_BG & 0xFF000000) | (mix(HUD_BG, ACCENT, 0.06f) & 0x00FFFFFF));
	}

	/**
	 * A HUD box's title underline: a soft glow in the accent that's brightest in the middle and fades out at
	 * both ends.
	 */
	public static void hudHeader(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		glowLine(g, x + 3, y + h, w - 6);
	}

	/** A 1px line that's brightest (accent into second color) in the middle and fades out at both ends. */
	public static void glowLine(GuiGraphicsExtractor g, int x, int y, int w) {
		if (w <= 1) return;
		int half = w / 2;
		int mid = mix(ACCENT, TEAL, 0.5f);
		hgrad(g, x, y, half, 1, withAlpha(ACCENT, 0x00), withAlpha(mid, 0xB0));
		hgrad(g, x + half, y, w - half, 1, withAlpha(mid, 0xB0), withAlpha(TEAL, 0x00));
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
