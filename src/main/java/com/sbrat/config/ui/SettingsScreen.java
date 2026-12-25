package com.sbrat.config.ui;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.config.ui.Setting.Action;
import com.sbrat.config.ui.Setting.Category;
import com.sbrat.config.ui.Setting.Info;
import com.sbrat.config.ui.Setting.Section;
import com.sbrat.config.ui.Setting.Slider;
import com.sbrat.config.ui.Setting.StringList;
import com.sbrat.config.ui.Setting.Toggle;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.Icon;
import com.sbrat.core.SearchClear;
import com.sbrat.core.Shapes;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SB-Rat's settings: one tile per setting with an icon, its name, what it does and its control, a grid of
 * category tiles on the left, a search field, and a bar along the bottom with the full text of whatever you're
 * hovering. Tiles go dark while they're off. Right-click a tile to reset it. Opened with /sbr (or /sbrat), Mod Menu,
 * or the keybind.
 *
 * <p>Getting around: a page starts with buttons for its sections (click one to jump there), search result headings
 * open that section in its page, Tab / Shift+Tab switch category, Ctrl+↑ / Ctrl+↓ jump between sections, Home / End go
 * to the top or bottom, Enter in the search box opens the first match, and each category remembers how far down you were.
 */
public final class SettingsScreen extends Screen {
	private static final int HEADER = 32, PAD = 12, GAP = 4;
	/** The category grid: two columns of tiles, up to 43 high. */
	private static final int NAV_W = 47, NAV_H = 43, NAV = NAV_W * 2 + GAP;
	/** The bar with the full description, along the bottom. */
	private static final int ABOUT = 30;
	private static final int TILE_H = 46, SECTION = 17, CHIP_H = 14;
	/** A tile is never narrower than this, so there are three columns on a wide window, else two, else one. */
	private static final int MIN_TILE = 146;
	private static final int BTN_H = 14;
	/** Where a tile's text starts, right of its icon, and the space around it. */
	private static final int TEXT_LEFT = 31, TILE_PAD = 8;
	/** Friendly tips the bottom bar cycles through while you're not hovering anything. */
	private static final String[] TIPS = {
			"Just start typing to search for any setting.",
			"Right-click a tile to put it back the way it was.",
			"A small square in a tile's corner means you've changed it.",
			"Shift+click a choice (like Theme) to go back one.",
			"Press R in game to open this screen any time.",
			"Ctrl+F jumps to the search box.",
			"Tab and Shift+Tab switch category.",
			"Ctrl+↑ and Ctrl+↓ jump between sections. Home and End go to the top or bottom.",
			"Click a heading in the search results to open that section in its page."};

	private enum Kind { TEXT, CHIP, SECTION, SETTING }

	/**
	 * One thing on the page: x is from the content's left edge, y from the page's top. For section headings and
	 * chips, {@code cat} / {@code sec} say which category and section it is.
	 */
	private record Row(Kind kind, Setting setting, String title, String subtitle, int x, int y, int w, int height, int cat, int sec) {}

	private static int lastCategory;
	/** How far down each category was scrolled, so coming back (or reopening the screen) lands where you left off. */
	private static final Map<Integer, Double> SAVED_SCROLL = new HashMap<>();

	private final Screen parent;
	private final List<Category> categories = SettingsRegistry.categories();
	private final Map<Toggle, Float> anim = new HashMap<>();
	/** Shortened descriptions, so they aren't worked out again every frame. */
	private final Map<String, List<String>> brief = new HashMap<>();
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
	/** The dragged slider's bar: {x, width}. */
	private int[] dragBar = {0, 1};
	private Setting hovered;
	/** True while the mouse is over a search result heading (the footer says what clicking it does). */
	private boolean hoveredHeading;
	private boolean searching;
	/** The section last jumped to; it stays lit until you scroll away (the last ones can't reach the top). */
	private int jumpSec = -1;
	private double jumpScroll = -1;

