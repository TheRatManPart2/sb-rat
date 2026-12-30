package com.sbrat.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/**
 * SB-Rat's colors and the boxes everything is drawn on. The colors come from the theme picked in Settings › General
 * ("Original" is SB-Rat's own look). The rules: flat colors, 1px edges, square corners with one pixel cut off like the
 * game's own buttons, and one accent, which is only used for what's on, selected or the main button.
 */
public final class Theme {
	private Theme() {}

	/** Everything else is worked out from the accent and the window's color. */
	private record Palette(String name, String blurb, int accent, int window) {}

	private static final List<Palette> THEMES = List.of(
			new Palette("Original", "violet, SB-Rat's own look", 0xFF8C6CFF, 0xFF111118),
			new Palette("Ocean", "deep blue", 0xFF5AA2F5, 0xFF121A25),
			new Palette("Forest", "moss green", 0xFF6CC481, 0xFF141C16),
			new Palette("Ember", "orange", 0xFFF0915A, 0xFF1E1614),
			new Palette("Rose", "pink", 0xFFF07FB0, 0xFF1D151B),
			new Palette("Mono", "greys, no color", 0xFFC9C9C9, 0xFF181818),
			new Palette("Midnight", "navy", 0xFF7C8CFA, 0xFF0F1222),
			new Palette("Aurora", "mint green", 0xFF52D6A4, 0xFF101B1D),
			new Palette("Sunset", "coral", 0xFFF58468, 0xFF1F141A),
			new Palette("Sakura", "cherry blossom", 0xFFF5A8CB, 0xFF1C171B),
			new Palette("Frost", "ice blue", 0xFF9BD3F2, 0xFF131A20),
			new Palette("Royal", "gold on purple", 0xFFEFC062, 0xFF191521));

	/** The color of what's on or selected. */
	public static int ACCENT;
	/** The main button, and the text on it: white on a darker accent, near black on a light one. */
	public static int MAIN, ON_MAIN;
	/** A window, its darker header and sidebar, a box on it (fields, buttons), the same hovered, and an empty bar or slot. */
	public static int WINDOW, SIDE, ROW, ROW_HOVER, TRACK;
	/** The edge of a window or button, and the quieter lines between parts. */
	public static int EDGE, LINE;
	/** Behind HUD boxes; the world shines through. */
	public static int HUD_BG;
	public static int TEXT, MUTED, FAINT;
	public static final int GOOD = 0xFF6FD08C;
	public static final int BAD = 0xFFF0706A;
	public static final int WARN = 0xFFF2C14E;
	/** Coins. */
	public static final int GOLD = 0xFFFFB938;

	private static String blurb = "";

	static {
		apply("Original");
	}

	public static List<String> names() {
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
		int brightness = ((ACCENT >> 16 & 0xFF) * 299 + (ACCENT >> 8 & 0xFF) * 587 + (ACCENT & 0xFF) * 114) / 1000;
		MAIN = brightness < 140 ? mix(ACCENT, 0xFF000000, 0.14f) : ACCENT;
		ON_MAIN = brightness < 140 ? 0xFFFFFFFF : mix(ACCENT, 0xFF000000, 0.86f);
		WINDOW = p.window();
		int light = mix(0xFFFFFFFF, p.accent(), 0.12f);
		SIDE = mix(WINDOW, 0xFF000000, 0.24f);
		TRACK = mix(WINDOW, 0xFF000000, 0.42f);
		ROW = mix(WINDOW, light, 0.07f);
		ROW_HOVER = mix(WINDOW, light, 0.13f);
		LINE = mix(WINDOW, light, 0.10f);
		EDGE = mix(WINDOW, light, 0.24f);
		HUD_BG = withAlpha(mix(WINDOW, 0xFF000000, 0.45f), 0xA8);
		TEXT = mix(0xFFF0F0F0, p.accent(), 0.03f);
		MUTED = mix(0xFFAEAEB4, p.accent(), 0.06f);
		FAINT = mix(0xFF88888F, p.accent(), 0.08f);
	}

	/** A window with the darker header along its top. */
	public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		outline(g, x - 1, y - 1, w + 2, h + 2, 0x90000000); // so it stands out from a bright world
		panel(g, x, y, w, h, WINDOW);
		g.fill(x + 1, y + 1, x + w - 1, y + Ui.HEADER - 1, SIDE);
		g.fill(x + 1, y + Ui.HEADER - 1, x + w - 1, y + Ui.HEADER, LINE);
		outline(g, x, y, w, h, EDGE);
	}

	/** A box without a header, for lists and pages that lie straight on the darkened world. */
	public static void sheet(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panel(g, x, y, w, h, WINDOW);
		outline(g, x, y, w, h, EDGE);
	}

	/** Behind a HUD box: see-through and flat, so text stays readable without covering the world. */
	public static void hudBox(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panel(g, x, y, w, h, HUD_BG);
	}

	/** A filled box with one pixel cut off each corner. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 2 || h <= 2) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		// the big part last: the game quickly finds the spot for something that lies inside the last thing drawn
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + w, y + h - 1, color);
	}

	/** A 1px outline that follows {@link #panel}'s corners. */
	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x + 1, y, x + w - 1, y + 1, color);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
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
