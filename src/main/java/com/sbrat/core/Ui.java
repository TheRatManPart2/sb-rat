package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector2i;
import org.joml.Vector2ic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The pieces SB-Rat's screens are built from: its fonts, tiles, buttons, switches, bars and search fields (shapes: {@link Shapes}). */
public final class Ui {
	private Ui() {}

	/** Sharp at GUI scales 1 to 6: letters are drawn at exactly the size they show up on the screen. */
	private static final int SCALES = 6;

	/** Asks for {@link #BOLD}'s letters in the middle of other text; see {@link Calm}. */
	private static final FontDescription REAL_BOLD = new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "ui/bold"));
	private static final Letters BOLD_LETTERS = new Letters("bold");

	/** Normal text, bold names, small descriptions and window titles. All 9 high per line except {@link #TITLE}. */
	public static final Font FONT = new Calm(new Letters("text"));
	public static final Font BOLD = new Calm(BOLD_LETTERS);
	public static final Font SMALL = new Calm(new Letters("small"));
	public static final Font TITLE = new Calm(new Letters("title"));

	/**
	 * A font that also tidies up Minecraft's own styles in text that comes from the game: bold gets real bold letters
	 * (instead of every letter drawn twice, 1px apart) and the 16 chat colors get softer versions that suit SB-Rat's tiles.
	 */
	private static final class Calm extends Font {
		/** §0 to §f. Black stays: it's only used on something light. */
		private static final int[] LOUD = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
				0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
		private static final int[] SOFT = {0x000000, 0x5C7BE6, 0x55B97A, 0x3FB4BC, 0xE0605F, 0xB77BEA, 0xFFB95E, 0xB4C0D4,
				0x8190A8, 0x829DFF, 0x7FE0A0, 0x7ADDEE, 0xFF8A8A, 0xF29BEA, 0xFFE08A, 0xF2F5FA};
		private static final int MOST = 1024;
		private final Map<Style, Style> tidied = new HashMap<>();

		Calm(Provider provider) {
			super(provider);
		}

		static int calm(int color) {
			for (int i = 0; i < LOUD.length; i++) if (LOUD[i] == (color & 0xFFFFFF)) return color & 0xFF000000 | SOFT[i];
			return color;
		}

		private Style tidy(Style style) {
			if (style.isEmpty()) return style;
			Style done = tidied.get(style);
			if (done != null) return done;
			if (tidied.size() >= MOST) tidied.clear();
			Style out = style;
			if (style.isBold() && FontDescription.DEFAULT.equals(style.getFont())) out = out.withBold(false).withFont(REAL_BOLD);
			if (style.getColor() != null) {
				out = out.withColor(calm(style.getColor().getValue()) & 0xFFFFFF);
			}
			tidied.put(style, out);
			return out;
		}

		private FormattedCharSequence tidy(FormattedCharSequence text) {
			if (!SkyToolsConfig.get().look.ownFont) return text;
			return sink -> text.accept((index, style, codepoint) -> sink.accept(index, tidy(style), codepoint));
		}

		@Override
		public PreparedText prepareText(FormattedCharSequence text, float x, float y, int color, boolean shadow, boolean blanks, int background) {
			return super.prepareText(tidy(text), x, y, color, shadow, blanks, background);
		}

		@Override
		public int width(FormattedCharSequence text) {
			return super.width(tidy(text));
		}

		@Override
		public int width(FormattedText text) {
			return width(Language.getInstance().getVisualOrder(text));
		}
	}

	/** One of Minecraft's chat colors, like an item's rarity, softened the way SB-Rat's fonts do it. */
	public static int calm(int color) {
		return SkyToolsConfig.get().look.ownFont ? Calm.calm(color) : color;
	}

	/** Hands out SB-Rat's font wherever the game's default one is asked for; anything else stays as asked. */
	private static final class Letters implements Font.Provider {
		private final FontDescription[] bySize = new FontDescription[SCALES];

		Letters(String name) {
			for (int i = 0; i < SCALES; i++) {
				bySize[i] = new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "ui/" + name + "_" + (i + 1)));
			}
		}

		private static Font.Provider game() {
			return ((FontAccessor) Minecraft.getInstance().font).sbrat$provider();
		}

		@Override
		public GlyphSource glyphs(FontDescription asked) {
			if (REAL_BOLD.equals(asked)) return BOLD_LETTERS.glyphs(FontDescription.DEFAULT);
			if (!FontDescription.DEFAULT.equals(asked) || !SkyToolsConfig.get().look.ownFont) return game().glyphs(asked);
			int scale = (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale());
			return game().glyphs(bySize[Math.max(1, Math.min(SCALES, scale)) - 1]);
		}

		@Override
		public EffectGlyph effect() {
			return game().effect();
		}
	}

	private static final Identifier TOOLTIP = Identifier.fromNamespaceAndPath("sbrat", "tiles");

	/** The tooltip look to use where nothing else asked for one, or null for Minecraft's. */
	public static Identifier tooltipStyle() {
		return SkyToolsConfig.get().look.tooltips ? TOOLTIP : null;
	}

	/** The letters for tooltips. */
	public static Font tooltipFont(Font asked) {
		SkyToolsConfig.Look look = SkyToolsConfig.get().look;
		return look.tooltips && look.ownFont && asked == Minecraft.getInstance().font ? FONT : asked;
	}

	/** How far the tooltip box reaches past its text, plus a pixel of air: left, top and right, and at the bottom. */
	private static final int TOOLTIP_SIDE = 7, TOOLTIP_BOTTOM = 6;

	/** The same spot for a tooltip, moved just enough that SB-Rat's box isn't cut off by the edge of the screen. */
	public static ClientTooltipPositioner tooltipPlace(ClientTooltipPositioner asked) {
		if (!SkyToolsConfig.get().look.tooltips) return asked;
		return (screenW, screenH, x, y, w, h) -> {
			Vector2ic at = asked.positionTooltip(screenW, screenH, x, y, w, h);
			return new Vector2i(inside(at.x(), TOOLTIP_SIDE, screenW - w - TOOLTIP_SIDE), inside(at.y(), TOOLTIP_SIDE, screenH - h - TOOLTIP_BOTTOM));
		};
	}

	/** {@code v} between the two, or as it was when the tooltip is too big to fit anyway. Public for the self-test. */
	public static int inside(int v, int min, int max) {
		return max < min ? v : Math.max(min, Math.min(max, v));
	}

	/** Draws SB-Rat's tooltip box around a text area; false when the tooltip has another look. */
	public static boolean tooltip(GuiGraphicsExtractor g, int x, int y, int w, int h, Identifier style) {
		if (!TOOLTIP.equals(style)) return false;
		x -= 6;
		y -= 6;
		w += 12;
		h += 11;
		Shapes.shadow(g, x, y, w, h, 0x70);
		Shapes.box(g, x, y, w, h, 9, 0xF6000000 | Theme.WINDOW & 0xFFFFFF);
		Shapes.ring(g, x, y, w, h, 9, false, 0x30FFFFFF);
		return true;
	}

	// ---------------------------------------------------------------- text

	/** Cuts text to a width, ending with "…" when it had to cut. */
	public static String fit(Font font, String text, int maxW) {
		if (font.width(text) <= maxW) return text;
		return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	/** Wraps text to at most {@code max} lines; the last one ends with "…" when there was more. */
	public static List<String> wrap(Font font, String text, int maxW, int max) {
		return wrap(font, text, maxW, maxW, max);
	}

	/** {@link #wrap(Font, String, int, int)} with a different width for the first line. */
	public static List<String> wrap(Font font, String text, int firstW, int maxW, int max) {
		List<String> out = new ArrayList<>();
		String rest = text.strip();
		while (!rest.isEmpty() && out.size() < max) {
			int w = out.isEmpty() ? firstW : maxW;
			if (out.size() == max - 1 || font.width(rest) <= w) {
				out.add(fit(font, rest, w));
				break;
			}
			String part = font.plainSubstrByWidth(rest, w);
			int cut = part.lastIndexOf(' ');
			if (cut > 0 && rest.charAt(Math.min(part.length(), rest.length() - 1)) != ' ') part = part.substring(0, cut);
			if (part.isEmpty()) part = rest.substring(0, 1);
			out.add(part.stripTrailing());
			rest = rest.substring(part.length()).stripLeading();
		}
		return out;
	}

	/** Where a text may stop early: after a sentence, else before a colon or bracket, else before a comma. */
	private static final Pattern SENTENCE = Pattern.compile("(?<=[a-z)\"'][.!?]) "), PART = Pattern.compile("[;:] | \\("), COMMA = Pattern.compile(", ");

	/**
	 * Wraps text to at most {@code max} lines like {@link #wrap}, but when it's too long, stops at the end of a sentence
	 * (or part of one) that fits instead of cutting a word off.
	 */
	public static List<String> brief(Font font, String text, int maxW, int max) {
		List<String> all = wrap(font, text, maxW, max + 1);
		if (all.size() <= max) return all;
		for (Pattern stop : new Pattern[]{SENTENCE, PART, COMMA}) {
			List<String> best = null;
			Matcher m = stop.matcher(text);
			while (m.find()) {
				String start = text.substring(0, m.start()).stripTrailing();
				if (start.lastIndexOf('(') > start.lastIndexOf(')')) continue; // not in the middle of a bracket
				if (stop != SENTENCE) start += ".";
				List<String> lines = wrap(font, start, maxW, max + 1);
				if (lines.size() > max) break;
				if (start.length() >= 16) best = lines;
			}
			if (best != null) return best;
		}
		return wrap(font, text, maxW, max);
	}

	/** A window's title. {@code y} is the top of the capitals. */
	public static void title(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.text(TITLE, text, x, y + (SkyToolsConfig.get().look.ownFont ? 2 : 1), color, false);
	}

	public static void right(GuiGraphicsExtractor g, Font font, String text, int right, int y, int color) {
		g.text(font, text, right - font.width(text), y, color, false);
	}

	public static void center(GuiGraphicsExtractor g, Font font, String text, int x, int w, int y, int color) {
		at(g, font, text, x + (w - font.getSplitter().stringWidth(text)) / 2, y, color);
	}

	/** Right in the middle of a box, by the height of the capitals. */
	public static void middle(GuiGraphicsExtractor g, Font font, String text, int x, int y, int w, int h, int color) {
		at(g, font, text, x + (w - font.getSplitter().stringWidth(text)) / 2, y + h / 2f - capitals(font), color);
	}

	/** From the left, in the middle of a box's height. */
	public static void left(GuiGraphicsExtractor g, Font font, String text, int x, int y, int h, int color) {
		at(g, font, text, x, y + h / 2f - capitals(font), color);
	}

	/** How far below its y the middle of a font's capitals is. */
	private static float capitals(Font font) {
		return !SkyToolsConfig.get().look.ownFont ? 3.5f : font == SMALL ? 4.5f : font == TITLE ? 2.65f : 4.05f;
	}

	/** Text at a place between GUI pixels, moved to the nearest screen pixel so it stays sharp. */
	private static void at(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color) {
		float s = Math.max(1, Shapes.zoom(g));
		g.pose().pushMatrix();
		g.pose().translate(Math.round(x * s) / s, Math.round(y * s) / s);
		g.text(font, text, 0, 0, color, false);
		g.pose().popMatrix();
	}

	/** The top left of a window: the rat, SB-Rat's name when there's room, and the window's title. {@code y} is the window's top. */
	public static int header(GuiGraphicsExtractor g, String title, int x, int y, int room) {
		Icon.RAT.draw(g, x, y + 8, 16);
		x += 21;
		int full = BOLD.width("SB-Rat") + 15;
		if (full + TITLE.width(title) + 21 <= room) {
			left(g, BOLD, "SB-Rat", x, y + 8, 16, Theme.TEXT);
			Shapes.box(g, x + full - 8, y + 10, 1, 12, 0, Theme.LINE);
			x += full;
		}
		left(g, TITLE, title, x, y + 8, 16, Theme.TEXT);
		return x + TITLE.width(title);
	}

	/** Text on the left, its value in bold on the right. */
	public static void pair(GuiGraphicsExtractor g, String label, String value, int x, int w, int y, int color) {
		right(g, BOLD, value, x + w, y, color);
		g.text(FONT, fit(FONT, label, w - BOLD.width(value) - 4), x, y, Theme.MUTED, false);
	}

	// ---------------------------------------------------------------- shapes

	public static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	public static void tile(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Theme.soft(g, x, y, w, h, Theme.TILE);
	}

	/** The picked tile: a bit lighter, with an accent outline. */
	public static void selected(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Theme.soft(g, x, y, w, h, Theme.TILE_HOVER);
		Theme.picked(g, x, y, w, h, Theme.ACCENT);
	}

	public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double fraction, int color) {
		Shapes.bar(g, x, y, w, h, fraction, Theme.TRACK, color);
	}

	/** The width of a switch and how high it is. */
	public static final int TOGGLE_W = 17, TOGGLE_H = 9;

	/** A pill with a round knob; {@code on} runs from 0 to 1 while it slides. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, float on, boolean faded) {
		int accent = faded ? Theme.mix(Theme.ACCENT, Theme.TILE_OFF, 0.55f) : Theme.ACCENT;
		Shapes.box(g, x, y, TOGGLE_W, TOGGLE_H, TOGGLE_H, Theme.mix(Theme.TRACK, accent, on));
		Shapes.circle(g, x + 1 + on * (TOGGLE_W - TOGGLE_H), y + 1, 7, Theme.mix(Theme.ICON, Theme.ON_ACCENT, on));
	}

	/** An item slot, 17×17 with a 1px gap to the next one at 18. */
	public static void slot(GuiGraphicsExtractor g, int x, int y) {
		Shapes.slot(g, x, y, Theme.WINDOW);
	}

	/** An item in the middle of a {@link #slot}, with its durability bar and SB-Rat's own amount in the corner. */
	public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) return;
		float s = Math.max(1, Shapes.zoom(g)), half = Math.round(s / 2) / s;
		g.pose().pushMatrix();
		g.pose().translate(half, half);
		g.item(stack, x, y);
		g.itemDecorations(FONT, stack, x, y, "");
		g.pose().popMatrix();
		if (stack.getCount() > 1) amount(g, String.valueOf(stack.getCount()), x, y);
	}

	/** An amount in the bottom right corner of a {@link #slot}. */
	public static void amount(GuiGraphicsExtractor g, String amount, int x, int y) {
		g.text(BOLD, amount, x + 17 - BOLD.width(amount), y + 8, 0xFFFFFFFF, true);
	}

	public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, double scroll, int max) {
		if (max <= 0) return;
		int barH = Math.max(18, h * h / (h + max));
		Shapes.box(g, x, y, 3, h, 3, Theme.FOOT);
		int by = y + (int) Math.round((h - barH) * Math.min(1, scroll / max));
		Shapes.box(g, x, by, 3, barH, 3, Theme.BUTTON_HOVER);
	}

	// ---------------------------------------------------------------- buttons and fields

	/** PRIMARY: the one main action. NEUTRAL: everything else. DANGER: things you can't take back. PLAIN: no body until hovered. */
	public enum Kind { PRIMARY, NEUTRAL, DANGER, DANGER_SOLID, PLAIN }

	/** Labels that are drawn as an icon instead. */
	private static final java.util.Map<String, Icon> SYMBOLS = java.util.Map.of("✕", Icon.CLOSE, "★", Icon.STAR, "◀", Icon.LEFT, "▶", Icon.RIGHT, "+", Icon.PLUS, "−", Icon.MINUS);

	public static void button(GuiGraphicsExtractor g, int[] r, String label, Kind kind, boolean enabled, boolean hover) {
		button(g, BOLD, r, label, kind, enabled, hover);
	}

	public static void button(GuiGraphicsExtractor g, Font font, int[] r, String label, Kind kind, boolean enabled, boolean hover) {
		int body, text;
		if (!enabled) {
			body = Theme.mix(Theme.TILE, Theme.BUTTON, 0.4f);
			text = Theme.mix(Theme.TILE, Theme.FAINT, 0.7f);
		} else switch (kind) {
			case PRIMARY -> {
				body = hover ? Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.2f) : Theme.ACCENT;
				text = Theme.ON_ACCENT;
			}
			case DANGER_SOLID -> {
				body = hover ? Theme.mix(Theme.BAD, 0xFFFFFFFF, 0.2f) : Theme.BAD;
				text = 0xFF330F0F;
			}
			case DANGER -> {
				body = hover ? Theme.BAD : Theme.BUTTON;
				text = hover ? 0xFF330F0F : Theme.BAD;
			}
			case PLAIN -> {
				body = hover ? Theme.BUTTON : 0;
				text = hover ? Theme.TEXT : Theme.MUTED;
			}
			default -> {
				body = hover ? Theme.BUTTON_HOVER : Theme.BUTTON;
				text = Theme.TEXT;
			}
		}
		if (body != 0) Theme.soft(g, r[0], r[1], r[2], r[3], body);
		Icon symbol = SYMBOLS.get(label);
		if (symbol != null) {
			int size = Math.min(10, Math.min(r[2], r[3]) - 2);
			symbol.draw(g, r[0] + (r[2] - size) / 2, r[1] + (r[3] - size) / 2, size, text, text);
			return;
		}
		middle(g, font, fit(font, label, r[2] - 6), r[0], r[1], r[2], r[3], text);
	}

	/** A button with an icon in front of its label. */
	public static void button(GuiGraphicsExtractor g, Icon icon, int[] r, String label, Kind kind, boolean enabled, boolean hover) {
		button(g, BOLD, r, "", kind, enabled, hover);
		int color = !enabled ? Theme.FAINT : kind == Kind.PRIMARY ? Theme.ON_ACCENT : Theme.TEXT;
		int tw = BOLD.width(label), left = r[0] + (r[2] - tw - 13) / 2;
		icon.draw(g, left, r[1] + (r[3] - 10) / 2, 10, color, kind == Kind.PRIMARY || !enabled ? color : Theme.ACCENT);
		left(g, BOLD, label, left + 13, r[1], r[3], color);
	}

	/** A tile that opens a page: its icon over its name, in the accent color while it's open. */
	public static void nav(GuiGraphicsExtractor g, Icon icon, Font font, String label, int[] r, boolean on) {
		int text = on ? Theme.ON_ACCENT : Theme.TEXT;
		if (r[3] < 28) {
			middle(g, font, label, r[0], r[1], r[2], r[3], text);
			return;
		}
		int top = r[1] + (r[3] - 27) / 2;
		icon.draw(g, r[0] + (r[2] - 16) / 2, top, 16, on ? Theme.ON_ACCENT : Theme.ICON, on ? Theme.mix(Theme.ON_ACCENT, Theme.ACCENT, 0.5f) : Theme.ACCENT);
		middle(g, font, label, r[0], top + 17, r[2], 11, text);
	}

	/** A real button widget (focus, narration, sound) with SB-Rat's look. */
	public static Button button(Component label, int x, int y, int w, int h, Kind kind, Button.OnPress press) {
		return new TileButton(x, y, w, h, label, kind, press);
	}

	private static final class TileButton extends Button {
		private final Kind kind;

		TileButton(int x, int y, int w, int h, Component label, Kind kind, OnPress press) {
			super(x, y, w, h, label, press, DEFAULT_NARRATION);
			this.kind = kind;
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float delta) {
			button(g, new int[]{getX(), getY(), getWidth(), getHeight()}, getMessage().getString(), kind, active, isHoveredOrFocused());
		}
	}

	/** What a list shows while it's empty: a big quiet icon with a title and a line of help under it, in the middle. */
	public static void empty(GuiGraphicsExtractor g, Icon icon, String title, String help, int x, int y, int w, int h) {
		tile(g, x, y, w, h);
		List<String> lines = wrap(FONT, help, Math.min(w - 24, 260), 3);
		int ty = y + Math.max(4, (h - 48 - lines.size() * 11) / 2);
		if (h >= 80) icon.draw(g, x + (w - 32) / 2, ty - 4, 32, Theme.BUTTON_HOVER, Theme.mix(Theme.TILE, Theme.ACCENT, 0.6f));
		ty += h >= 80 ? 35 : 18;
		center(g, BOLD, title, x, w, ty, Theme.TEXT);
		for (String line : lines) center(g, FONT, line, x, w, ty += 12, Theme.MUTED);
	}

	/** The box behind a text field. */
	public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		Theme.soft(g, x, y, w, h, focused ? Theme.TILE_HOVER : Theme.TILE);
		if (focused) Theme.picked(g, x, y, w, h, Theme.ACCENT);
	}

	/** Room a search field's magnifying glass takes on the left. */
	public static final int SEARCH = 17;

	/** {@link #field} with a magnifying glass; its text starts at {@code x + SEARCH}. */
	public static void search(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		field(g, x, y, w, h, focused);
		int c = focused ? Theme.ACCENT : Theme.FAINT;
		Icon.SEARCH.draw(g, x + 5, y + (h - 9) / 2, 9, c, c);
	}

	/** Makes a text field match: no Minecraft border or shadow, and a hint in SB-Rat's color. */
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
			super(font, x + 6, y + (height - 8) / 2, width - 12, height - (height - 8) / 2, name);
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
