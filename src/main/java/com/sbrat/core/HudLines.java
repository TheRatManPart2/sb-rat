package com.sbrat.core;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Lays out the lines of a HUD box like a small table: the title with the box's icon, then a quiet label on the left and
 * its value in bold on the right for every "Label: value" (or "Label  value", with two spaces) line. Anything else stays
 * one plain line.
 */
final class HudLines {
	private static final int PAD = 6, TOP = 5, ROW = 10, TITLE = 14, BLANK = 4, BAR = 6, GAP = 10, ICON = 10, ICON_GAP = 4;
	/** Longer than this and it's a sentence, not a label or a value. */
	private static final int LONGEST = 26;

	private enum Kind { TITLE, ONLY, LINE, BLANK }

	private record Row(Kind kind, Component left, Component right) {}

	private final HudWidget box;
	private List<Component> source;
	private List<Row> rows = List.of();

	HudLines(HudWidget box) {
		this.box = box;
	}

	int width(Font font, List<Component> lines) {
		int most = 0;
		for (Row r : rows(lines)) {
			if (r.kind == Kind.BLANK) continue;
			int w = font.width(r.left);
			if (r.right != null) w += r.kind == Kind.TITLE ? GAP + Ui.SMALL.width(r.right) : (r.kind == Kind.ONLY ? GAP / 2 : GAP) + font.width(r.right);
			if (r.kind != Kind.LINE) w += ICON + ICON_GAP;
			most = Math.max(most, w);
		}
		return most + PAD * 2;
	}

	int height(List<Component> lines) {
		int h = TOP * 2 - 1;
		List<Row> all = rows(lines);
		for (int i = 0; i < all.size(); i++) h += height(all.get(i), i);
		return h;
	}

	private int height(Row r, int line) {
		return switch (r.kind) {
			case TITLE -> TITLE;
			case BLANK -> BLANK;
			default -> box.progress(line) < 0 ? ROW : ROW + BAR;
		};
	}

	void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines), right = x + w - PAD;
		boolean shadow = !HudManager.backgrounds(); // straight on the world, text needs one to be readable
		if (!shadow) Theme.hudBox(g, x, y, w, height(lines));
		int ty = y + TOP;
		List<Row> all = rows(lines);
		for (int i = 0; i < all.size(); i++) {
			Row r = all.get(i);
			int tx = x + PAD;
			if (r.kind == Kind.TITLE || r.kind == Kind.ONLY) {
				box.icon().draw(g, tx, ty - 1, ICON);
				tx += ICON + ICON_GAP;
			}
			if (r.kind != Kind.BLANK) {
				g.text(font, r.left, tx, ty, Theme.TEXT, shadow);
				if (r.right != null) {
					Font f = r.kind == Kind.TITLE ? Ui.SMALL : font;
					g.text(f, r.right, right - f.width(r.right), ty, Theme.TEXT, shadow);
				}
				double done = box.progress(i);
				if (done >= 0 && r.kind == Kind.LINE) Shapes.bar(g, x + PAD, ty + ROW, w - PAD * 2, 3, done, Theme.TRACK, box.progressColor(i));
			}
			ty += height(r, i);
		}
	}

	private List<Row> rows(List<Component> lines) {
		if (lines.equals(source)) return rows;
		List<Row> out = new ArrayList<>(lines.size());
		boolean titled = box.hasTitle();
		for (int i = 0; i < lines.size(); i++) {
			Chars c = Chars.of(lines.get(i));
			if (c.text.isBlank()) out.add(new Row(Kind.BLANK, null, null));
			else if (i == 0 && titled && lines.size() > 1 && c.boldUntil() > 0) {
				int end = c.boldUntil();
				Component rest = c.cut(end, c.text.length(), HudLines::label);
				out.add(new Row(Kind.TITLE, c.cut(0, end, s -> s.withBold(true).withColor(Theme.TEXT & 0xFFFFFF)), rest));
			} else out.add(line(c, titled && lines.size() == 1 ? Kind.ONLY : Kind.LINE));
		}
		source = List.copyOf(lines);
		rows = out;
		return out;
	}

	private static Row line(Chars c, Kind kind) {
		String t = c.text;
		int start = t.length() - t.stripLeading().length(), end = t.stripTrailing().length();
		int cut = t.lastIndexOf("  ", end - 1), from = cut + 2;
		if (cut <= start || t.substring(start, cut).contains("  ")) {
			cut = t.indexOf(": ");
			from = cut + 2;
			if (cut >= 0 && t.indexOf(": ", from) >= 0) cut = -1; // several on one line
		}
		if (cut <= start || cut - start > LONGEST || end - from > LONGEST || from >= end) return new Row(kind, c.cut(0, t.length(), s -> s), null);
		int stop = t.charAt(cut - 1) == ':' ? cut - 1 : cut;
		return new Row(kind, c.cut(0, stop, HudLines::label), c.cut(from, end, HudLines::value));
	}

	/** White and the greys become the quiet label color; anything colorful means something, so it stays. */
	private static Style label(Style s) {
		return plain(s) || grey(s, 0x555555) ? s.withColor(Theme.MUTED & 0xFFFFFF) : s;
	}

	private static Style value(Style s) {
		return (plain(s) ? s.withColor(Theme.TEXT & 0xFFFFFF) : s).withBold(true);
	}

	private static boolean plain(Style s) {
		return s.getColor() == null || grey(s, 0xFFFFFF) || grey(s, 0xAAAAAA);
	}

	private static boolean grey(Style s, int color) {
		return s.getColor() != null && s.getColor().getValue() == color;
	}

	/** A line taken apart into characters, each with its own style (§ codes are turned into styles too). */
	private record Chars(String text, List<Style> styles) {
		static Chars of(Component line) {
			StringBuilder text = new StringBuilder();
			List<Style> styles = new ArrayList<>();
			line.getVisualOrderText().accept((index, style, codepoint) -> {
				text.appendCodePoint(codepoint);
				while (styles.size() < text.length()) styles.add(style);
				return true;
			});
			return new Chars(text.toString(), styles);
		}

		/** How many characters at the start are bold. */
		int boldUntil() {
			int i = 0;
			while (i < styles.size() && styles.get(i).isBold()) i++;
			return i;
		}

		/** A part of the line without the spaces around it, or null when there's nothing left. */
		Component cut(int from, int to, UnaryOperator<Style> restyle) {
			while (from < to && text.charAt(from) == ' ') from++;
			while (to > from && text.charAt(to - 1) == ' ') to--;
			if (from >= to) return null;
			MutableComponent out = Component.empty();
			for (int i = from; i < to; ) {
				int end = i;
				while (end < to && styles.get(end).equals(styles.get(i))) end++;
				out.append(Component.literal(text.substring(i, end)).setStyle(restyle.apply(styles.get(i))));
				i = end;
			}
			return out;
		}
	}
}
