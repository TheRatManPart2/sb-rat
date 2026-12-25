package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.mixin.FontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The pieces SB-Rat's screens are built from: its fonts, tiles, buttons, switches, bars and search fields. */
public final class Ui {
	private Ui() {}

	/** Sharp at GUI scales 1 to 6: letters are drawn at exactly the size they show up on the screen. */
	private static final int SCALES = 6;

	/** Asks for {@link #BOLD}'s letters in the middle of other text; see {@link #bold}. */
	private static final FontDescription REAL_BOLD = new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "ui/bold"));
	private static final Letters BOLD_LETTERS = new Letters("bold");

	/** Normal text, bold names, small descriptions and window titles. All 9 high per line except {@link #TITLE}. */
	public static final Font FONT = new Font(new Letters("text"));
	public static final Font BOLD = new Font(BOLD_LETTERS);
	public static final Font SMALL = new Font(new Letters("small"));
	public static final Font TITLE = new Font(new Letters("title"));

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
	private static final Identifier TOOLTIP_PLAIN = Identifier.fromNamespaceAndPath("sbrat", "plain");

	/** The tooltip box to use where nothing else asked for one, or null for Minecraft's. */
	public static Identifier tooltipStyle() {
		SkyToolsConfig.Look look = SkyToolsConfig.get().look;
		if (!look.tooltips) return null;
		return look.theme.equals("Original") ? TOOLTIP : TOOLTIP_PLAIN;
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

	/** Swaps Minecraft's bold (every letter drawn twice, 1px apart) for the font's own bold letters. */
	public static Component bold(Component text) {
		if (!SkyToolsConfig.get().look.ownFont) return text;
		boolean[] any = {false};
		MutableComponent out = Component.empty();
		text.visit((style, part) -> {
			boolean swap = style.isBold() && FontDescription.DEFAULT.equals(style.getFont());
			any[0] |= swap;
			out.append(Component.literal(part).withStyle(swap ? style.withBold(false).withFont(REAL_BOLD) : style));
			return Optional.empty();
		}, Style.EMPTY);
		return any[0] ? out : text;
	}

	/** A window's title. {@code y} is the top of the capitals. */
	public static void title(GuiGraphicsExtractor g, String text, int x, int y, int color) {
		g.text(TITLE, text, x, y + (SkyToolsConfig.get().look.ownFont ? 2 : 1), color, false);
	}

	public static void right(GuiGraphicsExtractor g, Font font, String text, int right, int y, int color) {
		g.text(font, text, right - font.width(text), y, color, false);
	}

	public static void center(GuiGraphicsExtractor g, Font font, String text, int x, int w, int y, int color) {
		g.text(font, text, x + (w - font.width(text) + 1) / 2, y, color, false);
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

	/** The 2px accent outline around the picked tile. */
	public static void selected(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Theme.soft(g, x, y, w, h, Theme.ACCENT);
		Theme.panel(g, x + 2, y + 2, w - 4, h - 4, Theme.TILE_HOVER);
	}

	public static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double fraction, int color) {
		g.fill(x, y, x + w, y + h, Theme.TRACK);
		int f = (int) Math.round(w * Math.max(0, Math.min(1, fraction)));
		if (f > 0) g.fill(x, y, x + f, y + h, color);
	}

	/** A 16×9 square switch; {@code on} runs from 0 to 1 while it slides. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, float on, boolean faded) {
		int accent = faded ? Theme.mix(Theme.ACCENT, Theme.TILE_OFF, 0.55f) : Theme.ACCENT;
		Theme.panel(g, x, y, 16, 9, Theme.mix(Theme.TRACK, accent, on));
		int kx = x + 2 + Math.round(on * 6);
		g.fill(kx, y + 2, kx + 6, y + 7, Theme.mix(Theme.MUTED, Theme.ON_ACCENT, on));
	}

	/** An item slot, 17×17 with a 1px gap to the next one at 18. */
	public static void slot(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x, y, x + 17, y + 17, Theme.WINDOW);
	}

	public static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, double scroll, int max) {
		if (max <= 0) return;
		int barH = Math.max(18, h * h / (h + max));
		g.fill(x, y, x + 3, y + h, Theme.FOOT);
		int by = y + (int) Math.round((h - barH) * Math.min(1, scroll / max));
		g.fill(x, by, x + 3, by + barH, Theme.BUTTON_HOVER);
	}

	// ---------------------------------------------------------------- buttons and fields

	/** PRIMARY: the one main action. NEUTRAL: everything else. DANGER: things you can't take back. PLAIN: no body until hovered. */
	public enum Kind { PRIMARY, NEUTRAL, DANGER, DANGER_SOLID, PLAIN }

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
		center(g, font, fit(font, label, r[2] - 4), r[0], r[2], r[1] + (r[3] - 8) / 2, text);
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

	/** The box behind a text field. */
	public static void field(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean focused) {
		Theme.soft(g, x, y, w, h, focused ? Theme.TILE_HOVER : Theme.TILE);
		if (focused) Theme.softOutline(g, x, y, w, h, Theme.ACCENT);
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
