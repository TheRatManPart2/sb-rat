package com.sbrat.config.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.config.ui.Setting.Action;
import com.sbrat.config.ui.Setting.Category;
import com.sbrat.config.ui.Setting.Info;
import com.sbrat.config.ui.Setting.Section;
import com.sbrat.config.ui.Setting.Slider;
import com.sbrat.config.ui.Setting.StringList;
import com.sbrat.config.ui.Setting.Toggle;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.Theme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SB-Rat's settings: a compact dark window with categories on the left, a search box, one slim row per
 * option (toggle pills, sliders, list editors), and a footer that explains whatever you're hovering.
 * Right-click a row to reset it. Opened with /sbr (or /sbrat), Mod Menu, or the keybind.
 */
public final class SettingsScreen extends Screen {
	private static final int HEADER = 26;
	private static final int FOOTER = 28;
	private static final int SIDEBAR = 112;
	private static final int ROW = 18;
	/** A row with one line of description underneath (each extra line adds 10). */
	private static final int ROW_DESC = 28;
	/** Descriptions wrap to at most this many lines in the row; the footer always shows all of it. */
	private static final int DESC_LINES = 2;
	/** Friendly tips the footer cycles through while you're not hovering anything. */
	private static final String[] TIPS = {
			"Tip: just start typing to search for any setting.",
			"Tip: right-click a row to put it back the way it was.",
			"Tip: a small dot next to a name means you've changed it.",
			"Tip: Shift+click a choice (like Theme) to go back one.",
			"Tip: press R in game to open this screen any time.",
			"Tip: Ctrl+F jumps to the search box."};
	private static final int DESC_COLOR = 0xFF8C8CA4;
	private static final int SECTION = 18;
	private static final int PAD = 10;
	private static final int CAT_H_MAX = 19;

	/** Category row height: shrinks a little on small screens so every category fits. */
	private int catH() {
		return Math.max(13, Math.min(CAT_H_MAX, (h - HEADER - 6 - 26) / Math.max(1, categories.size())));
	}

	private enum Kind { TITLE, SECTION, SETTING, EMPTY }

	private record Row(Kind kind, Setting setting, String title, String subtitle, int y, int height) {}

	private static int lastCategory;

	private final Screen parent;
	private final List<Category> categories = SettingsRegistry.categories();
	private final Map<Toggle, Float> anim = new HashMap<>();
	private final String version = FabricLoader.getInstance().getModContainer("sbrat")
			.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	private static final String MINECRAFT = com.sbrat.feature.misc.AutoUpdater.targetMinecraft();

	private int category = lastCategory;
	private EditBox search;
	private double scroll;
	private double targetScroll;
	private int contentHeight;
	private List<Row> rows = List.of();
	private Slider dragging;
	private Setting hovered;

	// layout
	private int x0, y0, w, h;

