package com.sbrat.core;

import com.sbrat.compat.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Smooth rounded boxes, rings, pills and circles. Minecraft can only fill whole boxes, so the corners come from sheets with
 * circles in every size (drawn by tools/make_ui_art.py), one sheet per GUI scale, laid exactly on the screen's pixels.
 */
public final class Shapes {
	private Shapes() {}

	/** Same as in tools/make_ui_art.py: the circles on a sheet, left to right, by width in GUI pixels. */
	private static final int[] SIZES = {2, 3, 4, 5, 6, 7, 8, 9, 10, 12, 14, 16};
	private static final int SCALES = 6, GAP = 2, SLOT = 17;
	private static final int BIGGEST = SIZES[SIZES.length - 1];
	private static final int TOTAL = java.util.Arrays.stream(SIZES).sum();
	private static final Identifier[] SHEETS = new Identifier[SCALES];
	private static final Identifier SHADOW = Identifier.fromNamespaceAndPath("sbrat", "textures/gui/ui/shadow.png");

	static {
		for (int i = 0; i < SCALES; i++) SHEETS[i] = Identifier.fromNamespaceAndPath("sbrat", "textures/gui/ui/shapes_" + (i + 1) + ".png");
	}

	/** The rows of a sheet. */
	private enum Style { FILL, THIN, THICK }

	/** Screen pixels per unit right now: the GUI scale times whatever the drawing is scaled by. */
	static float zoom(GuiGraphicsExtractor g) {
		var pose = g.pose();
		return (float) (Minecraft.getInstance().getWindow().getGuiScale() * Math.hypot(pose.m00(), pose.m01()));
	}

	private static int sheet(GuiGraphicsExtractor g) {
		return Math.max(1, Math.min(SCALES, Math.round(zoom(g))));
	}

