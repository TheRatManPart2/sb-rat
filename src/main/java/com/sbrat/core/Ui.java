package com.sbrat.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The pieces every SB-Rat screen is built from, so they all look and behave the same: text in the game's font, buttons,
 * switches, bars, item slots and text fields. Colors and boxes: {@link Theme}. Icons: {@link Icon}.
 */
public final class Ui {
	private Ui() {}

	/** Height of a window's header. */
	public static final int HEADER = 26;
	/** How far below a text's y the middle of its capitals is. */
	private static final int CAPITALS = 4;

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	// ---------------------------------------------------------------- text

	/** Cuts text to a width, ending with "…" when it had to cut. */
	public static String fit(String text, int maxW) {
		Font font = font();
		if (font.width(text) <= maxW) return text;
		return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	/** Wraps text to at most {@code max} lines; the last one ends with "…" when there was more. */
	public static List<String> wrap(String text, int maxW, int max) {
		Font font = font();
		List<String> out = new ArrayList<>();
		String rest = text.strip();
		while (!rest.isEmpty() && out.size() < max) {
			if (out.size() == max - 1 || font.width(rest) <= maxW) {
				out.add(fit(rest, maxW));
				break;
			}
			String part = font.plainSubstrByWidth(rest, maxW);
			int cut = part.lastIndexOf(' ');
			if (cut > 0 && rest.charAt(Math.min(part.length(), rest.length() - 1)) != ' ') part = part.substring(0, cut);
			if (part.isEmpty()) part = rest.substring(0, 1);
			out.add(part.stripTrailing());
			rest = rest.substring(part.length()).stripLeading();
		}
		return out;
	}

	public static void text(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.text(font(), text, x, y, color, false);
	}

	private static Component bold(String text) {
		return Component.literal(text).withStyle(s -> s.withBold(true));
	}

	/** Bold text, for titles and headings. Returns where it ends. */
	public static int bold(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		RichText.draw(g, bold(text), x, y, color, false);
		return x + boldWidth(text);
	}

	public static int boldWidth(String text) {
		return RichText.width(bold(text));
	}

	/** Ends at {@code right}. */
	public static void right(GuiGraphicsExtractor g, String text, int right, int y, int color) {
		text(g, text, right - font().width(text), y, color);
	}

	/** From the left, in the middle of a box's height. */
	public static void left(GuiGraphicsExtractor g, String text, int x, int y, int h, int color) {
		text(g, text, x, y + (h + 1) / 2 - CAPITALS, color);
	}

	/** Right in the middle of a box. */
	public static void middle(GuiGraphicsExtractor g, String text, int x, int y, int w, int h, int color) {
		// a text's width counts the empty pixel behind its last letter
		left(g, text, x + (w - font().width(text) + 1) / 2, y, h, color);
	}

	/** Text on the left, its value on the right. */
	public static void pair(GuiGraphicsExtractor g, String label, String value, int x, int w, int y, int color) {
		right(g, value, x + w, y, color);
		text(g, fit(label, w - font().width(value) - 6), x, y, Theme.MUTED);
	}

	/** The top left of a window: the rat and a title. {@code y} is the window's top. Returns where the title ends. */
	public static int header(GuiGraphicsExtractor g, String title, int x, int y) {
		Icon.rat(g, x, y + 7);
		return bold(g, title, x + 17, y + 9, Theme.TEXT);
	}

	// ---------------------------------------------------------------- shapes

	public static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	/** A flat bar, filled from the left. */
	public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double fraction, int color) {
		g.fill(x, y, x + w, y + h, Theme.TRACK);
		int filled = (int) Math.round(w * Math.max(0, Math.min(1, fraction)));
		if (filled > 0) g.fill(x, y, x + filled, y + h, color);
	}

	public static final int TOGGLE_W = 20, TOGGLE_H = 10;

