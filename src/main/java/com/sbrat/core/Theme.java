package com.sbrat.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * SB-Rat's colors and a few drawing helpers shared by the HUD and the settings screen. The colors come from
 * the theme picked in Settings › General ("Original" is SB-Rat's own look). Everything is flat: a window with
 * stepped pixel corners, lighter tiles on it, and the accent only on what's on, selected or the main button.
 */
public final class Theme {
	private Theme() {}

	/**
	 * name, a short description, accent, second accent (gradients run from one to the other), window, sidebar,
	 * row, row hover, HUD background.
	 */
	private record Palette(String name, String blurb, int accent, int second, int bg, int side, int row, int hover, int hud) {}

	private static final java.util.List<Palette> THEMES = java.util.List.of(
			new Palette("Original", "slate blue tiles with a peach accent, SB-Rat's own look", 0xFFFF9D7A, 0xFFFFD07A, 0xFF1A2233, 0xFF0F1522, 0xFF202A3D, 0xFF27334A, 0xEB1A2233),
			new Palette("Violet", "violet and teal on near-black, the look before tiles", 0xFF8C6CFF, 0xFF4FD1C5, 0xF0111118, 0xF00B0B10, 0xFF1A1A24, 0xFF242433, 0xB80C0C14),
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

	public static int ACCENT, ACCENT_DIM, TEAL, BG, BG_SIDE, ROW, ROW_HOVER, HUD_BG;
	/** The window, a tile on it, a tile that's off, a button on a tile, an empty bar, and the darkest strip (footers). */
	public static int WINDOW, TILE, TILE_HOVER, TILE_OFF, BUTTON, BUTTON_HOVER, TRACK, FOOT;
	/** Text on top of the accent color. */
	public static int ON_ACCENT;
	public static final int GOOD = 0xFF7FE0B0;
	public static final int BAD = 0xFFFF9A9A;
	public static final int WARN = 0xFFFFD07A;
	public static final int GOLD = 0xFFFFD07A;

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
		HUD_BG = 0xEB000000 | (p.hud() & 0x00FFFFFF);
		WINDOW = 0xFF000000 | p.bg();
		TILE = p.hover();
		TILE_OFF = p.row();
		TILE_HOVER = mix(TILE, 0xFFFFFFFF, 0.05f);
		BUTTON = mix(TILE, 0xFFC8DAFF, 0.13f);
		BUTTON_HOVER = mix(TILE, 0xFFC8DAFF, 0.24f);
		TRACK = mix(TILE, 0xFFC8DAFF, 0.16f);
		FOOT = 0xFF000000 | p.side();
		ON_ACCENT = luminance(ACCENT) > 0.4f ? mix(ACCENT, 0xFF000000, 0.82f) : 0xFFFFFFFF;
		TEXT = mix(0xFFF2F5FA, p.accent(), 0.02f);
		MUTED = mix(0xFFB4C0D4, p.accent(), 0.05f);
		FAINT = mix(0xFF8593AB, p.accent(), 0.05f);
	}

	private static float luminance(int c) {
		return (0.299f * ((c >> 16) & 0xFF) + 0.587f * ((c >> 8) & 0xFF) + 0.114f * (c & 0xFF)) / 255f;
	}

	/** A window: flat, with corners cut in pixel steps and a plain shadow under it. */
	public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		stepped(g, x - 1, y, w + 2, h + 2, 0x30000000);
		stepped(g, x - 3, y + 1, w + 6, h + 4, 0x18000000);
		stepped(g, x, y, w, h, WINDOW);
	}

	/** A filled box whose corners are cut in three pixel steps. */
	public static void stepped(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x + 4, y, x + w - 4, y + 1, color);
		g.fill(x + 2, y + 1, x + w - 2, y + 2, color);
		g.fill(x + 1, y + 2, x + w - 1, y + 4, color);
		g.fill(x, y + 4, x + w, y + h - 4, color);
		g.fill(x + 1, y + h - 4, x + w - 1, y + h - 2, color);
		g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, color);
		g.fill(x + 4, y + h - 1, x + w - 4, y + h, color);
	}

	/** A plain 1px dividing line. */
	public static void accentLine(GuiGraphicsExtractor g, int x, int y, int w) {
		g.fill(x, y, x + w, y + 1, LINE);
	}

	/** The main button look: the accent color. Write on it in {@link #ON_ACCENT}. */
	public static void accentButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover) {
		soft(g, x, y, w, h, hover ? mix(ACCENT, 0xFFFFFFFF, 0.2f) : ACCENT);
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

	/** A HUD box: one flat, almost solid tile, so text stays readable over the world. */
	public static void hudBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		soft(g, x, y, w, h, HUD_BG);
	}

	/** The thin line under a HUD box's title. */
	public static void hudHeader(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x + 4, y + h, x + w - 4, y + h + 1, LINE);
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
