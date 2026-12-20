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
 *
 * <p>Getting around: the open category lists its sections under it in the sidebar (click one to jump there, the
 * one you're reading is lit up), search result headings open that section in its page, Tab / Shift+Tab switch
 * category, Ctrl+↑ / Ctrl+↓ jump between sections, Home / End go to the top or bottom, Enter in the search box
 * opens the first match, and each category remembers how far down you were.
 */
public final class SettingsScreen extends Screen {
	/** The HUD category's icon: drawn as a little old CRT television rather than a font glyph. */
	static final String CRT_ICON = "\uD83D\uDCFA";

	/**
	 * An 11×10 pixel-art CRT TV: two antennas, a rounded cabinet with a bulging screen (with a glint of
	 * light in its corner), two knobs on the side and little feet.
	 */
	private static void crt(GuiGraphicsExtractor g, int x, int y, int color) {
		int dim = Theme.withAlpha(color, 0x55);
		// antennas
		g.fill(x + 3, y, x + 4, y + 1, color);
		g.fill(x + 4, y + 1, x + 5, y + 2, color);
		g.fill(x + 7, y, x + 8, y + 1, color);
		g.fill(x + 6, y + 1, x + 7, y + 2, color);
		// cabinet outline (rounded)
		Theme.outline(g, x, y + 2, 11, 7, color);
		// screen, slightly rounded, with a glint
		Theme.panel(g, x + 2, y + 4, 5, 3, dim);
		g.fill(x + 3, y + 4, x + 4, y + 5, color);
		// knobs
		g.fill(x + 8, y + 4, x + 9, y + 5, color);
		g.fill(x + 8, y + 6, x + 9, y + 7, color);
		// feet
		g.fill(x + 2, y + 9, x + 3, y + 10, color);
		g.fill(x + 8, y + 9, x + 9, y + 10, color);
	}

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
			"Tip: Ctrl+F jumps to the search box.",
			"Tip: Tab and Shift+Tab switch category.",
			"Tip: click a section under the category on the left to jump to it.",
			"Tip: Ctrl+↑ and Ctrl+↓ jump between sections; Home and End go to the top or bottom.",
			"Tip: click a heading in the search results to open that section in its page."};
	/** Height of a section entry under the open category in the sidebar. */
	private static final int SUB_H = 12;
	private static final int DESC_COLOR = 0xFF8C8CA4;
	private static final int SECTION = 18;
	private static final int PAD = 10;
	private static final int CAT_H_MAX = 19;

	/** Category row height: shrinks a little on small screens so every category fits. */
	private int catH() {
		return Math.max(13, Math.min(CAT_H_MAX, (sideBottom() - sideTop()) / Math.max(1, categories.size())));
	}

	private enum Kind { TITLE, SECTION, SETTING, EMPTY }

	/** One content row. For section headings, {@code cat} / {@code sec} say which category and section it is. */
	private record Row(Kind kind, Setting setting, String title, String subtitle, int y, int height, int cat, int sec) {
		Row(Kind kind, Setting setting, String title, String subtitle, int y, int height) {
			this(kind, setting, title, subtitle, y, height, -1, -1);
		}
	}

	/** One sidebar entry: a category ({@code sec == -1}) or one of the open category's sections. y is from the list's top. */
	private record Side(int cat, int sec, int y, int height) {}

	private static int lastCategory;
	/** How far down each category was scrolled, so coming back (or reopening the screen) lands where you left off. */
	private static final Map<Integer, Double> SAVED_SCROLL = new HashMap<>();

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
	/** True while the mouse is over a search result heading (the footer says what clicking it does). */
	private boolean hoveredHeading;
	private boolean searching;
	private double sideScroll;
	/** The section last jumped to; it stays lit in the sidebar until you scroll away (the last ones can't reach the top). */
	private int jumpSec = -1;
	private double jumpScroll = -1;

	// layout
	private int x0, y0, w, h;

	public SettingsScreen(Screen parent) {
		super(Component.literal("SB-Rat Settings"));
		this.parent = parent;
		scroll = targetScroll = SAVED_SCROLL.getOrDefault(category, 0.0);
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
		searching = !query.trim().isEmpty();
		search.setResponder(s -> {
			boolean now = !s.trim().isEmpty();
			if (now && !searching) SAVED_SCROLL.put(category, targetScroll);
			searching = now;
			// results start at the top; clearing the search goes back to where you were in the page
			scroll = targetScroll = now ? 0 : SAVED_SCROLL.getOrDefault(category, 0.0);
		});
		addRenderableWidget(search);
		revealCategoryInSidebar();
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

	// ---------------------------------------------------------------- sidebar & jumping around

	private int sideTop() { return y0 + HEADER + 6; }
	private int sideBottom() { return y0 + h - 26; }

	/** The categories, with the open one's sections listed under it (not while searching, or with only one section). */
	private List<Side> sideItems() {
		List<Side> out = new ArrayList<>();
		int y = 0, ch = catH();
		for (int i = 0; i < categories.size(); i++) {
			out.add(new Side(i, -1, y, ch));
			y += ch;
			List<Section> secs = categories.get(i).sections();
			if (i == category && !searching && secs.size() > 1) {
				for (int j = 0; j < secs.size(); j++) {
					out.add(new Side(i, j, y, SUB_H));
					y += SUB_H;
				}
				y += 3;
			}
		}
		return out;
	}

	private int maxSideScroll() {
		List<Side> items = sideItems();
		Side last = items.get(items.size() - 1);
		return Math.max(0, last.y() + last.height() - (sideBottom() - sideTop()));
	}

	/** Scrolls the sidebar so the open category and as many of its sections as fit are in view. */
	private void revealCategoryInSidebar() {
		int area = sideBottom() - sideTop();
		int top = -1, bottom = 0;
		for (Side s : sideItems()) {
			if (s.cat() != category) continue;
			if (top < 0) top = s.y();
			bottom = s.y() + s.height();
		}
		if (top < 0) return;
		if (top < sideScroll) sideScroll = top;
		else if (bottom > sideScroll + area) sideScroll = Math.min(top, bottom - area);
		sideScroll = Math.max(0, Math.min(maxSideScroll(), sideScroll));
	}

	/** The section you're reading: the last heading at or above the top of the view (or the one you just jumped to). */
	private int currentSection() {
		if (jumpSec >= 0 && Math.abs(targetScroll - jumpScroll) < 1) return jumpSec;
		jumpSec = -1;
		int cur = 0;
		for (Row r : rows) {
			if (r.kind() == Kind.SECTION && r.sec() >= 0 && r.y() <= scroll + 14) cur = r.sec();
		}
		return cur;
	}

	private void selectCategory(int i) {
		if (!searching) SAVED_SCROLL.put(category, targetScroll);
		category = i;
		lastCategory = i;
		jumpSec = -1;
		search.setValue("");
		searching = false;
		scroll = targetScroll = SAVED_SCROLL.getOrDefault(i, 0.0);
		rows = buildRows();
		targetScroll = scroll = Math.max(0, Math.min(maxScroll(), targetScroll));
		revealCategoryInSidebar();
	}

	/** Opens a category scrolled to one of its sections (the first one shows the page's title too). */
	private void jumpTo(int cat, int sec) {
		if (cat != category || searching) selectCategory(cat);
		rows = buildRows();
		double to = 0;
		if (sec > 0) {
			for (Row r : rows) {
				if (r.kind() == Kind.SECTION && r.sec() == sec) {
					to = r.y() - 4;
					break;
				}
			}
		}
		targetScroll = Math.max(0, Math.min(maxScroll(), to));
		jumpSec = sec;
		jumpScroll = targetScroll;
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
			for (int si = 0; si < c.sections().size(); si++) {
				Section sec = c.sections().get(si);
				out.add(new Row(Kind.SECTION, null, sec.title(), sec.description(), y, SECTION, category, si));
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
			for (int ci = 0; ci < categories.size(); ci++) {
				Category c = categories.get(ci);
				if (c.name().equals("General")) continue; // its quick switches repeat other rows
				boolean catMatch = c.name().toLowerCase(Locale.ROOT).contains(q);
				for (int si = 0; si < c.sections().size(); si++) {
					Section sec = c.sections().get(si);
					boolean secMatch = catMatch || sec.title().toLowerCase(Locale.ROOT).contains(q);
					List<Setting> hits = new ArrayList<>();
					for (Setting s : sec.settings()) {
						if (s instanceof Info) continue;
						if (secMatch || s.name.toLowerCase(Locale.ROOT).contains(q)
								|| s.description.toLowerCase(Locale.ROOT).contains(q)) hits.add(s);
					}
					if (hits.isEmpty()) continue;
					results.add(new Row(Kind.SECTION, null, c.name() + " › " + sec.title(), "", ry, SECTION, ci, si));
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
					com.sbrat.util.EasterEgg.longReply(search.getValue()) != null ? com.sbrat.util.EasterEgg.longReply(search.getValue())
							: found == 0 ? "Nothing matches \"" + search.getValue().trim() + "\". Try a shorter or different word."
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
		sideScroll = Math.max(0, Math.min(maxSideScroll(), sideScroll));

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
		String where = "Search";
		if (query().isEmpty()) {
			Category c = categories.get(category);
			where = c.name();
			// once the page title has scrolled away, say which section you're in
			if (scroll > 12 && c.sections().size() > 1) where += " › " + c.sections().get(currentSection()).title();
		}
		int[] srr = searchRect();
		g.text(font, fit(where, Math.max(0, srr[0] - sepX - 14)), sepX + 7, ty, Theme.MUTED, false);

		int[] sr = searchRect();
		boolean focused = search.isFocused();
		Theme.panel(g, sr[0], sr[1], sr[2], sr[3], Theme.ROW);
		Theme.outline(g, sr[0], sr[1], sr[2], sr[3], focused ? Theme.withAlpha(Theme.ACCENT, 0xAA) : 0x1AFFFFFF);
		g.text(font, "⌕", sr[0] + 4, sr[1] + 4, focused ? Theme.ACCENT : Theme.FAINT, false);
		com.sbrat.core.SearchClear.draw(g, font, clearRect(), mx, my, 0, !search.getValue().isEmpty());

		int[] cr = closeRect();
		boolean hc = in(cr, mx, my);
		if (hc) Theme.panel(g, cr[0], cr[1], cr[2], cr[3], Theme.ROW_HOVER);
		g.text(font, "✕", cr[0] + (cr[2] - font.width("✕")) / 2, cr[1] + 4, hc ? Theme.TEXT : Theme.FAINT, false);
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		int top = sideTop() - (int) Math.round(sideScroll), bottom = sideBottom();
		int cur = searching ? -1 : currentSection();
		boolean inSide = mx >= x0 && mx < x0 + SIDEBAR && my >= sideTop() && my < bottom;
		g.enableScissor(x0 + 1, sideTop() - 2, x0 + SIDEBAR, bottom);
		for (Side it : sideItems()) {
			int[] r = it.sec() < 0 ? new int[]{x0 + 5, top + it.y(), SIDEBAR - 10, catH() - 2}
					: new int[]{x0 + 5, top + it.y(), SIDEBAR - 10, it.height()};
			if (r[1] + r[3] < sideTop() - 2 || r[1] > bottom) continue;
			boolean hov = inSide && in(r, mx, my);
			if (it.sec() < 0) {
				Category c = categories.get(it.cat());
				boolean sel = it.cat() == category && !searching;
				if (sel) {
					Theme.panel(g, r[0], r[1], r[2], r[3], Theme.ROW);
					Theme.hgrad(g, r[0] + 1, r[1], r[2] - 2, r[3], Theme.withAlpha(Theme.ACCENT, 0x38), Theme.withAlpha(Theme.ACCENT, 0x00));
					Theme.vgrad(g, r[0], r[1] + 3, 2, r[3] - 6, Theme.ACCENT, Theme.TEAL);
				} else if (hov) {
					Theme.panel(g, r[0], r[1], r[2], r[3], Theme.ROW);
				}
				int color = sel ? Theme.TEXT : hov ? 0xFFC8C8D4 : Theme.MUTED;
				int ty = r[1] + Math.max(1, (r[3] - 8) / 2 + 1);
				if (CRT_ICON.equals(c.icon())) crt(g, r[0] + 8, ty - 1, sel ? Theme.ACCENT : Theme.FAINT);
				else g.text(font, c.icon(), r[0] + 9, ty, sel ? Theme.ACCENT : Theme.FAINT, false);
				g.text(font, c.name(), r[0] + 23, ty, color, false);
			} else {
				// the open category's sections, on a thin guide line; the one you're reading is lit
				boolean now = it.sec() == cur;
				if (hov) Theme.panel(g, r[0] + 14, r[1], r[2] - 14, r[3], Theme.ROW);
				g.fill(r[0] + 11, r[1], r[0] + 12, r[1] + r[3], now ? Theme.ACCENT : Theme.LINE);
				String t = fit(categories.get(it.cat()).sections().get(it.sec()).title(), r[2] - 22);
				g.text(font, t, r[0] + 18, r[1] + (r[3] - 8) / 2, now ? Theme.TEXT : hov ? 0xFFC8C8D4 : Theme.FAINT, false);
			}
		}
		g.disableScissor();
		int max = maxSideScroll();
		if (max > 0) {
			int area = bottom - sideTop();
			int total = area + max;
			int barH = Math.max(14, area * area / total);
			int barY = sideTop() + (int) ((area - barH) * (sideScroll / max));
			Theme.panel(g, x0 + SIDEBAR - 4, barY, 2, barH, 0x30FFFFFF);
		}
		int by = y0 + h - 22;
		g.text(font, "v" + version + (MINECRAFT == null ? "" : " · MC " + MINECRAFT), x0 + 12, by, Theme.FAINT, false);
		g.text(font, "by TheRatManPart2", x0 + 12, by + 10, 0xFF4A4A5C, false);
	}

	/** The sidebar entry under the mouse, or null. */
	private Side sideAt(double mx, double my) {
		if (mx < x0 + 5 || mx >= x0 + SIDEBAR - 5 || my < sideTop() || my >= sideBottom()) return null;
		int top = sideTop() - (int) Math.round(sideScroll);
		for (Side it : sideItems()) {
			int hgt = it.sec() < 0 ? catH() - 2 : it.height();
			if (my >= top + it.y() && my < top + it.y() + hgt) return it;
		}
		return null;
	}

	private void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		int cx = contentX(), cy = contentY(), cw = contentW(), ch = contentH();
		int rx = rowX(), rw = rowW();
		hovered = null;
		hoveredHeading = false;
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
					// in search results a heading opens that section in its page
					boolean link = searching && r.cat() >= 0 && mouseIn && my >= ry && my < ry + r.height()
							&& mx >= rx && mx < rx + font.width(t) + 14;
					if (link) hoveredHeading = true;
					g.text(font, t, rx, ry + 6, link ? Theme.ACCENT : Theme.MUTED, false);
					int after = rx + font.width(t) + 6;
					if (searching && r.cat() >= 0) {
						g.text(font, "›", after, ry + 6, link ? Theme.ACCENT : Theme.FAINT, false);
						after += font.width("›") + 6;
					}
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
		if (hoveredHeading) about = "Click to open this section in its page.";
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
		// sidebar: a category, or one of the open category's sections
		Side side = button == InputConstants.MOUSE_BUTTON_LEFT ? sideAt(mx, my) : null;
		if (side != null) {
			if (side.sec() < 0) selectCategory(side.cat());
			else jumpTo(side.cat(), side.sec());
			click();
			return true;
		}
		// rows
		Row r = rowAt(mx, my);
		if (r != null && r.kind() == Kind.SECTION && searching && r.cat() >= 0 && button == InputConstants.MOUSE_BUTTON_LEFT
				&& mx >= rowX() && mx < rowX() + font.width(r.title().toUpperCase(Locale.ROOT)) + 14) {
			jumpTo(r.cat(), r.sec());
			click();
			return true;
		}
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
		if (mx >= x0 && mx < x0 + SIDEBAR && my >= sideTop() && my < sideBottom() && maxSideScroll() > 0) {
			sideScroll = Math.max(0, Math.min(maxSideScroll(), sideScroll - dy * 20));
			return true;
		}
		if (inContent(mx, my) || mx >= x0 && mx < x0 + w && my >= y0 && my < y0 + h) {
			targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll - dy * 28));
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		// Tab / Shift+Tab: next / previous category (not while a search is typed, so Tab can't throw it away)
		if (key == InputConstants.KEY_TAB && !searching) {
			int n = categories.size();
			selectCategory((category + (minecraft.hasShiftDown() ? n - 1 : 1)) % n);
			click();
			return true;
		}
		// Enter in the search box: open the first match's section
		if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && search.isFocused() && searching) {
			for (Row r : rows) {
				if (r.kind() == Kind.SECTION && r.cat() >= 0) {
					search.setFocused(false);
					setFocused(null);
					jumpTo(r.cat(), r.sec());
					click();
					return true;
				}
			}
			return true;
		}
		if (!search.isFocused()) {
			if (event.hasControlDown() && !searching && (key == InputConstants.KEY_DOWN || key == InputConstants.KEY_UP)) {
				int n = categories.get(category).sections().size();
				int to = Math.max(0, Math.min(n - 1, currentSection() + (key == InputConstants.KEY_DOWN ? 1 : -1)));
				jumpTo(category, to);
				return true;
			}
			if (key == InputConstants.KEY_HOME || key == InputConstants.KEY_END) {
				targetScroll = key == InputConstants.KEY_HOME ? 0 : maxScroll();
				return true;
			}
		}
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
		if (!searching) SAVED_SCROLL.put(category, targetScroll);
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}

	// ---- used by the self-test ----

	public int categoryCount() { return categories.size(); }

	public void showCategory(int i) {
		selectCategory(i);
		scroll = targetScroll = 0;
	}

	/** Opens a category at one of its sections, like clicking it in the sidebar. */
	public void showSection(int cat, int sec) {
		jumpTo(cat, sec);
		scroll = targetScroll;
	}

	/** Index of the section the screen says you're reading. */
	public int shownSection() {
		rows = buildRows();
		return currentSection();
	}

	public void searchFor(String q) { search.setValue(q); }

	/** Setting rows currently listed (after the last frame). */
	public int settingRowCount() {
		int n = 0;
		for (Row r : rows) if (r.kind() == Kind.SETTING) n++;
		return n;
	}
}
