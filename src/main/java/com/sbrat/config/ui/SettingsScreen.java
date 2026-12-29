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
 * SB-Rat's settings: a compact dark window with categories on the left, a search box, one slim row per
 * option (switches, sliders, list editors). A description too long for its row shows in full when you point at it.
 * Right-click a row to reset it. Opened with /sbr (or /sbrat), Mod Menu, or the keybind.
 *
 * <p>Getting around: the open category lists its sections under it in the sidebar (click one to jump there, the
 * one you're reading is brighter), Tab / Shift+Tab switch category, Ctrl+↑ / Ctrl+↓ jump between sections,
 * Home / End go to the top or bottom, and each category remembers how far down you were.
 *
 * <p>Searching (see {@link SettingsSearch}): the best match is picked, ↑ / ↓ pick another, and Enter goes to it on
 * its own page, where it's lit up for a moment. Clicking a result's name or a heading goes there too.
 */
public final class SettingsScreen extends Screen {
	private static final int HEADER = Ui.HEADER;
	private static final int FOOTER = 28;
	private static final int ROW = 18;
	/** A row with one line of description underneath (each extra line adds 10). */
	private static final int ROW_DESC = 28;
	/** Descriptions wrap to at most this many lines in the row; pointing at the row shows all of it. */
	private static final int DESC_LINES = 3;
	/** Height of a section entry under the open category in the sidebar. */
	private static final int SUB_H = 12;
	private static final int SECTION = 17;
	/** Space above a section's heading, so it's clearly closer to its own rows. */
	private static final int SECTION_GAP = 9;
	private static final int PAD = 10;
	private static final int CAT_H_MAX = 19;

	/** Category row height: shrinks a little on small screens so every category fits. */
	private int catH() {
		return Math.max(13, Math.min(CAT_H_MAX, (sideBottom() - sideTop()) / Math.max(1, categories.size())));
	}

	private enum Kind { TEXT, SECTION, SETTING }

	/** One content row. For section headings and search results, {@code cat} / {@code sec} say which category and section it is. */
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
	/** Search results for {@link #foundFor}, and which of them ↑ / ↓ picked. */
	private List<SettingsSearch.Group> found = List.of();
	private String foundFor = "";
	private Setting picked;
	/** The setting a search just went to, lit up until {@link #litUntil}. */
	private Setting lit;
	private long litUntil;
	private static final long LIT_MS = 2000;
	/** What to search for once the screen opens (/sbr settings <words>). */
	private String openWith = "";
	/** True while the mouse is over the name of a search result. */
	private boolean hoveredName;

	// layout
	private int x0, y0, w, h;
	/** Width of the sidebar. */
	private int side;

	public SettingsScreen(Screen parent) {
		super(Component.literal("SB-Rat Settings"));
		this.parent = parent;
		scroll = targetScroll = SAVED_SCROLL.getOrDefault(category, 0.0);
	}

	/** Opens with something already typed in the search box. */
	public SettingsScreen(Screen parent, String search) {
		this(parent);
		openWith = search.trim();
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 560);
		h = Math.min(height - 16, 360);
		side = w < 520 ? 116 : 130;
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		category = Math.max(0, Math.min(categories.size() - 1, category));

		String query = search == null ? openWith : search.getValue();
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
		if (!openWith.isEmpty()) {
			openWith = "";
			scroll = targetScroll = 0;
			setFocused(search);
			search.setFocused(true);
		}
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
		return SearchClear.rect(sr[0], sr[1], sr[2], sr[3]);
	}

	private int[] closeRect() {
		return new int[]{x0 + w - 21, y0 + 5, 16, 16};
	}

	private int contentX() { return x0 + side; }
	private int contentY() { return y0 + HEADER; }
	private int contentW() { return w - side; }
	private int contentH() { return h - HEADER - FOOTER; }

	private int rowX() { return contentX() + PAD; }
	private int rowW() { return contentW() - PAD * 2 - 4; }

	private int[] doneRect() { return new int[]{x0 + w - 8 - 48, y0 + h - FOOTER + 6, 48, 16}; }
	private int[] hudRect() { int[] d = doneRect(); return new int[]{d[0] - 4 - 66, d[1], 66, 16}; }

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
	private int sideBottom() { return y0 + h - FOOTER; }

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

	/** Opens a category scrolled to one of its sections (the first one shows the top of the page). */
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

	/** Opens a setting's page scrolled to it, and lights it up for a moment. */
	private void jumpTo(int cat, int sec, Setting setting) {
		search.setFocused(false);
		setFocused(null);
		jumpTo(cat, sec);
		for (Row r : rows) {
			if (r.setting() != setting) continue;
			// Start at the section's heading if the setting is on screen then, otherwise put it in the middle.
			if (r.y() < targetScroll || r.y() + r.height() > targetScroll + contentH()) {
				targetScroll = Math.max(0, Math.min(maxScroll(), r.y() - (contentH() - r.height()) / 2.0));
			}
		}
		jumpScroll = targetScroll;
		lit = setting;
		litUntil = System.currentTimeMillis() + LIT_MS;
	}

	/** The search results for {@code q}. Looked up once per search, since the rows are built every frame. */
	private List<SettingsSearch.Group> matches(String q) {
		if (!q.equals(foundFor)) {
			foundFor = q;
			found = SettingsSearch.find(categories, q);
			picked = found.isEmpty() ? null : found.getFirst().hits().getFirst().setting();
		}
		return found;
	}

	/** The row of the picked search result, or null. */
	private Row pickedRow() {
		rows = buildRows();
		for (Row r : rows) if (searching && picked != null && r.setting() == picked) return r;
		return null;
	}

	/** Picks the next (1) or previous (-1) search result and scrolls to it. */
	private void pick(int by) {
		List<Setting> all = new ArrayList<>();
		for (SettingsSearch.Group g : matches(query())) for (SettingsSearch.Hit hit : g.hits()) all.add(hit.setting());
		if (all.isEmpty()) return;
		int to = Math.max(0, Math.min(all.size() - 1, all.indexOf(picked) + by));
		picked = all.get(to);
		Row r = pickedRow();
		if (r == null) return;
		if (to == 0) targetScroll = 0;
		else if (r.y() - SECTION < targetScroll) targetScroll = r.y() - SECTION;
		else if (r.y() + r.height() + 4 > targetScroll + contentH()) targetScroll = r.y() + r.height() + 4 - contentH();
		targetScroll = Math.max(0, Math.min(maxScroll(), targetScroll));
	}

	// ---------------------------------------------------------------- rows

	private List<Row> buildRows() {
		List<Row> out = new ArrayList<>();
		int y = 6;
		String q = query();
		if (q.isEmpty()) {
			Category c = categories.get(category);
			y = text(out, c.blurb(), y);
			for (int si = 0; si < c.sections().size(); si++) {
				Section sec = c.sections().get(si);
				int sh = SECTION + (helpBeside(sec.title(), sec.description()) ? 0 : Ui.wrap(sec.description(), rowW(), 4).size() * 10 + 2);
				out.add(new Row(Kind.SECTION, null, sec.title(), sec.description(), y, sh, category, si));
				y += sh;
				for (Setting s : sec.settings()) {
					int rh = s instanceof Info ? infoHeight((Info) s) : rowHeight(s);
					out.add(new Row(Kind.SETTING, s, null, null, y, rh));
					y += rh;
				}
				y += SECTION_GAP;
			}
		} else {
			int found = 0;
			List<Row> results = new ArrayList<>();
			int ry = y + 10 + SECTION_GAP;
			for (SettingsSearch.Group group : matches(q)) {
				Category c = categories.get(group.category());
				String title = c.name() + " › " + c.sections().get(group.section()).title();
				results.add(new Row(Kind.SECTION, null, title, "", ry, SECTION, group.category(), group.section()));
				ry += SECTION;
				for (SettingsSearch.Hit hit : group.hits()) {
					int rh = rowHeight(hit.setting());
					results.add(new Row(Kind.SETTING, hit.setting(), null, null, ry, rh, group.category(), group.section()));
					ry += rh;
					found++;
				}
				ry += SECTION_GAP;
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
		int th = Ui.wrap(text, rowW(), 6).size() * 10;
		out.add(new Row(Kind.TEXT, null, text, "", y, th));
		return y + th + SECTION_GAP;
	}

	/** Whether a section's description fits next to its title; if not, it goes underneath. */
	private boolean helpBeside(String title, String help) {
		return Ui.boldWidth(title) + 6 + font.width(help) <= rowW();
	}

	private int rowHeight(Setting s) {
		return s.shownDescription().isEmpty() ? ROW : ROW_DESC + (descLines(s).size() - 1) * 10;
	}

	/** The description lines drawn inside a row: wrapped, at most {@link #DESC_LINES}, the last one cut with "…". */
	private List<String> descLines(Setting s) {
		return Ui.wrap(s.shownDescription(), Math.max(40, rowW() - controlWidth(s) - 12), DESC_LINES);
	}

	private int infoHeight(Info info) {
		return Ui.wrap(info.name, rowW(), 6).size() * 10 + 4;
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

		Theme.window(g, x0, y0, w, h);
		g.fill(x0 + 1, y0 + HEADER, x0 + side, y0 + h - 1, Theme.SIDE);
		g.fill(x0 + side, y0 + HEADER, x0 + side + 1, y0 + h - 1, Theme.LINE);
		g.fill(x0 + 1, y0 + h - FOOTER, x0 + w - 1, y0 + h - FOOTER + 1, Theme.LINE);

		drawHeader(g, mx, my);
		drawSidebar(g, mx, my);
		drawContent(g, mx, my);
		drawFooter(g, mx, my);

		super.extractRenderState(g, mx, my, delta); // the search box
		if (hovered != null && dragging == null) {
			List<String> shown = descLines(hovered);
			if (!shown.isEmpty() && shown.getLast().endsWith("…")) {
				g.setTooltipForNextFrame(font, font.split(Component.literal(hovered.shownDescription()), Math.min(280, width / 2)), mx, my);
			}
		}
	}

	private void drawHeader(GuiGraphicsExtractor g, int mx, int my) {
		int titleEnd = Ui.header(g, "SB-Rat", x0 + 9, y0);
		String where = "Search";
		if (query().isEmpty()) {
			Category c = categories.get(category);
			where = c.name();
			// once the page has scrolled, say which section you're in
			if (scroll > 12 && c.sections().size() > 1) where += " › " + c.sections().get(currentSection()).title();
		}
		int[] sr = searchRect();
		Ui.text(g, Ui.fit(where, Math.max(0, sr[0] - titleEnd - 16)), titleEnd + 8, y0 + 9, Theme.MUTED);
		Ui.search(g, sr[0], sr[1], sr[2], sr[3], search.isFocused());
		SearchClear.draw(g, font, clearRect(), mx, my, 0, !search.getValue().isEmpty());
		int[] cr = closeRect();
		Ui.button(g, cr, Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(cr, mx, my));
	}

	private void drawSidebar(GuiGraphicsExtractor g, int mx, int my) {
		int top = sideTop() - (int) Math.round(sideScroll), bottom = sideBottom();
		int cur = searching ? -1 : currentSection();
		boolean inSide = mx >= x0 && mx < x0 + side && my >= sideTop() && my < bottom;
		g.enableScissor(x0 + 1, sideTop() - 2, x0 + side, bottom);
		for (Side it : sideItems()) {
			int[] r = it.sec() < 0 ? new int[]{x0 + 5, top + it.y(), side - 10, catH() - 2}
					: new int[]{x0 + 5, top + it.y(), side - 10, it.height()};
			if (r[1] + r[3] < sideTop() - 2 || r[1] > bottom) continue;
			boolean hov = inSide && Ui.in(r, mx, my);
			if (it.sec() < 0) {
				Category c = categories.get(it.cat());
				boolean sel = it.cat() == category && !searching;
				if (sel || hov) Theme.panel(g, r[0], r[1], r[2], r[3], sel ? Theme.ROW_HOVER : Theme.ROW);
				c.icon().middle(g, r[0] + 4, r[1], Icon.SIZE + 2, r[3], sel ? Theme.ACCENT : hov ? Theme.MUTED : Theme.FAINT);
				Ui.left(g, c.name(), r[0] + 22, r[1], r[3], sel || hov ? Theme.TEXT : Theme.MUTED);
			} else {
				// the open category's sections, lined up with its name; the one you're reading is brighter
				String t = shortTitle(categories.get(it.cat()).sections().get(it.sec()).title(), r[2] - 24);
				Ui.left(g, t, r[0] + 22, r[1], r[3], it.sec() == cur || hov ? Theme.TEXT : Theme.FAINT);
			}
		}
		g.disableScissor();
		Ui.scrollbar(g, x0 + side - Ui.SCROLLBAR - 1, sideTop(), bottom - sideTop(), sideScroll, maxSideScroll());
		int by = y0 + h - FOOTER + 5;
		Ui.text(g, "v" + version + (MINECRAFT == null ? "" : " for " + MINECRAFT), x0 + 11, by, Theme.FAINT);
		Ui.text(g, "by TheRatManPart2", x0 + 11, by + 10, Theme.FAINT);
	}

	/** A section's name for the sidebar: only its first part ("Diana" for "Diana (Mythological Ritual)") when it's too long. */
	private String shortTitle(String title, int maxW) {
		for (String cut : new String[]{" (", " & "}) {
			if (font.width(title) > maxW && title.contains(cut)) title = title.substring(0, title.indexOf(cut));
		}
		return Ui.fit(title, maxW);
	}

	/** The sidebar entry under the mouse, or null. */
	private Side sideAt(double mx, double my) {
		if (mx < x0 + 5 || mx >= x0 + side - 5 || my < sideTop() || my >= sideBottom()) return null;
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
		hoveredName = false;
		g.enableScissor(cx + 1, cy, cx + cw - 1, cy + ch);
		int top = cy - (int) Math.round(scroll);
		boolean mouseIn = inContent(mx, my);
		for (Row r : rows) {
			int ry = top + r.y();
			if (ry + r.height() < cy || ry > cy + ch) continue;
			switch (r.kind()) {
				case TEXT -> {
					int ty = ry;
					for (String line : Ui.wrap(r.title(), rw, 6)) {
						Ui.text(g, line, rx, ty, Theme.MUTED);
						ty += 10;
					}
				}
				case SECTION -> {
					// in search results a heading opens that section in its page
					boolean link = mouseIn && my >= ry && my < ry + r.height() && onHeadingLink(r, mx);
					if (link) hoveredHeading = true;
					int after = Ui.bold(g, r.title(), rx, ry + 4, link ? Theme.ACCENT : Theme.TEXT) + 6;
					if (searching) Ui.text(g, "›", after - 2, ry + 4, link ? Theme.ACCENT : Theme.FAINT);
					else if (helpBeside(r.title(), r.subtitle())) Ui.text(g, r.subtitle(), after, ry + 4, Theme.FAINT);
					else {
						int ty = ry + 5;
						for (String line : Ui.wrap(r.subtitle(), rw, 4)) Ui.text(g, line, rx, ty += 10, Theme.MUTED);
					}
				}
				case SETTING -> {
					boolean hov = mouseIn && my >= ry && my < ry + r.height();
					if (hov && !(r.setting() instanceof Info)) hovered = r.setting();
					hoveredName |= hov && onNameLink(r, mx);
					if (searching && r.setting() == picked && !hov) Theme.panel(g, rx - 6, ry, rw + 12, r.height(), Theme.ROW);
					drawSetting(g, r.setting(), rx, ry, rw, r.height(), hov, mx);
					if (r.setting() == lit && !searching) {
						float left = (litUntil - System.currentTimeMillis()) / (float) LIT_MS;
						if (left <= 0) lit = null;
						else Theme.outline(g, rx - 6, ry, rw + 12, r.height(), Theme.withAlpha(Theme.ACCENT, Math.round(255 * Math.min(1, left * 2))));
					}
				}
			}
		}
		g.disableScissor();

		Ui.scrollbar(g, cx + cw - Ui.SCROLLBAR - 2, cy + 3, ch - 6, scroll, maxScroll());
	}

	/** Whether a heading in the search results is under the mouse (only the words themselves are a link). */
	private boolean onHeadingLink(Row r, double mx) {
		return searching && r.cat() >= 0 && mx >= rowX() && mx < rowX() + Ui.boldWidth(r.title()) + 14;
	}

	/** Whether the name of a search result is under the mouse (a link to the setting's own page). */
	private boolean onNameLink(Row r, double mx) {
		return searching && r.cat() >= 0 && r.kind() == Kind.SETTING && mx >= rowX()
				&& mx < rowX() + Math.min(font.width(r.setting().name), rowW() - controlWidth(r.setting()) - 10);
	}

	private void drawSetting(GuiGraphicsExtractor g, Setting s, int rx, int ry, int rw, int rh, boolean hov, int mx) {
		if (s instanceof Info info) {
			int y = ry;
			for (String line : Ui.wrap(info.name, rw, 6)) {
				Ui.text(g, line, rx, y, Theme.MUTED);
				y += 10;
			}
			return;
		}
		if (hov) Theme.panel(g, rx - 6, ry, rw + 12, rh, Theme.ROW);
		else g.fill(rx, ry + rh - 1, rx + rw, ry + rh, Theme.withAlpha(Theme.LINE, 0x90)); // a faint line between rows
		boolean faded = s.faded();
		List<String> desc = descLines(s);
		int ty = ry + (rh - 8 - desc.size() * 10 + 1) / 2;
		if (s.modified()) g.fill(rx - 5, ty + 2, rx - 2, ty + 5, Theme.ACCENT);
		int controlW = controlWidth(s);
		Ui.text(g, Ui.fit(s.name, rw - controlW - 10), rx, ty,
				hov && hoveredName ? Theme.ACCENT : faded ? Theme.FAINT : Theme.TEXT);
		for (String line : desc) Ui.text(g, line, rx, ty += 10, faded ? Theme.mix(Theme.FAINT, Theme.WINDOW, 0.25f) : Theme.MUTED);

		int right = rx + rw, middle = ry + (rh - 8) / 2;
		int[] button = {right - controlW, ry + (rh - 16) / 2, controlW, 16};
		boolean onButton = hov && mx >= button[0];
		if (s instanceof Toggle t) {
			float target = t.get() ? 1f : 0f;
			float a = anim.getOrDefault(t, target);
			a += (target - a) * 0.35f;
			if (Math.abs(target - a) < 0.02f) a = target;
			anim.put(t, a);
			Ui.toggle(g, right - Ui.TOGGLE_W, ry + (rh - Ui.TOGGLE_H) / 2, a, faded);
		} else if (s instanceof Slider sl) {
			int tw = sliderTrackWidth(), tx = right - tw, by = ry + rh / 2 - 1;
			boolean active = hov || dragging == sl;
			Ui.bar(g, tx, by, tw, 2, sl.fraction(), faded ? Theme.FAINT : Theme.ACCENT);
			int kx = tx + Math.round(sl.fraction() * (tw - 4));
			g.fill(kx, by - 4, kx + 4, by + 6, active ? 0xFFFFFFFF : faded ? Theme.FAINT : Theme.TEXT);
			Ui.right(g, sl.display(), tx - 6, middle, active ? Theme.TEXT : Theme.MUTED);
		} else if (s instanceof StringList l) {
			Ui.button(g, button, editLabel(l), Ui.Kind.NEUTRAL, true, onButton);
		} else if (s instanceof Action act) {
			Ui.button(g, button, act.button, Ui.Kind.NEUTRAL, true, onButton);
		} else if (s instanceof Setting.Choice ch) {
			Ui.button(g, button, ch.get(), Ui.Kind.NEUTRAL, true, onButton);
			boolean back = onButton && onBackArrow(mx);
			Icon.LEFT.middle(g, button[0] + 1, button[1], ARROW_W, 16, back ? Theme.TEXT : Theme.FAINT);
			Icon.RIGHT.middle(g, right - ARROW_W - 1, button[1], ARROW_W, 16, onButton && !back ? Theme.TEXT : Theme.FAINT);
		} else if (s instanceof Setting.Color col) {
			int sw = 22, sh = 11, sx = right - sw, sy = ry + (rh - sh) / 2;
			g.fill(sx, sy, sx + sw, sy + sh, 0xFF000000 | col.get());
			Theme.outline(g, sx, sy, sw, sh, hov ? Theme.TEXT : Theme.EDGE);
			Ui.right(g, String.format("#%06X", col.get()), sx - 6, middle, hov ? Theme.TEXT : Theme.MUTED);
		}
	}

	private static String editLabel(StringList l) {
		return l.get().isEmpty() ? "Edit" : "Edit (" + l.get().size() + ")";
	}

	/** The arrows at both ends of a choice's button. Clicking the left one goes back. */
	private static final int ARROW_W = 13;

	private boolean onBackArrow(double mx) {
		return hovered instanceof Setting.Choice c && mx < rowX() + rowW() - controlWidth(c) + ARROW_W + 2;
	}

	private int sliderTrackWidth() {
		return Math.min(90, rowW() / 3);
	}

	private int controlWidth(Setting s) {
		if (s instanceof Toggle) return Ui.TOGGLE_W;
		if (s instanceof Slider sl) return sliderTrackWidth() + 6 + font.width(sl.display());
		if (s instanceof StringList l) return Math.max(40, font.width(editLabel(l)) + 14);
		if (s instanceof Action a) return Math.max(40, font.width(a.button) + 16);
		if (s instanceof Setting.Color) return 28 + font.width("#000000");
		if (s instanceof Setting.Choice ch) {
			int w = 40;
			for (String o : ch.options) w = Math.max(w, font.width(o) + ARROW_W * 2 + 6);
			return w;
		}
		return 0;
	}

	private void drawFooter(GuiGraphicsExtractor g, int mx, int my) {
		int[] hud = hudRect(), done = doneRect();
		int fx = rowX(), maxW = hud[0] - 10 - fx;
		String about = "";
		if (hoveredHeading) about = "Click to open this section.";
		else if (hoveredName) about = "Click to go to this setting.";
		else if (searching && picked != null && hovered == null) about = "Enter goes to the picked setting, ↑ ↓ pick another.";
		else if (hovered != null && hovered.modified()) about = "You changed this. Right-click to reset it.";
		Ui.text(g, Ui.fit(about.isEmpty() ? "Right-click a setting to reset it." : about, maxW), fx, y0 + h - FOOTER + 10,
				about.isEmpty() ? Theme.FAINT : Theme.MUTED);
		Ui.button(g, hud, "HUD layout", Ui.Kind.NEUTRAL, true, Ui.in(hud, mx, my));
		Ui.button(g, done, "Done", Ui.Kind.PRIMARY, true, Ui.in(done, mx, my));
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
		if (Ui.in(searchRect(), mx, my)) {
			setFocused(search);
			search.setFocused(true);
			super.mouseClicked(event, doubleClick);
			return true;
		}
		if (search.isFocused()) {
			search.setFocused(false);
			setFocused(null);
		}
		if (button == Keys.MOUSE_BUTTON_LEFT && Ui.in(closeRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		if (button == Keys.MOUSE_BUTTON_LEFT && Ui.in(doneRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		if (button == Keys.MOUSE_BUTTON_LEFT && Ui.in(hudRect(), mx, my)) {
			click();
			SkyToolsConfig.save();
			minecraft.setScreenAndShow(new HudEditorScreen(this));
			return true;
		}
		// sidebar: a category, or one of the open category's sections
		Side entry = button == Keys.MOUSE_BUTTON_LEFT ? sideAt(mx, my) : null;
		if (entry != null) {
			if (entry.sec() < 0) selectCategory(entry.cat());
			else jumpTo(entry.cat(), entry.sec());
			click();
			return true;
		}
		// rows
		Row r = rowAt(mx, my);
		if (r != null && r.kind() == Kind.SECTION && button == Keys.MOUSE_BUTTON_LEFT && onHeadingLink(r, mx)) {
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
				if (onNameLink(r, mx)) {
					jumpTo(r.cat(), r.sec(), s);
					click();
				} else if (s instanceof Toggle t) {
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
					if (minecraft.hasShiftDown() || onBackArrow(mx)) ch.previous();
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
		if (mx >= x0 && mx < x0 + side && my >= sideTop() && my < sideBottom() && maxSideScroll() > 0) {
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
		if (key == Keys.KEY_TAB && !searching) {
			int n = categories.size();
			selectCategory((category + (minecraft.hasShiftDown() ? n - 1 : 1)) % n);
			click();
			return true;
		}
		// In the search box: ↑ / ↓ pick a result, Enter goes to it
		if (searching && search.isFocused()) {
			if (key == Keys.KEY_DOWN || key == Keys.KEY_UP) {
				pick(key == Keys.KEY_DOWN ? 1 : -1);
				return true;
			}
			if (key == Keys.KEY_RETURN || key == Keys.KEY_NUMPADENTER) {
				Row r = pickedRow();
				if (r != null) {
					jumpTo(r.cat(), r.sec(), r.setting());
					click();
				}
				return true;
			}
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
		if (event.key() == Keys.KEY_F && event.hasControlDown()) {
			setFocused(search);
			search.setFocused(true);
			return true;
		}
		if (event.key() == Keys.KEY_ESCAPE && search.isFocused() && !search.getValue().isEmpty()) {
			search.setValue("");
			return true;
		}
		if (!search.isFocused()) {
			if (event.key() == Keys.KEY_DOWN || event.key() == Keys.KEY_PAGEDOWN) {
				targetScroll = Math.min(maxScroll(), targetScroll + (event.key() == Keys.KEY_DOWN ? 28 : contentH() - 20));
				return true;
			}
			if (event.key() == Keys.KEY_UP || event.key() == Keys.KEY_PAGEUP) {
				targetScroll = Math.max(0, targetScroll - (event.key() == Keys.KEY_UP ? 28 : contentH() - 20));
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

	/** Goes to the picked search result, like Enter; returns the setting's name if it's in view then, or "". */
	public String openPicked() {
		Row r = pickedRow();
		if (r == null) return "";
		jumpTo(r.cat(), r.sec(), r.setting());
		scroll = targetScroll;
		for (Row now : rows) {
			if (now.setting() == r.setting() && now.y() >= scroll && now.y() + now.height() <= scroll + contentH()) return now.setting().name;
		}
		return "";
	}

	/** Setting rows currently listed (after the last frame). */
	public int settingRowCount() {
		int n = 0;
		for (Row r : rows) if (r.kind() == Kind.SETTING) n++;
		return n;
	}
}