	/** A filled box. {@code round} is how wide a corner's circle is, so twice the radius; it's cut down to fit the box. */
	public static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int round, int color) {
		int s = sheet(g);
		pixels(g, s, x * s, y * s, w * s, h * s, round, Style.FILL, color);
	}

	/** An outline inside the box's edge: a hairline, or 1 GUI pixel when {@code thick}. */
	public static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, int round, boolean thick, int color) {
		int s = sheet(g);
		pixels(g, s, x * s, y * s, w * s, h * s, round, thick ? Style.THICK : Style.THIN, color);
	}

	/** A circle whose left edge can sit between GUI pixels (knobs that slide). */
	public static void circle(GuiGraphicsExtractor g, float x, float y, int size, int color) {
		int s = sheet(g);
		pixels(g, s, Math.round(x * s), Math.round(y * s), size * s, size * s, size, Style.FILL, color);
	}

	/** A pill-shaped bar, filled up to {@code fraction} (0 to 1) of its width. */
	public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double fraction, int back, int color) {
		int s = sheet(g);
		pixels(g, s, x * s, y * s, w * s, h * s, h, Style.FILL, back);
		int fill = (int) Math.round(w * s * Math.max(0, Math.min(1, fraction)));
		if (fill <= 0) return;
		pixels(g, s, x * s, y * s, Math.max(h * s, fill), h * s, h, Style.FILL, color);
	}

	/** A rounded 17×17 item slot, in one piece because a screen can have hundreds. */
	public static void slot(GuiGraphicsExtractor g, int x, int y, int color) {
		int s = sheet(g), px = SLOT * s;
		g.pose().pushMatrix();
		g.pose().scale(1f / s, 1f / s);
		Compat.blit(g, SHEETS[s - 1], x * s, y * s, 0, 3 * (BIGGEST * s + GAP), px, px, px, px, sheetW(s), sheetH(s), color);
		g.pose().popMatrix();
	}

	private static int sheetW(int s) { return TOTAL * s + SIZES.length * GAP; }

	private static int sheetH(int s) { return 3 * (BIGGEST * s + GAP) + SLOT * s; }

	/** Everything below is in screen pixels. */
	private static void pixels(GuiGraphicsExtractor g, int s, int x, int y, int w, int h, int round, Style style, int color) {
		if (w <= 0 || h <= 0 || color >>> 24 == 0) return;
		int u = 0, size = 0, most = Math.min(round, Math.min(w, h) / s);
		for (int next : SIZES) {
			if (next > most) break;
			if (size > 0) u += size * s + GAP;
			size = next;
		}
		int line = style == Style.THIN ? Math.max(1, s / 2) : style == Style.THICK ? s : 0;
		int d = size * s, a = (d + 1) / 2, b = d - a; // the left and top corners get the odd pixel
		int v = style.ordinal() * (BIGGEST * s + GAP);
		g.pose().pushMatrix();
		g.pose().scale(1f / s, 1f / s);
		if (d > 0) {
			boolean narrow = w == d, flat = h == d;
			if (narrow && flat) {
				blit(g, s, x, y, u, v, d, d, color);
			} else if (flat) {
				blit(g, s, x, y, u, v, a, d, color);
				blit(g, s, x + w - b, y, u + a, v, b, d, color);
			} else if (narrow) {
				blit(g, s, x, y, u, v, d, a, color);
				blit(g, s, x, y + h - b, u, v + a, d, b, color);
			} else {
				blit(g, s, x, y, u, v, a, a, color);
				blit(g, s, x + w - b, y, u + a, v, b, a, color);
				blit(g, s, x, y + h - b, u, v + a, a, b, color);
				blit(g, s, x + w - b, y + h - b, u + a, v + a, b, b, color);
			}
		}
		if (style == Style.FILL) {
			fill(g, x + a, y, x + w - b, y + h, color);
			fill(g, x, y + a, x + a, y + h - b, color);
			fill(g, x + w - b, y + a, x + w, y + h - b, color);
		} else {
			int side = d > 0 ? 0 : line; // square corners: the sides stop short of the top and bottom lines
			fill(g, x + a, y, x + w - b, y + line, color);
			fill(g, x + a, y + h - line, x + w - b, y + h, color);
			fill(g, x, y + a + side, x + line, y + h - b - side, color);
			fill(g, x + w - line, y + a + side, x + w, y + h - b - side, color);
		}
		g.pose().popMatrix();
	}

	private static void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
		if (x1 > x0 && y1 > y0) g.fill(x0, y0, x1, y1, color);
	}

	private static void blit(GuiGraphicsExtractor g, int s, int x, int y, int u, int v, int w, int h, int color) {
		if (w > 0 && h > 0) Compat.blit(g, SHEETS[s - 1], x, y, u, v, w, h, w, h, sheetW(s), sheetH(s), color);
	}

	/** A soft shadow around and a little below a window. {@code strength} is its darkest alpha, 0 to 255. */
	public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int strength) {
		// the picture is 96 GUI pixels wide at 2 pixels each; its box starts 14 in, and the outer 40 on each side are its corners
		int out = 14, corner = 40, mid = 16;
		if (w + 2 * out < 2 * corner || h + 2 * out < 2 * corner) return;
		int x0 = x - out, y0 = y - out + 4, x1 = x + w + out - corner, y1 = y + h + out + 4 - corner;
		int midW = x1 - x0 - corner, midH = y1 - y0 - corner, color = strength << 24;
		shade(g, x0, y0, 0, 0, corner, corner, corner, corner, color);
		shade(g, x1, y0, corner + mid, 0, corner, corner, corner, corner, color);
		shade(g, x0, y1, 0, corner + mid, corner, corner, corner, corner, color);
		shade(g, x1, y1, corner + mid, corner + mid, corner, corner, corner, corner, color);
		shade(g, x0 + corner, y0, corner, 0, midW, corner, mid, corner, color);
		shade(g, x0 + corner, y1, corner, corner + mid, midW, corner, mid, corner, color);
		shade(g, x0, y0 + corner, 0, corner, corner, midH, corner, mid, color);
		shade(g, x1, y0 + corner, corner + mid, corner, corner, midH, corner, mid, color);
	}

	private static void shade(GuiGraphicsExtractor g, int x, int y, int u, int v, int drawW, int drawH, int w, int h, int color) {
		if (drawW > 0 && drawH > 0) Compat.blit(g, SHADOW, x, y, u, v, drawW, drawH, w, h, 96, 96, color);
	}
}