	public SettingsScreen(Screen parent) {
		super(Component.literal("SB-Rat Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 560);
		h = Math.min(height - 16, 360);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		category = Math.max(0, Math.min(categories.size() - 1, category));

		String query = search == null ? "" : search.getValue();
		int[] sr = searchRect();
		search = new EditBox(font, sr[0] + 14, sr[1] + 4, sr[2] - 18 - com.sbrat.core.SearchClear.SPACE, 10, Component.literal("Search"));
		search.setBordered(false);
		search.setMaxLength(40);
		search.setTextColor(Theme.TEXT);
		search.setHint(Component.literal("Search settings…").withStyle(ChatFormatting.DARK_GRAY));
		search.setValue(query);
		search.setResponder(s -> {
			scroll = 0;
			targetScroll = 0;
		});
		addRenderableWidget(search);
	}

	// ---------------------------------------------------------------- layout helpers

	private int[] searchRect() {
		int sw = Math.min(150, w / 3);
		return new int[]{x0 + w - 26 - sw, y0 + 5, sw, 16};
	}

	/** The ✕ inside the search box that clears it. */
	private int[] clearRect() {
		int[] sr = searchRect();
		return com.sbrat.core.SearchClear.rect(sr[0], sr[1], sr[2], sr[3]);
	}

	private int[] closeRect() {
		return new int[]{x0 + w - 21, y0 + 5, 16, 16};
	}

	private int contentX() { return x0 + SIDEBAR; }
	private int contentY() { return y0 + HEADER; }
	private int contentW() { return w - SIDEBAR; }
	private int contentH() { return h - HEADER - FOOTER; }

	private int rowX() { return contentX() + PAD; }
	private int rowW() { return contentW() - PAD * 2 - 4; }

	private int[] doneRect() { return new int[]{x0 + w - 8 - 48, y0 + h - FOOTER + 6, 48, 16}; }
	private int[] hudRect() { int[] d = doneRect(); return new int[]{d[0] - 6 - 62, d[1], 62, 16}; }

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	private boolean inContent(double mx, double my) {
		return mx >= contentX() && mx < contentX() + contentW() && my >= contentY() && my < contentY() + contentH();
	}

	private String query() {
		return search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - contentH() + 6);
	}

	// ---------------------------------------------------------------- rows

	private List<Row> buildRows() {
		List<Row> out = new ArrayList<>();
		int y = 6;
		String q = query();
		if (q.isEmpty()) {
			Category c = categories.get(category);
			int th = titleHeight(c.blurb());
			out.add(new Row(Kind.TITLE, null, c.name(), c.blurb(), y, th));
			y += th + 2;
			for (Section sec : c.sections()) {
				out.add(new Row(Kind.SECTION, null, sec.title(), sec.description(), y, SECTION));
				y += SECTION;
				for (Setting s : sec.settings()) {
					int rh = s instanceof Info ? infoHeight((Info) s) : rowHeight(s);
					out.add(new Row(Kind.SETTING, s, null, null, y, rh));
					y += rh;
				}
				y += 6;
			}
		} else {
			int found = 0;
			List<Row> results = new ArrayList<>();
			int ry = y + 32;
			for (Category c : categories) {
				if (c.name().equals("General")) continue; // its quick switches repeat other rows
				for (Section sec : c.sections()) {
					boolean secMatch = sec.title().toLowerCase(Locale.ROOT).contains(q);
					List<Setting> hits = new ArrayList<>();
					for (Setting s : sec.settings()) {
						if (s instanceof Info) continue;
						if (secMatch || s.name.toLowerCase(Locale.ROOT).contains(q)
								|| s.description.toLowerCase(Locale.ROOT).contains(q)) hits.add(s);
					}
					if (hits.isEmpty()) continue;
					results.add(new Row(Kind.SECTION, null, c.name() + " › " + sec.title(), "", ry, SECTION));
					ry += SECTION;
					for (Setting s : hits) {
						int rh = rowHeight(s);
						results.add(new Row(Kind.SETTING, s, null, null, ry, rh));
						ry += rh;
						found++;
					}
					ry += 6;
				}
			}
			out.add(new Row(Kind.TITLE, null, "Search",
					found == 0 ? "Nothing matches \"" + search.getValue().trim() + "\". Try a shorter or different word."
							: found + (found == 1 ? " setting matches" : " settings match") + " \"" + search.getValue().trim() + "\".", y, 32));
			out.addAll(results);
			y = ry;
		}
		contentHeight = y;
		return out;
	}

	private int rowHeight(Setting s) {
		return s.shownDescription().isEmpty() ? ROW : ROW_DESC + (descLines(s).size() - 1) * 10;
	}

	/** The description lines drawn inside a row: wrapped, at most {@link #DESC_LINES}, the last one cut with "…". */
	private List<String> descLines(Setting s) {
		String d = s.shownDescription();
		if (d.isEmpty()) return List.of();
		int maxW = Math.max(40, rowW() - controlWidth(s) - 16);
		List<String> out = new ArrayList<>();
		String rest = d;
		while (!rest.isEmpty() && out.size() < DESC_LINES) {
			if (out.size() == DESC_LINES - 1 || font.width(rest) <= maxW) {
				out.add(fit(rest, maxW));
				break;
			}
			String part = font.plainSubstrByWidth(rest, maxW);
			int cut = part.lastIndexOf(' ');
			if (cut > 0) part = part.substring(0, cut);
			out.add(part);
			rest = rest.substring(part.length()).stripLeading();
		}
		return out;
	}

	private int infoHeight(Info info) {
		return font.split(Component.literal(info.name), rowW()).size() * 10 + 4;
	}

	private int titleHeight(String subtitle) {
		return 15 + Math.max(1, font.split(Component.literal(subtitle), rowW()).size()) * 10 + 4;
	}

	/** Cuts text to a width, ending with "…" when it had to cut. */
	private String fit(String text, int maxW) {
		if (font.width(text) <= maxW) return text;
		return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	private Row rowAt(double mx, double my) {
		if (!inContent(mx, my)) return null;
		int top = contentY() - (int) Math.round(scroll);
		for (Row r : rows) {
			int ry = top + r.y();
			if (my >= ry && my < ry + r.height()) return r;
		}
		return null;
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		scroll += (targetScroll - scroll) * 0.45;
		if (Math.abs(targetScroll - scroll) < 0.5) scroll = targetScroll;
		rows = buildRows();
		targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll));

		// window: a soft shadow, a body tinted by the theme, a gradient header and sidebar
		Theme.window(g, x0, y0, w, h);
		Theme.hgrad(g, x0 + 1, y0 + 1, w - 2, HEADER - 2, Theme.HEADER_FROM, Theme.HEADER_TO);
		Theme.vgrad(g, x0 + 1, y0 + HEADER, SIDEBAR - 1, h - HEADER - 1, Theme.BG_SIDE, Theme.withAlpha(Theme.BG_SIDE, 0x90));
		g.fill(x0, y0 + HEADER - 1, x0 + w, y0 + HEADER, Theme.LINE);
		Theme.accentLine(g, x0 + 1, y0 + HEADER - 1, w - 2);
		g.fill(x0 + SIDEBAR, y0 + HEADER, x0 + SIDEBAR + 1, y0 + h - 1, Theme.LINE);
		g.fill(x0 + SIDEBAR + 1, y0 + h - FOOTER, x0 + w - 1, y0 + h - FOOTER + 1, Theme.LINE);
		Theme.outline(g, x0, y0, w, h, 0x30FFFFFF);

		drawHeader(g, mx, my);
		drawSidebar(g, mx, my);
		drawContent(g, mx, my);
		drawFooter(g, mx, my);

		super.extractRenderState(g, mx, my, delta); // the search box
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		int ty = y0 + (HEADER - 8) / 2;
		Component logo = Component.literal("SB-Rat").withStyle(s -> s.withBold(true));
		// a little two-tone gem in the theme's colors, then the name
		Theme.panel(g, x0 + 10, ty, 7, 8, Theme.ACCENT);
		Theme.vgrad(g, x0 + 11, ty + 1, 5, 6, Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.25f), Theme.TEAL);
		int lx = x0 + 22;
		g.text(font, logo, lx, ty, Theme.TEXT, false);
		int sepX = lx + font.width(logo) + 7;
		g.fill(sepX, ty - 1, sepX + 1, ty + 9, Theme.LINE);
		String where = query().isEmpty() ? categories.get(category).name() : "Search";
		int[] srr = searchRect();
		g.text(font, fit(where, Math.max(0, srr[0] - sepX - 14)), sepX + 7, ty, Theme.MUTED, false);