	/** A switch; {@code on} runs from 0 to 1 while it slides. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, float on, boolean faded) {
		int accent = faded ? Theme.mix(Theme.ACCENT, Theme.WINDOW, 0.55f) : Theme.ACCENT;
		Theme.panel(g, x, y, TOGGLE_W, TOGGLE_H, Theme.mix(Theme.TRACK, accent, on));
		Theme.outline(g, x, y, TOGGLE_W, TOGGLE_H, Theme.mix(Theme.EDGE, accent, on));
		int knob = Theme.mix(faded ? Theme.FAINT : Theme.MUTED, 0xFFFFFFFF, on * (faded ? 0.3f : 1f));
		int kx = x + 2 + Math.round(on * (TOGGLE_W - 11));
		g.fill(kx, y + 2, kx + 7, y + TOGGLE_H - 2, knob);
	}

	/** The sunken slot around an item drawn at (x, y); slots go 18 apart. */
	public static void slot(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x - 1, y - 1, x + 17, y + 17, Theme.TRACK);
		g.fill(x, y, x + 17, y + 17, Theme.LINE);
		g.fill(x, y, x + 16, y + 16, Theme.SIDE);
	}

	/** Lights up a slot the mouse is on, like the game does. Goes on top of the item. */
	public static void slotHover(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y, x + 16, y + 16, 0x50FFFFFF);
	}

	public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) return;
		g.item(stack, x, y);
		g.itemDecorations(font(), stack, x, y);
	}

	/** An amount in the bottom right corner of an item, the way the game writes it. */
	public static void amount(GuiGraphicsExtractor g, String amount, int x, int y) {
		g.text(font(), amount, x + 17 - font().width(amount), y + 9, 0xFFFFFFFF, true);
	}

	/** How wide a {@link #scrollbar} is. */
	public static final int SCROLLBAR = 3;

	public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, double scroll, int max) {
		if (max <= 0) return;
		int barH = Math.max(16, h * h / (h + max));
		int by = y + (int) Math.round((h - barH) * Math.min(1, scroll / max));
		g.fill(x, by, x + SCROLLBAR, by + barH, Theme.EDGE);
	}

	// ---------------------------------------------------------------- buttons and fields

	/** PRIMARY: the one main action. NEUTRAL: everything else. DANGER: things you can't take back. PLAIN: no body until hovered. */
	public enum Kind { PRIMARY, NEUTRAL, DANGER, DANGER_SOLID, PLAIN }

	public static void button(GuiGraphicsExtractor g, int[] r, String label, Kind kind, boolean enabled, boolean hover) {
		int text = body(g, r, kind, enabled, hover);
		middle(g, fit(label, r[2] - 6), r[0], r[1], r[2], r[3], text);
	}

	/** A button with only an icon on it. */
	public static void button(GuiGraphicsExtractor g, int[] r, Icon icon, Kind kind, boolean enabled, boolean hover) {
		int text = body(g, r, kind, enabled, hover);
		icon.middle(g, r[0], r[1], r[2], r[3], text);
	}

	/** A button's box: a dark edge, a lighter line along the top and a darker one along the bottom. Returns the label's color. */
	private static int body(GuiGraphicsExtractor g, int[] r, Kind kind, boolean enabled, boolean hover) {
		int x = r[0], y = r[1], w = r[2], h = r[3];
		if (!enabled) {
			if (kind != Kind.PLAIN) Theme.outline(g, x, y, w, h, Theme.LINE);
			return Theme.mix(Theme.WINDOW, Theme.FAINT, 0.7f);
		}
		if (kind == Kind.PLAIN) {
			if (hover) Theme.panel(g, x, y, w, h, Theme.ROW_HOVER);
			return hover ? Theme.TEXT : Theme.MUTED;
		}
		int color = switch (kind) {
			case PRIMARY -> Theme.ACCENT;
			case DANGER_SOLID -> Theme.BAD;
			default -> hover ? Theme.ROW_HOVER : Theme.ROW;
		};
		boolean solid = kind == Kind.PRIMARY || kind == Kind.DANGER_SOLID;
		if (solid && hover) color = Theme.mix(color, 0xFFFFFFFF, 0.18f);
		Theme.panel(g, x, y, w, h, color);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, Theme.mix(color, 0xFFFFFFFF, solid ? 0.25f : 0.08f));
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, Theme.mix(color, 0xFF000000, 0.22f));
		Theme.outline(g, x, y, w, h, !hover ? Theme.TRACK : kind == Kind.DANGER ? Theme.BAD : solid ? Theme.TRACK : Theme.MUTED);
		return kind == Kind.PRIMARY ? Theme.ON_ACCENT : kind == Kind.DANGER_SOLID ? 0xFF2B0E0C : kind == Kind.DANGER ? Theme.BAD : Theme.TEXT;
	}

	/** One of a few tabs: a lighter box with its name in the accent color while it's open. */
	public static void tab(GuiGraphicsExtractor g, int[] r, String label, boolean on, boolean hover) {
		if (on || hover) Theme.panel(g, r[0], r[1], r[2], r[3], on ? Theme.ROW_HOVER : Theme.ROW);
		middle(g, label, r[0], r[1], r[2], r[3], on ? Theme.ACCENT : hover ? Theme.TEXT : Theme.MUTED);
	}

	/** A real button widget (focus, narration, sound) with SB-Rat's look. */
	public static Button button(String label, int x, int y, int w, int h, Kind kind, Button.OnPress press) {
		return new Styled(x, y, w, h, Component.literal(label), null, kind, press);
	}

	/** {@link #button(String, int, int, int, int, Kind, Button.OnPress)} with an icon on it; the name is for the narrator. */
	public static Button button(Icon icon, String name, int x, int y, int w, int h, Kind kind, Button.OnPress press) {
		return new Styled(x, y, w, h, Component.literal(name), icon, kind, press);
	}

	private static final class Styled extends Button {
		private final Kind kind;
		private final Icon icon;

		Styled(int x, int y, int w, int h, Component label, Icon icon, Kind kind, OnPress press) {
			super(x, y, w, h, label, press, DEFAULT_NARRATION);
			this.kind = kind;
			this.icon = icon;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
			int[] r = {getX(), getY(), getWidth(), getHeight()};
			if (icon == null) button(g, r, getMessage().getString(), kind, active, isHoveredOrFocused());
			else button(g, r, icon, kind, active, isHoveredOrFocused());
		}
	}

	/** What a list shows while it's empty: what's missing, and what to do about it. */
	public static void empty(GuiGraphicsExtractor g, String title, String help, int x, int y, int w) {
		text(g, fit(title, w), x, y, Theme.TEXT);
		for (String line : wrap(help, w, 3)) text(g, line, x, y += 12, Theme.MUTED);
	}

	/** The box behind a text field. */
	public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		Theme.panel(g, x, y, w, h, Theme.TRACK);
		Theme.outline(g, x, y, w, h, focused ? Theme.ACCENT : Theme.EDGE);
	}

	/** Room a search field's magnifying glass takes on the left. */
	public static final int SEARCH = 16;

	/** {@link #field} with a magnifying glass; its text starts at {@code x + SEARCH}. */
	public static void search(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		field(g, x, y, w, h, focused);
		Icon.SEARCH.middle(g, x + 1, y, SEARCH - 2, h, Theme.FAINT);
	}

	/** Makes a text field match: no Minecraft border, and a hint in SB-Rat's color. */
	public static void style(EditBox box, String hint) {
		box.setBordered(false);
		box.setTextShadow(false);
		box.setTextColor(Theme.TEXT);
		box.setHint(hint(hint));
	}

	public static Component hint(String text) {
		return Component.literal(text).withStyle(s -> s.withColor(Theme.FAINT & 0xFFFFFF).withShadowColor(0));
	}

	/** A text field that draws its own box; made and placed like a bordered EditBox. */
	public static final class Field extends EditBox {
		private final int[] area;

		public Field(Font font, int x, int y, int width, int height, Component name) {
			super(font, x + 5, y + (height - 8) / 2, width - 10, height - (height - 8) / 2, name);
			area = new int[]{x, y, width, height};
			style(this, "");
		}

		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
			if (visible) field(g, area[0], area[1], area[2], area[3], isFocused());
			super.extractWidgetRenderState(g, mx, my, delta);
		}
	}
}
