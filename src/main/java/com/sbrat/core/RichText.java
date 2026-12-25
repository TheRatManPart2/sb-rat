package com.sbrat.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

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

		@Override
		public boolean accept(int index, Style style, int letter) {
			if (style != last) {
				last = style;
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

	private static List<Run> runs(Component line) {
		Splitter splitter = new Splitter();
		line.getVisualOrderText().accept(splitter);
		return splitter.runs;
	}

	public static int width(Component line) {
		Font font = Ui.font();
		float w = 0;
		for (Run run : runs(line)) w += font.getSplitter().stringWidth(run);
		return (int) Math.ceil(w - 0.01f);
	}

	/** Draws a line; {@code color} is for the parts that don't have their own. */
	public static void draw(GuiGraphicsExtractor g, Component line, int x, int y, int color, boolean shadow) {
		Font font = Ui.font();
		float at = x;
		for (Run run : runs(line)) {
			if (run.bold) {
				float weight = weight(scale());
				if (shadow) {
					// both shadows first, so the second one can't land on the first copy of the letters
					FormattedCharSequence dark = sink -> run.accept((i, style, letter) -> sink.accept(i,
							style.getColor() == null ? style : style.withColor(shadow(style.getColor().getValue())), letter));
					text(g, font, dark, at + 1, y + 1, shadow(color), false);
					text(g, font, dark, at + 1 + weight, y + 1, shadow(color), false);
				}
				text(g, font, run, at, y, color, false);
				text(g, font, run, at + weight, y, color, false);
			} else {
				text(g, font, run, at, y, color, shadow);
			}
			at += font.getSplitter().stringWidth(run);
		}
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