		int[] sr = searchRect();
		boolean focused = search.isFocused();
		Theme.panel(g, sr[0], sr[1], sr[2], sr[3], Theme.ROW);
		Theme.outline(g, sr[0], sr[1], sr[2], sr[3], focused ? Theme.withAlpha(Theme.ACCENT, 0xAA) : 0x1AFFFFFF);
		g.text(font, "⌕", sr[0] + 4, sr[1] + 4, focused ? Theme.ACCENT : Theme.FAINT, false);
		if (!search.getValue().isEmpty()) com.sbrat.core.SearchClear.draw(g, font, clearRect(), mx, my, 0);

		int[] cr = closeRect();
		boolean hc = in(cr, mx, my);
		if (hc) Theme.panel(g, cr[0], cr[1], cr[2], cr[3], Theme.ROW_HOVER);
		g.text(font, "✕", cr[0] + (cr[2] - font.width("✕")) / 2, cr[1] + 4, hc ? Theme.TEXT : Theme.FAINT, false);
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		boolean searching = !query().isEmpty();
		int y = y0 + HEADER + 6;
		for (int i = 0; i < categories.size(); i++) {
			Category c = categories.get(i);
			int[] r = {x0 + 5, y, SIDEBAR - 10, catH() - 2};
			boolean sel = i == category && !searching;
			boolean hov = in(r, mx, my);
			if (sel) {
				Theme.panel(g, r[0], r[1], r[2], r[3], Theme.ROW);
				Theme.hgrad(g, r[0] + 1, r[1], r[2] - 2, r[3], Theme.withAlpha(Theme.ACCENT, 0x38), Theme.withAlpha(Theme.ACCENT, 0x00));
				Theme.vgrad(g, r[0], r[1] + 3, 2, r[3] - 6, Theme.ACCENT, Theme.TEAL);
			} else if (hov) {
				Theme.panel(g, r[0], r[1], r[2], r[3], Theme.ROW);
			}
			int color = sel ? Theme.TEXT : hov ? 0xFFC8C8D4 : Theme.MUTED;
			int ty = r[1] + Math.max(1, (r[3] - 8) / 2 + 1);
			g.text(font, c.icon(), r[0] + 9, ty, sel ? Theme.ACCENT : Theme.FAINT, false);
			g.text(font, c.name(), r[0] + 23, ty, color, false);
			y += catH();
		}
		int by = y0 + h - 22;
		g.text(font, "v" + version + (MINECRAFT == null ? "" : " · MC " + MINECRAFT), x0 + 12, by, Theme.FAINT, false);
		g.text(font, "by TheRatManPart2", x0 + 12, by + 10, 0xFF4A4A5C, false);
	}

	private void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		int cx = contentX(), cy = contentY(), cw = contentW(), ch = contentH();
		int rx = rowX(), rw = rowW();
		hovered = null;
		g.enableScissor(cx + 1, cy, cx + cw - 1, cy + ch);
		int top = cy - (int) Math.round(scroll);
		boolean mouseIn = inContent(mx, my);
		for (Row r : rows) {
			int ry = top + r.y();
			if (ry + r.height() < cy || ry > cy + ch) continue;
			switch (r.kind()) {
				case TITLE -> {
					g.text(font, Component.literal(r.title()).withStyle(s -> s.withBold(true)), rx, ry + 2, Theme.TEXT, false);
					int sy = ry + 15;
					for (FormattedCharSequence line : font.split(Component.literal(r.subtitle()), rw)) {
						g.text(font, line, rx, sy, Theme.MUTED, false);
						sy += 10;
					}
				}
				case SECTION -> {
					String t = r.title().toUpperCase(Locale.ROOT);
					g.text(font, t, rx, ry + 6, Theme.MUTED, false);
					int after = rx + font.width(t) + 6;
					if (!r.subtitle().isEmpty()) {
						String d = fit(r.subtitle(), Math.max(0, rx + rw - after - 10));
						g.text(font, d, after, ry + 6, Theme.FAINT, false);
						after += font.width(d) + 6;
					}
					if (after < rx + rw) g.fill(after, ry + 10, rx + rw, ry + 11, Theme.LINE);
				}
				case SETTING -> {
					boolean hov = mouseIn && my >= ry && my < ry + r.height();
					if (hov && !(r.setting() instanceof Info)) hovered = r.setting();
					drawSetting(g, r.setting(), rx, ry, rw, r.height(), hov, mx);
				}
				case EMPTY -> { }
			}
		}
		g.disableScissor();

		int max = maxScroll();
		if (max > 0) {
			int barH = Math.max(18, ch * ch / Math.max(1, contentHeight));
			int barY = cy + 2 + (int) ((ch - 4 - barH) * (scroll / max));
			Theme.panel(g, cx + cw - 4, barY, 2, barH, 0x40FFFFFF);
		}
	}

	private void drawSetting(GuiGraphicsExtractor g, Setting s, int rx, int ry, int rw, int rh, boolean hov, int mx) {
		if (s instanceof Info info) {
			int y = ry + 2;
			for (FormattedCharSequence line : font.split(Component.literal(info.name), rw)) {
				g.text(font, line, rx, y, Theme.MUTED, false);
				y += 10;
			}
			return;
		}
		if (hov) Theme.panel(g, rx - 5, ry, rw + 10, rh - 1, Theme.ROW_HOVER);
		else g.fill(rx + 6, ry + rh - 1, rx + rw, ry + rh, 0x0CFFFFFF); // a faint line between rows
		boolean faded = s.faded();
		int textColor = faded ? Theme.FAINT : Theme.TEXT;
		List<String> desc = descLines(s);
		boolean twoLines = !desc.isEmpty() && rh >= ROW_DESC;
		int ty = twoLines ? ry + 5 : ry + (rh - 8) / 2;
		if (s.modified()) Theme.panel(g, rx - 1, ty + 2, 3, 3, Theme.ACCENT);
		int controlW = controlWidth(s);
		String name = s.name;
		name = fit(name, rw - controlW - 14);
		g.text(font, name, rx + 6, ty, textColor, false);
		if (twoLines) {
			int dy = ty + 11;
			for (String line : desc) {
				g.text(font, line, rx + 6, dy, faded ? Theme.FAINT : DESC_COLOR, false);
				dy += 10;
			}
		}
		int py = ry + (rh - 16) / 2; // buttons stay 16 high whatever the row height

		int right = rx + rw;
		if (s instanceof Toggle t) {
			float target = t.get() ? 1f : 0f;
			float a = anim.getOrDefault(t, target);
			a += (target - a) * 0.35f;
			if (Math.abs(target - a) < 0.02f) a = target;
			anim.put(t, a);
			int sw = 20, sh = 10, sx = right - sw, sy = ry + (rh - sh) / 2;
			int track = Theme.mix(0xFF2C2C38, faded ? Theme.ACCENT_DIM : Theme.ACCENT, a);
			int track2 = Theme.mix(0xFF2C2C38, faded ? Theme.ACCENT_DIM : Theme.mix(Theme.ACCENT, Theme.TEAL, 0.5f), a);
			Theme.panel(g, sx, sy, sw, sh, track);
			Theme.hgrad(g, sx + 1, sy + 1, sw - 2, sh - 2, track, track2);
			int kx = sx + 1 + Math.round(a * (sw - 10));
			Theme.panel(g, kx, sy + 1, 8, 8, a > 0.5f ? 0xFFFFFFFF : 0xFF9A9AAA);
			String state = t.get() ? "On" : "Off";
			g.text(font, state, sx - 5 - font.width(state), ry + (rh - 8) / 2,
					t.get() ? (faded ? Theme.FAINT : Theme.withAlpha(Theme.ACCENT, 0xFF)) : Theme.FAINT, false);
		} else if (s instanceof Slider sl) {
			int tw = sliderTrackWidth(), tx = right - tw, tyy = ry + rh / 2 - 1;
			g.fill(tx, tyy, tx + tw, tyy + 2, 0xFF30303F);
			int fx = tx + Math.round(sl.fraction() * tw);
			if (faded) g.fill(tx, tyy, fx, tyy + 2, Theme.ACCENT_DIM);
			else Theme.hgrad(g, tx, tyy, Math.max(1, fx - tx), 2, Theme.ACCENT, Theme.mix(Theme.ACCENT, Theme.TEAL, sl.fraction()));
			boolean active = dragging == sl;
			Theme.panel(g, fx - 2, tyy - 4, 5, 10, active || hov ? 0xFFFFFFFF : 0xFFD8D8E4);
			String v = sl.display();
			g.text(font, v, tx - 6 - font.width(v), ry + (rh - 8) / 2, hov || active ? Theme.TEXT : Theme.MUTED, false);
		} else if (s instanceof StringList l) {
			String label = "Edit · " + l.get().size();
			pill(g, right - controlW, py, controlW, 16, label, hov && mx >= right - controlW);
		} else if (s instanceof Action act) {
			pill(g, right - controlW, py, controlW, 16, act.button, hov && mx >= right - controlW);
		} else if (s instanceof Setting.Choice ch) {
			pill(g, right - controlW, py, controlW, 16, "‹ " + ch.get() + " ›", hov && mx >= right - controlW);
		} else if (s instanceof Setting.Color col) {
			int sw = 22, sh = 11, sx = right - sw, sy = ry + (rh - sh) / 2;
			g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000 | col.get());
			Theme.outline(g, sx, sy, sw, sh, hov ? 0xCCFFFFFF : 0x50FFFFFF);
			String hex = String.format("#%06X", col.get());
			g.text(font, hex, sx - 6 - font.width(hex), ry + (rh - 8) / 2, hov ? Theme.TEXT : Theme.MUTED, false);
		}
		if (faded) g.fill(rx - 5, ry, rx + rw + 5, ry + rh - 1, 0x40111118);
	}

	private int sliderTrackWidth() {
		return Math.min(90, rowW() / 3);
	}

	private int controlWidth(Setting s) {
		if (s instanceof Toggle) return 20 + 5 + font.width("Off");
		if (s instanceof Slider sl) return sliderTrackWidth() + 6 + font.width(sl.display());
		if (s instanceof StringList l) return font.width("Edit · " + l.get().size()) + 14;
		if (s instanceof Action a) return Math.max(40, font.width(a.button) + 16);
		if (s instanceof Setting.Color) return 28 + font.width("#000000");
		if (s instanceof Setting.Choice ch) {
			int w = 40;
			for (String o : ch.options) w = Math.max(w, font.width("‹ " + o + " ›") + 14);
			return w;
		}
		return 0;
	}

	/** A plain outlined button; brighter when hovered. */
	private void pill(GuiGraphicsExtractor g, int x, int y, int pw, int ph, String label, boolean hover) {
		Theme.panel(g, x, y, pw, ph, hover ? Theme.ROW_HOVER : Theme.ROW);
		Theme.outline(g, x, y, pw, ph, hover ? Theme.withAlpha(Theme.ACCENT, 0xAA) : 0x22FFFFFF);
		g.text(font, label, x + (pw - font.width(label)) / 2, y + (ph - 8) / 2, hover ? Theme.TEXT : 0xFFC8C8D4, false);
	}

	private void drawFooter(GuiGraphicsExtractor g, int mx, int my) {
		int fx = contentX() + PAD;
		int fy = y0 + h - FOOTER + 5;
		int[] hud = hudRect();
		int maxW = hud[0] - 8 - fx;
		String about = hovered == null ? "" : hovered.shownDescription();
		if (hovered != null && hovered.modified()) about = (about.isEmpty() ? "" : about + " ") + "(You've changed this. Right-click to undo.)";
		if (!about.isEmpty()) {
			List<FormattedCharSequence> lines = font.split(Component.literal(about), maxW);
			int y = lines.size() == 1 ? fy + 5 : fy;
			for (int i = 0; i < Math.min(2, lines.size()); i++) {
				g.text(font, lines.get(i), fx, y, Theme.MUTED, false);
				y += 10;
			}
		} else {
			String hint = fit(TIPS[(int) (System.currentTimeMillis() / 6000 % TIPS.length)], maxW);
			g.text(font, hint, fx, fy + 5, Theme.FAINT, false);
		}
		pill(g, hud[0], hud[1], hud[2], hud[3], "HUD layout", in(hud, mx, my));
		int[] done = doneRect();
		boolean hd = in(done, mx, my);
		Theme.accentButton(g, done[0], done[1], done[2], done[3], hd);
		g.text(font, "Done", done[0] + (done[2] - font.width("Done")) / 2, done[1] + 4, 0xFFFFFFFF, false);
	}

	// ---------------------------------------------------------------- input

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int button = event.button();

		if (com.sbrat.core.SearchClear.clicked(search, clearRect(), event)) {
			click();
			search.setValue("");
			setFocused(search);
			search.setFocused(true);
			return true;
		}
		if (in(searchRect(), mx, my)) {
			setFocused(search);
			search.setFocused(true);
			super.mouseClicked(event, doubleClick);
			return true;
		}
		if (search.isFocused()) {
			search.setFocused(false);
			setFocused(null);
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT && in(closeRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT && in(doneRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		if (button == InputConstants.MOUSE_BUTTON_LEFT && in(hudRect(), mx, my)) {
			click();
			SkyToolsConfig.save();
			minecraft.setScreenAndShow(new HudEditorScreen(this));
			return true;
		}
		// sidebar
		int y = y0 + HEADER + 6;
		for (int i = 0; i < categories.size(); i++) {
			if (button == InputConstants.MOUSE_BUTTON_LEFT && in(new int[]{x0 + 5, y, SIDEBAR - 10, catH() - 2}, mx, my)) {
				category = i;
				lastCategory = i;
				search.setValue("");
				scroll = 0;
				targetScroll = 0;
				click();
				return true;
			}
			y += catH();
		}
		// rows
		Row r = rowAt(mx, my);
		if (r != null && r.setting() != null && !(r.setting() instanceof Info)) {
			Setting s = r.setting();
			if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
				s.reset();
				SkyToolsConfig.save();
				click();
				return true;
			}
			if (button == InputConstants.MOUSE_BUTTON_LEFT) {
				if (s instanceof Toggle t) {
					t.flip();
					SkyToolsConfig.save();
					click();
				} else if (s instanceof Slider sl) {
					int tw = sliderTrackWidth(), tx = rowX() + rowW() - tw;
					if (mx >= tx - 6) {
						dragging = sl;
						sl.setFraction((mx - tx) / tw);
					}
				} else if (s instanceof StringList l) {
					click();
					minecraft.setScreenAndShow(new ListEditScreen(this, l));
				} else if (s instanceof Action a) {
					click();
					SkyToolsConfig.save();
					a.run(this);
				} else if (s instanceof Setting.Choice ch) {
					if (minecraft.hasShiftDown()) ch.previous();
					else ch.next();
					SkyToolsConfig.save();
					click();
				} else if (s instanceof Setting.Color col) {
					col.next();
					SkyToolsConfig.save();
					click();
				}
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			int tw = sliderTrackWidth(), tx = rowX() + rowW() - tw;
			dragging.setFraction((event.x() - tx) / tw);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null) {
			dragging = null;
			SkyToolsConfig.save();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (inContent(mx, my) || mx >= x0 && mx < x0 + w && my >= y0 && my < y0 + h) {
			targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll - dy * 28));
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F && event.hasControlDown()) {
			setFocused(search);
			search.setFocused(true);
			return true;
		}
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && search.isFocused() && !search.getValue().isEmpty()) {
			search.setValue("");
			return true;
		}
		if (!search.isFocused()) {
			if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEDOWN) {
				targetScroll = Math.min(maxScroll(), targetScroll + (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN ? 28 : contentH() - 20));
				return true;
			}
			if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_UP || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_PAGEUP) {
				targetScroll = Math.max(0, targetScroll - (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_UP ? 28 : contentH() - 20));
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!search.isFocused() && Character.isLetterOrDigit(event.codepoint())) {
			setFocused(search);
			search.setFocused(true);
		}
		return super.charTyped(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}

	// ---- used by the self-test ----

	public int categoryCount() { return categories.size(); }

	public void showCategory(int i) {
		category = i;
		search.setValue("");
		scroll = targetScroll = 0;
	}

	public void searchFor(String q) { search.setValue(q); }

	/** Setting rows currently listed (after the last frame). */
	public int settingRowCount() {
		int n = 0;
		for (Row r : rows) if (r.kind() == Kind.SETTING) n++;
		return n;
	}
}
