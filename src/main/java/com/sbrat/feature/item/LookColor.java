package com.sbrat.feature.item;

/** Colors for item looks: reading them, the color picker's hue / saturation / brightness, and dyes that change over time. */
public final class LookColor {
	private LookColor() {}

	/**
	 * How many colors a changing dye goes through. The game keeps a picture of every item icon it draws, one per color,
	 * so a dye steps through a fixed set of colors and never makes new ones.
	 */
	private static final int FADE_STEPS = 32, RAINBOW_STEPS = 72;
	private static final long FADE_MS = 4_000, RAINBOW_MS = 6_000;

	/** "#55ffaa" / "55FFAA" -> 0x55FFAA, or -1. */
	public static int parse(String text) {
		String t = text.trim();
		if (t.startsWith("#")) t = t.substring(1);
		if (!t.matches("[0-9a-fA-F]{6}")) return -1;
		return Integer.parseInt(t, 16);
	}

	public static String hex(int rgb) {
		return String.format("#%06X", rgb & 0xFFFFFF);
	}

	/** Hue, saturation and brightness (each 0 to 1) to 0xRRGGBB. */
	public static int rgb(float h, float s, float v) {
		float part = (h - (float) Math.floor(h)) * 6;
		int i = (int) part;
		float f = part - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		return switch (i) {
			case 0 -> pack(v, t, p);
			case 1 -> pack(q, v, p);
			case 2 -> pack(p, v, t);
			case 3 -> pack(p, q, v);
			case 4 -> pack(t, p, v);
			default -> pack(v, p, q);
		};
	}

	/** 0xRRGGBB to {hue, saturation, brightness}. */
	public static float[] hsv(int rgb) {
		float r = (rgb >> 16 & 0xFF) / 255f, g = (rgb >> 8 & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
		float max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b));
		float h = d == 0 ? 0 : max == r ? (g - b) / d : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
		return new float[]{(h < 0 ? h + 6 : h) / 6, max == 0 ? 0 : d / max, max};
	}

	private static int pack(float r, float g, float b) {
		return Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}

	/** The color a dye has at {@code ms}, or -1 for no dye. Styles: "" (stays the same), "fade" (to another color and back), "rainbow". */
	public static int dye(String style, int from, int to, long ms) {
		if (style.equals("rainbow")) return rgb((float) (Math.floorMod(ms, RAINBOW_MS) * RAINBOW_STEPS / RAINBOW_MS) / RAINBOW_STEPS, 0.8f, 1);
		if (from < 0 || !style.equals("fade") || to < 0) return from < 0 ? -1 : from & 0xFFFFFF;
		int step = (int) (Math.floorMod(ms, FADE_MS) * FADE_STEPS * 2 / FADE_MS); // there, then back
		float t = (step < FADE_STEPS ? step : FADE_STEPS * 2 - step) / (float) FADE_STEPS;
		return mix(from >> 16, to >> 16, t) << 16 | mix(from >> 8, to >> 8, t) << 8 | mix(from, to, t);
	}

	private static int mix(int a, int b, float t) {
		return Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
	}
}