	// layout
	private int x0, y0, w, h;

	public SettingsScreen(Screen parent) {
		super(net.minecraft.client.Minecraft.getInstance(), Ui.FONT, Component.literal("SB-Rat Settings"));
		this.parent = parent;
		scroll = targetScroll = SAVED_SCROLL.getOrDefault(category, 0.0);
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 616);
		h = Math.min(height - 16, 336);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		category = Math.max(0, Math.min(categories.size() - 1, category));

		String query = search == null ? "" : search.getValue();
		int[] sr = searchRect();
		search = new EditBox(font, sr[0] + Ui.SEARCH, sr[1] + 4, sr[2] - Ui.SEARCH - 4 - SearchClear.SPACE, 10, Component.literal("Search"));
		search.setMaxLength(40);
		Ui.style(search, "Search settings");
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
	}

	// ---------------------------------------------------------------- layout helpers

	private int[] closeRect() {
		return new int[]{x0 + w - PAD - 16, y0 + 8, 16, 16};
	}

	private int[] searchRect() {
		int sw = Math.min(136, w / 4);
		return new int[]{closeRect()[0] - 6 - sw, y0 + 8, sw, 16};
	}

	private int[] hudRect() {
		return new int[]{searchRect()[0] - 6 - 70, y0 + 8, 70, 16};
	}

	/** The ✕ inside the search box that clears it. */
	private int[] clearRect() {
		int[] sr = searchRect();
		return SearchClear.rect(sr[0], sr[1], sr[2], sr[3]);
	}

	private int contentX() { return x0 + PAD + NAV + 10; }
	private int contentY() { return y0 + HEADER; }
	/** Room for tiles; the scrollbar is to the right of it. */
	private int contentW() { return x0 + w - PAD - 7 - contentX(); }
	private int contentH() { return h - HEADER - ABOUT - PAD - 6; }

	private int columns() { return Math.max(1, Math.min(3, (contentW() + GAP) / (MIN_TILE + GAP))); }

	private int navH() {
		int nav = (categories.size() + 1) / 2;
		return Math.max(12, Math.min(NAV_H, (h - HEADER - PAD - 12 + GAP) / nav - GAP));
	}

	private int[] navRect(int i) {
		return new int[]{x0 + PAD + (i % 2) * (NAV_W + GAP), y0 + HEADER + (i / 2) * (navH() + GAP), NAV_W, navH()};
	}

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	private boolean inContent(double mx, double my) {
		return mx >= contentX() && mx < contentX() + contentW() + 7 && my >= contentY() && my < contentY() + contentH();
	}

	private String query() {
		return search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - contentH());
	}

	// ---------------------------------------------------------------- jumping around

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
	}

	/** Opens a category scrolled to one of its sections (the first one shows the top of the page). */
	private void jumpTo(int cat, int sec) {
		if (cat != category || searching) selectCategory(cat);
		rows = buildRows();
		double to = 0;
		if (sec > 0) {
			for (Row r : rows) {
				if (r.kind() == Kind.SECTION && r.sec() == sec) {
					to = r.y() - 1;
					break;
				}
			}
		}
		targetScroll = Math.max(0, Math.min(maxScroll(), to));
		jumpSec = sec;
		jumpScroll = targetScroll;
	}

	// ---------------------------------------------------------------- the page

	private List<Row> buildRows() {
		List<Row> out = new ArrayList<>();
		int y = 0, cw = contentW();
		String q = query();
		if (q.isEmpty()) {
			Category c = categories.get(category);
			y = text(out, c.blurb(), y);
			if (c.sections().size() > 1) y = chips(out, c, y);
			for (int si = 0; si < c.sections().size(); si++) {
				Section sec = c.sections().get(si);
				out.add(new Row(Kind.SECTION, null, sec.title(), sec.description(), 0, y, cw, SECTION, category, si));
				y = tiles(out, sec.settings(), y + SECTION) + 6;
			}
		} else {
			int found = 0;
			List<Row> results = new ArrayList<>();
			int ry = 16;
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
					found += hits.size();
					results.add(new Row(Kind.SECTION, null, c.name() + " › " + sec.title(), "", 0, ry, cw, SECTION, ci, si));
					ry = tiles(results, hits, ry + SECTION) + 6;
				}
			}
			text(out, found == 0 ? "Nothing matches \"" + search.getValue().trim() + "\". Try a shorter or different word."
					: found + (found == 1 ? " setting matches" : " settings match") + " \"" + search.getValue().trim() + "\".", y);
			out.addAll(results);
			y = ry;
		}
		contentHeight = y;
		return out;
	}

	/** A line or more of plain text across the page; returns the y below it. */
	private int text(List<Row> out, String text, int y) {
		int th = Ui.wrap(font, text, contentW(), 6).size() * 10;
		out.add(new Row(Kind.TEXT, null, text, "", 0, y, contentW(), th, -1, -1));
		return y + th + 6;
	}

	/** The buttons that jump to a section, wrapped over as many lines as they need. */
	private int chips(List<Row> out, Category c, int y) {
		int x = 0;
		for (int i = 0; i < c.sections().size(); i++) {
			String t = c.sections().get(i).title();
			int cw = Ui.SMALL.width(t) + 12;
			if (x > 0 && x + cw > contentW()) {
				x = 0;
				y += CHIP_H + 3;
			}
			out.add(new Row(Kind.CHIP, null, t, "", x, y, cw, CHIP_H, category, i));
			x += cw + 3;
		}
		return y + CHIP_H + 8;
	}

	/** Lays settings out in equal columns; every tile in a line is as high as the tallest one. Returns the y below them. */
	private int tiles(List<Row> out, List<Setting> settings, int y) {
		int cols = columns(), tw = (contentW() - GAP * (cols - 1)) / cols;
		List<Setting> line = new ArrayList<>();
		for (int i = 0; i < settings.size(); i++) {
			Setting s = settings.get(i);
			if (s instanceof Info) {
				y = tileLine(out, line, y, tw);
				y = text(out, s.name, y);
				continue;
			}
			line.add(s);
			if (line.size() == cols) y = tileLine(out, line, y, tw);
		}
		return tileLine(out, line, y, tw);
	}

	private int tileLine(List<Row> out, List<Setting> line, int y, int tw) {
		if (line.isEmpty()) return y;
		int height = TILE_H;
		for (Setting s : line) height = Math.max(height, tileHeight(s, tw));
		int x = 0;
		for (Setting s : line) {
			out.add(new Row(Kind.SETTING, s, null, null, x, y, tw, height, -1, -1));
			x += tw + GAP;
		}
		line.clear();
		return y + height + GAP;
	}

	// ---- what's on a tile

	/** The height of a line of a description. */
	private static int line() { return SkyToolsConfig.get().look.ownFont ? 8 : 9; }

	private static boolean hasButton(Setting s) {
		return s instanceof Action || s instanceof StringList || s instanceof Setting.Choice;
	}

	/** Space the control in the tile's top right corner takes from the name. */
	private int cornerWidth(Setting s) {
		if (s instanceof Toggle || s instanceof Setting.Color) return Ui.TOGGLE_W + 6;
		if (s instanceof Slider sl) return Ui.BOLD.width(sl.display()) + 6;
		return 0;
	}

	private List<String> nameLines(Setting s, int tw) {
		return Ui.wrap(Ui.BOLD, s.name, tw - TEXT_LEFT - TILE_PAD - cornerWidth(s), 2);
	}

	/** The description on a tile, as much as fits in a few lines; the bar at the bottom always shows all of it. */
	private List<String> descLines(Setting s, int tw) {
		int room = tw - TEXT_LEFT - TILE_PAD, max = hasButton(s) ? 2 : 3;
		return brief.computeIfAbsent(room + "/" + max + "/" + s.shownDescription(), k -> Ui.brief(Ui.SMALL, s.shownDescription(), room, max));
	}

	private int tileHeight(Setting s, int tw) {
		int height = TILE_PAD + nameLines(s, tw).size() * 10 + 1 + descLines(s, tw).size() * line() + TILE_PAD - 2;
		if (hasButton(s)) height += BTN_H + 4;
		if (s instanceof Slider) height += 11;
		return height;
	}

	private static String buttonLabel(Setting s) {
		if (s instanceof StringList l) return "Edit · " + l.get().size();
		if (s instanceof Setting.Choice c) return "‹  " + c.get() + "  ›";
		return s instanceof Action a ? a.button : "";
	}

	/** The part of a tile that drags its slider: {x, width} of the bar. */
	private int[] sliderBar(int tx, int tw) {
		return new int[]{tx + TEXT_LEFT, tw - TEXT_LEFT - TILE_PAD};
	}

	private Row rowAt(double mx, double my) {
		if (!inContent(mx, my)) return null;
		double px = mx - contentX(), py = my - contentY() + Math.round(scroll);
		for (Row r : rows) {
			if (px >= r.x() && px < r.x() + r.w() && py >= r.y() && py < r.y() + r.height()) return r;
		}
		return null;
	}

	/** Whether a heading in the search results is under the mouse (only the words themselves are a link). */
	private boolean onHeadingLink(Row r, double mx) {
		return searching && r.cat() >= 0 && mx < contentX() + Ui.BOLD.width(r.title()) + 12;
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		scroll += (targetScroll - scroll) * 0.45;
		if (Math.abs(targetScroll - scroll) < 0.5) scroll = targetScroll;
		rows = buildRows();
		targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll));

		Theme.window(g, x0, y0, w, h);
		drawHeader(g, mx, my);
		drawNav(g, mx, my);
		drawContent(g, mx, my);
		drawAbout(g);

		super.extractRenderState(g, mx, my, delta); // the search box
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		int[] hud = hudRect();
		String title = query().isEmpty() ? categories.get(category).name() : "Search";
		int titleEnd = Ui.header(g, title, x0 + PAD, y0, hud[0] - x0 - PAD - 8);
		if (query().isEmpty() && scroll > 12 && categories.get(category).sections().size() > 1) {
			// once the page has scrolled, say which section you're in
			String sec = categories.get(category).sections().get(currentSection()).title();
			int sx = titleEnd + 10;
			if (hud[0] - sx > 40) Ui.left(g, font, Ui.fit(font, sec, hud[0] - sx - 8), sx, y0 + 8, 16, Theme.MUTED);
		}
		Ui.button(g, Icon.LAYOUT, hud, "HUD layout", Ui.Kind.NEUTRAL, true, in(hud, mx, my));
		int[] sr = searchRect();
		Ui.search(g, sr[0], sr[1], sr[2], sr[3], search.isFocused());
		SearchClear.draw(g, font, clearRect(), mx, my, 0, !search.getValue().isEmpty());
		int[] cr = closeRect();
		Ui.button(g, cr, "✕", Ui.Kind.PLAIN, true, in(cr, mx, my));
	}

	private void drawNav(GuiGraphicsExtractor g, int mx, int my) {
		for (int i = 0; i < categories.size(); i++) {
			Category c = categories.get(i);
			int[] r = navRect(i);
			boolean sel = i == category && !searching;
			Theme.soft(g, r[0], r[1], r[2], r[3], sel ? Theme.ACCENT : in(r, mx, my) ? Theme.BUTTON : Theme.TILE);
			Ui.nav(g, c.icon(), sel ? Ui.BOLD : font, c.name(), r, sel);
		}
		g.text(Ui.SMALL, "v" + version + (MINECRAFT == null ? "" : " · MC " + MINECRAFT), x0 + PAD, y0 + h - 14, Theme.FAINT, false);
	}

	private void drawContent(GuiGraphicsExtractor g, int mx, int my) {
		int cx = contentX(), cy = contentY(), cw = contentW(), ch = contentH();
		hovered = null;
		hoveredHeading = false;
		Row under = rowAt(mx, my);
		int current = searching ? -1 : currentSection();
		int top = cy - (int) Math.round(scroll);
		g.enableScissor(cx, cy, cx + cw, cy + ch);
		for (Row r : rows) {
			int rx = cx + r.x(), ry = top + r.y();
			if (ry + r.height() < cy || ry > cy + ch) continue;
			boolean hov = r == under;
			switch (r.kind()) {
				case TEXT -> {
					int ty = ry;
					for (String line : Ui.wrap(font, r.title(), r.w(), 6)) {
						g.text(font, line, rx, ty, Theme.MUTED, false);
						ty += 10;
					}
				}
				case CHIP -> {
					boolean now = r.sec() == current && scroll > 0;
					Theme.soft(g, rx, ry, r.w(), r.height(), hov || now ? Theme.BUTTON : Theme.TILE);
					Ui.middle(g, Ui.SMALL, r.title(), rx, ry, r.w(), r.height(), hov || now ? Theme.TEXT : Theme.MUTED);
				}
				case SECTION -> {
					boolean link = hov && onHeadingLink(r, mx);
					if (link) hoveredHeading = true;
					g.text(Ui.BOLD, r.title(), rx, ry + 3, link ? Theme.ACCENT : Theme.TEXT, false);
					int after = rx + Ui.BOLD.width(r.title()) + 7;
					if (searching) g.text(font, "›", after - 3, ry + 3, link ? Theme.ACCENT : Theme.FAINT, false);
					else if (!r.subtitle().isEmpty()) {
						g.text(Ui.SMALL, Ui.fit(Ui.SMALL, r.subtitle(), rx + r.w() - after), after, ry + 3, Theme.FAINT, false);
					}
				}
				case SETTING -> {
					if (hov) hovered = r.setting();
					drawTile(g, r.setting(), rx, ry, r.w(), r.height(), hov, mx, my);
				}
			}
		}
		g.disableScissor();
		Ui.scrollbar(g, cx + cw + 4, cy, ch, scroll, maxScroll());
	}

	private void drawTile(GuiGraphicsExtractor g, Setting s, int x, int y, int tw, int th, boolean hov, int mx, int my) {
		boolean faded = s.faded();
		boolean off = faded || s instanceof Toggle t && !t.get();
		int body = off ? Theme.TILE_OFF : Theme.TILE;
		if (hov) body = Theme.mix(body, 0xFFC8DAFF, 0.07f);
		Theme.soft(g, x, y, tw, th, body);
		if (s.modified()) Shapes.circle(g, x + 3, y + 3, 4, Theme.ACCENT);
		int iconColor = off ? Theme.mix(Theme.ICON, body, 0.55f) : Theme.ICON;
		TileIcons.of(s, iconOfCategory(s)).draw(g, x + TILE_PAD, y + TILE_PAD, 16, iconColor, off ? Theme.mix(Theme.MUTED, body, 0.35f) : Theme.ACCENT);
		int tx = x + TEXT_LEFT, right = x + tw - TILE_PAD;
		int nameColor = off ? Theme.mix(Theme.TEXT, body, 0.32f) : Theme.TEXT;
		int descColor = off ? Theme.mix(Theme.MUTED, body, 0.25f) : Theme.MUTED;
		List<String> names = nameLines(s, tw);
		int ty = y + TILE_PAD;
		for (String line : names) {
			g.text(Ui.BOLD, line, tx, ty, nameColor, false);
			ty += 10;
		}
		ty++;
		for (String line : descLines(s, tw)) {
			g.text(Ui.SMALL, line, tx, ty, descColor, false);
			ty += line();
		}

		if (s instanceof Toggle t) {
			float target = t.get() ? 1f : 0f;
			float a = anim.getOrDefault(t, target);
			a += (target - a) * 0.35f;
			if (Math.abs(target - a) < 0.02f) a = target;
			anim.put(t, a);
			Ui.toggle(g, right - Ui.TOGGLE_W, y + TILE_PAD, a, faded);
		} else if (s instanceof Slider sl) {
			boolean active = dragging == sl;
			Ui.right(g, Ui.BOLD, sl.display(), right, y + TILE_PAD, faded ? nameColor : Theme.ACCENT);
			int[] bar = sliderBar(x, tw);
			int by = y + th - 12, knob = active ? 8 : 7;
			Ui.bar(g, bar[0], by, bar[1], 3, sl.fraction(), faded ? Theme.mix(Theme.ACCENT, body, 0.55f) : Theme.ACCENT);
			Shapes.circle(g, bar[0] + sl.fraction() * (bar[1] - knob), by + 1.5f - knob / 2f, knob, faded ? Theme.mix(Theme.TEXT, body, 0.5f) : Theme.TEXT);
		} else if (hasButton(s)) {
			String label = buttonLabel(s);
			int bw = Math.min(right - tx, Math.max(46, Ui.SMALL.width(label) + 16));
			int[] r = {tx, y + th - BTN_H - TILE_PAD + 1, bw, BTN_H};
			Ui.button(g, Ui.SMALL, r, label, Ui.Kind.NEUTRAL, true, hov);
		} else if (s instanceof Setting.Color col) {
			Shapes.box(g, right - Ui.TOGGLE_W, y + TILE_PAD, Ui.TOGGLE_W, Ui.TOGGLE_H, Ui.TOGGLE_H, 0xFF000000 | col.get());
			Shapes.ring(g, right - Ui.TOGGLE_W, y + TILE_PAD, Ui.TOGGLE_W, Ui.TOGGLE_H, Ui.TOGGLE_H, false, hov ? 0xB0FFFFFF : 0x50FFFFFF);
		}
	}

	private Icon iconOfCategory(Setting s) {
		for (Category c : categories) if (c.name().equals(s.category)) return c.icon();
		return Icon.SHAPES;
	}

	/** The bar at the bottom: the whole description of what you're hovering, or a tip. */
	private void drawAbout(GuiGraphicsExtractor g) {
		int x = contentX(), y = y0 + h - PAD - ABOUT, bw = x0 + w - PAD - x;
		Theme.soft(g, x, y, bw, ABOUT, Theme.FOOT);
		String name, about;
		if (hoveredHeading) {
			name = "Search";
			about = "Click to open this section in its page.";
		} else if (hovered != null) {
			name = hovered.name;
			about = hovered.shownDescription();
			if (hovered instanceof Setting.Color col) about += (about.isEmpty() ? "" : " ") + String.format("Now #%06X.", col.get());
			if (hovered.modified()) about += (about.isEmpty() ? "" : " ") + "(You've changed this. Right-click to undo.)";
		} else {
			name = "Tip";
			about = TIPS[(int) (System.currentTimeMillis() / 6000 % TIPS.length)];
		}
		int nameW = Ui.BOLD.width(name) + 6, room = bw - 16;
		List<String> lines = Ui.wrap(font, about, Math.max(40, room - nameW), room, 2);
		int ty = y + (lines.size() > 1 ? 6 : 11);
		g.text(Ui.BOLD, name, x + 8, ty, hovered == null ? Theme.FAINT : Theme.GOLD, false);
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + 8 + (i == 0 ? nameW : 0), ty + i * 10, Theme.MUTED, false);
		}
	}

	// ---------------------------------------------------------------- input

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int button = event.button();

		if (SearchClear.clicked(search, clearRect(), event)) {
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
		if (button == Keys.MOUSE_BUTTON_LEFT && in(closeRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		if (button == Keys.MOUSE_BUTTON_LEFT && in(hudRect(), mx, my)) {
			click();
			SkyToolsConfig.save();
			minecraft.setScreenAndShow(new HudEditorScreen(this));
			return true;
		}
		if (button == Keys.MOUSE_BUTTON_LEFT) {
			for (int i = 0; i < categories.size(); i++) {
				if (!in(navRect(i), mx, my)) continue;
				selectCategory(i);
				click();
				return true;
			}
		}
		Row r = rowAt(mx, my);
		if (r != null && button == Keys.MOUSE_BUTTON_LEFT && (r.kind() == Kind.CHIP || r.kind() == Kind.SECTION && onHeadingLink(r, mx))) {
			jumpTo(r.cat(), r.sec());
			click();
			return true;
		}
		if (r != null && r.setting() != null && !(r.setting() instanceof Info)) {
			Setting s = r.setting();
			if (button == Keys.MOUSE_BUTTON_RIGHT) {
				s.reset();
				SkyToolsConfig.save();
				click();
				return true;
			}
			if (button == Keys.MOUSE_BUTTON_LEFT) {
				if (s instanceof Toggle t) {
					t.flip();
					SkyToolsConfig.save();
					click();
				} else if (s instanceof Slider sl) {
					dragging = sl;
					dragBar = sliderBar(contentX() + r.x(), r.w());
					// a click on the tile itself only picks the slider up; the value moves once you're on the bar
					if (my >= contentY() - Math.round(scroll) + r.y() + r.height() - 16) sl.setFraction((mx - dragBar[0]) / dragBar[1]);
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
			dragging.setFraction((event.x() - dragBar[0]) / dragBar[1]);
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
			targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll - dy * 36));
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		// Tab / Shift+Tab: next / previous category (not while a search is typed, so Tab can't throw it away)
		if (key == Keys.KEY_TAB && !searching) {
			int n = categories.size();
			selectCategory((category + (minecraft.hasShiftDown() ? n - 1 : 1)) % n);
			click();
			return true;
		}
		// Enter in the search box: open the first match's section
		if ((key == Keys.KEY_RETURN || key == Keys.KEY_NUMPADENTER) && search.isFocused() && searching) {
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
			if (event.hasControlDown() && !searching && (key == Keys.KEY_DOWN || key == Keys.KEY_UP)) {
				int n = categories.get(category).sections().size();
				int to = Math.max(0, Math.min(n - 1, currentSection() + (key == Keys.KEY_DOWN ? 1 : -1)));
				jumpTo(category, to);
				return true;
			}
			if (key == Keys.KEY_HOME || key == Keys.KEY_END) {
				targetScroll = key == Keys.KEY_HOME ? 0 : maxScroll();
				return true;
			}
		}
		if (event.key() == com.sbrat.compat.Keys.KEY_F && event.hasControlDown()) {
			setFocused(search);
			search.setFocused(true);
			return true;
		}
		if (event.key() == com.sbrat.compat.Keys.KEY_ESCAPE && search.isFocused() && !search.getValue().isEmpty()) {
			search.setValue("");
			return true;
		}
		if (!search.isFocused()) {
			if (event.key() == com.sbrat.compat.Keys.KEY_DOWN || event.key() == com.sbrat.compat.Keys.KEY_PAGEDOWN) {
				targetScroll = Math.min(maxScroll(), targetScroll + (event.key() == com.sbrat.compat.Keys.KEY_DOWN ? 36 : contentH() - 20));
				return true;
			}
			if (event.key() == com.sbrat.compat.Keys.KEY_UP || event.key() == com.sbrat.compat.Keys.KEY_PAGEUP) {
				targetScroll = Math.max(0, targetScroll - (event.key() == com.sbrat.compat.Keys.KEY_UP ? 36 : contentH() - 20));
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

	/** Opens a category at one of its sections, like clicking its button. */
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
