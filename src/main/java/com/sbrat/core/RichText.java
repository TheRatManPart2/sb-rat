package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.mixin.GuiStateAccessor;
import com.sbrat.util.ClientTicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws lines of colored text so they're easy to read on a dark box. Two things differ from the game's own drawing.
 * The four darkest chat colors are lighter. And bold letters keep their shape: the game draws them twice, a whole
 * pixel apart, which fills the gaps in letters like M and w; here the second copy is only about half a pixel away.
 */
public final class RichText {
	private RichText() {}

	/** Biggest GUI scale that has its own gap in {@code font/gaps.json}. */
	private static final int SCALES = 8;
	/** Font with nothing but the gaps between bold letters: U+E001 for GUI scale 1, U+E002 for 2... */
	private static final Style GAPS = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "gaps")));

	private static int scale() {
		return Math.max(1, Math.min(SCALES, (int) Minecraft.getInstance().getWindow().getGuiScale()));
	}

	/** How far apart the two copies of a bold letter are: about half a GUI pixel, but always whole pixels on your screen. */
	private static float weight(int scale) {
		return (scale + 1) / 2 / (float) scale;
	}

	/** Easier to read on a dark box than the chat color it replaces, but still darker than the normal one. */
	private static int readable(int rgb) {
		return switch (rgb) {
			case 0x555555 -> 0x8C8C8C; // dark gray
			case 0x0000AA -> 0x5068E8; // dark blue
			case 0xAA00AA -> 0xC860DC; // dark purple
			case 0xAA0000 -> 0xE04545; // dark red
			default -> rgb;
		};
	}

	/** Letters next to each other that are all bold, or all not. */
	private static final class Run implements FormattedCharSequence {
		private final boolean bold;
		private int[] letters = new int[32];
		private Style[] styles = new Style[32];
		private int length;

		Run(boolean bold) {
			this.bold = bold;
		}

		void add(Style style, int letter) {
			if (length == letters.length) {
				letters = Arrays.copyOf(letters, length * 2);
				styles = Arrays.copyOf(styles, length * 2);
			}
			letters[length] = letter;
			styles[length++] = style;
		}

		/** The same letters, a quarter as bright. */
		Run dark() {
			Run dark = new Run(bold);
			Style last = null, shown = null;
			for (int i = 0; i < length; i++) {
				if (styles[i] != last) {
					last = styles[i];
					shown = last.getColor() == null ? last : last.withColor(shadow(last.getColor().getValue()));
				}
				dark.add(shown, letters[i]);
			}
			return dark;
		}

		@Override
		public boolean accept(FormattedCharSink sink) {
			for (int i = 0; i < length; i++) if (!sink.accept(i, styles[i], letters[i])) return false;
			return true;
		}
	}

	/** Splits a line where it turns bold or back, with the colors to draw it in. */
	private static final class Splitter implements FormattedCharSink {
		private final List<Run> runs = new ArrayList<>(3);
		private final int gap = 0xE000 + scale();
		private Style last, shown;
		/** Whether the line has more than spaces in it. */
		private boolean visible;
		private boolean scrambled;

		@Override
		public boolean accept(int index, Style style, int letter) {
			if (!Character.isWhitespace(letter)) visible = true;
			if (style != last) {
				last = style;
				scrambled |= style.isObfuscated();
				shown = style.isBold() ? style.withBold(false) : style;
				TextColor color = style.getColor();
				if (color != null && readable(color.getValue()) != color.getValue()) shown = shown.withColor(readable(color.getValue()));
			}
			if (runs.isEmpty() || runs.getLast().bold != style.isBold()) runs.add(new Run(style.isBold()));
			runs.getLast().add(shown, letter);
			if (style.isBold()) runs.getLast().add(GAPS, gap);
			return true;
		}
	}

	/** Goes up when letters change: another font was picked, or the game threw its letters away (resource packs, font options). */
	private static int fonts;
	private static String picked = "";
	/** Collects the laid-out text of the line being drawn; null when nothing is being kept. */
	private static List<GuiTextRenderState> keeping;

	/** Called when fonts are reloaded: text laid out with the old letters can't be drawn any more. */
	public static void fontsChanged() {
		fonts++;
	}

	/** Different whenever text measured or laid out before can't be used any more. */
	public static int fontVersion() {
		String font = SkyToolsConfig.get().look.font;
		if (!picked.equals(font)) {
			picked = String.valueOf(font);
			fonts++;
		}
		return fonts;
	}

	/** Called for all text the game is about to draw. */
	public static void added(GuiTextRenderState text) {
		if (keeping != null) keeping.add(text);
	}

	/** A line split into the pieces that get drawn, so a line that stays the same is only split and measured once. */
	public static final class Line {
		private Component text;
		private final int scale, font;
		private final Run[] runs;
		/** Each bold run's shadow (null until it's drawn with one). */
		private final Run[] shadows;
		private final float[] widths;
		private final int width;
		private final boolean blank;
		/** Has §k letters, which change every frame. */
		private final boolean scrambled;

		/** What {@link #drawKept} drew last, and what it was drawn for. */
		private List<GuiTextRenderState> kept;
		private Matrix3x2f keptPose;
		private int keptAt, keptFonts, keptX, keptY, keptColor;
		private boolean keptShadow;

		private Line(Component text) {
			this.text = text;
			scale = scale();
			this.font = fontVersion();
			Splitter splitter = new Splitter();
			text.getVisualOrderText().accept(splitter);
			runs = splitter.runs.toArray(new Run[0]);
			shadows = new Run[runs.length];
			widths = new float[runs.length];
			Font font = Ui.font();
			float w = 0;
			for (int i = 0; i < runs.length; i++) w += widths[i] = font.getSplitter().stringWidth(runs[i]);
			width = (int) Math.ceil(w - 0.01f);
			scrambled = splitter.scrambled;
			blank = !splitter.visible && font.width(text) < 16;
		}

		/** Whether this is that same text, at the GUI scale and in the font it was measured for. */
		boolean shows(Component line) {
			if (scale != scale() || font != fontVersion()) return false;
			if (text == line) return true;
			if (!text.equals(line)) return false;
			text = line; // written again, but it still says the same: next time that's clear right away
			return true;
		}

		public int width() {
			return width;
		}

		/** Nothing but a few spaces. */
		boolean blank() {
			return blank;
		}

		/**
		 * Like {@link #draw}, for a line that stays in one place. Laying out letters is most of the work of drawing text, so
		 * the frames after it show the same laid-out text again. It's done anew once a second, in case anything else changed.
		 */
		public void drawKept(GuiGraphicsExtractor g, int x, int y, int color, boolean shadow) {
			if (scrambled) {
				draw(g, x, y, color, shadow);
				return;
			}
			int now = ClientTicks.now();
			if (kept != null && now - keptAt < 20 && keptFonts == fontVersion() && keptX == x && keptY == y && keptColor == color
					&& keptShadow == shadow && keptPose.equals(g.pose())) {
				GuiRenderState state = ((GuiStateAccessor) g).sbrat$state();
				for (GuiTextRenderState text : kept) state.addText(text);
				return;
			}
			kept = null;
			List<GuiTextRenderState> fresh = new ArrayList<>(4);
			keeping = fresh;
			try {
				draw(g, x, y, color, shadow);
			} finally {
				keeping = null;
			}
			kept = fresh;
			keptPose = new Matrix3x2f(g.pose());
			keptAt = now;
			keptFonts = fontVersion();
			keptX = x;
			keptY = y;
			keptColor = color;
			keptShadow = shadow;
		}

		/** Draws the line; {@code color} is for the parts that don't have their own. */
		public void draw(GuiGraphicsExtractor g, int x, int y, int color, boolean shadow) {
			Font font = Ui.font();
			float at = x;
			for (int i = 0; i < runs.length; i++) {
				Run run = runs[i];
				if (run.bold) {
					float weight = weight(scale);
					if (shadow) {
						// both shadows first, so the second one can't land on the first copy of the letters
						if (shadows[i] == null) shadows[i] = run.dark();
						RichText.text(g, font, shadows[i], at + 1, y + 1, shadow(color), false);
						RichText.text(g, font, shadows[i], at + 1 + weight, y + 1, shadow(color), false);
					}
					RichText.text(g, font, run, at, y, color, false);
					RichText.text(g, font, run, at + weight, y, color, false);
				} else {
					RichText.text(g, font, run, at, y, color, shadow);
				}
				at += widths[i];
			}
		}
	}

	/** Works a line out once, to measure and draw it as often as needed. */
	public static Line line(Component text) {
		return new Line(text);
	}

	public static int width(Component line) {
		return new Line(line).width;
	}

	/** Draws a line; {@code color} is for the parts that don't have their own. */
	public static void draw(GuiGraphicsExtractor g, Component line, int x, int y, int color, boolean shadow) {
		new Line(line).draw(g, x, y, color, shadow);
	}

	/** A quarter as bright, like the game's own text shadow. */
	private static int shadow(int color) {
		return color & 0xFF000000 | (color >> 2) & 0x3F3F3F;
	}

	private static void text(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, float x, int y, int color, boolean shadow) {
		int whole = (int) Math.floor(x);
		if (x == whole) {
			g.text(font, text, whole, y, color, shadow);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x - whole, 0);
		g.text(font, text, whole, y, color, shadow);
		g.pose().popMatrix();
	}
}
