package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Theme;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Recipes;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.Numbers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The crafting menu (O, or Tools › Recipes): search every SkyBlock item and see its 3×3 crafting grid (or what the Forge, Kat or a villager needs), what each
 * ingredient costs for however many you want to make, and the cheapest way to make it from scratch. Click any
 * ingredient (in the grid or the list) to open its recipe; right-click, Backspace or the trail at the top goes back.
 * Recipes come from the NotEnoughUpdates repo, prices from the bazaar and auction house.
 */
public final class RecipeBrowserScreen extends Screen {
	private static final int CELL = 18, TOP = 28;
	private static final int GOLD = 0xFFFFAA00;
	private static final int[] PRESETS = {1, 16, 64, 160};
	/** Items you looked at this session, newest first. */
	private static final ArrayDeque<String> RECENT = new ArrayDeque<>();

	private record Hit(int x, int y, int w, int h, Runnable action) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final Screen parent;
	private final String initialQuery;
	private final String initialItem;
	private EditBox search;
	private String lastQuery;
	private List<String> results = List.of();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private final ArrayDeque<String> history = new ArrayDeque<>();
	private String selected;
	private double scroll, listScroll;
	private int variant, amount = 1;
	/** 0 = this recipe's ingredients, 1 = cheapest from scratch. */
	private int tab;
	private final List<Hit> hits = new ArrayList<>();
	private int[] amountBox = {0, 0, 0, 0};
	private int[] listBox = {0, 0, 0, 0};
	private int listRows;

	private Map<String, Double> rawCache = Map.of();
	private String rawKey = "";
	private long rawAt;

	public RecipeBrowserScreen(Screen parent, String query) {
		this(parent, query, null);
	}

	/** Opens straight on {@code itemId}'s recipe (O over an item in an inventory). */
	public RecipeBrowserScreen(Screen parent, String query, String itemId) {
		super(Component.literal("Crafting"));
		this.parent = parent;
		this.initialQuery = query == null ? "" : query;
		this.initialItem = itemId == null || itemId.isEmpty() ? null : itemId;
	}

	@Override
	protected void init() {
		if (ItemRepo.count() == 0) ItemRepo.load(); // O works off SkyBlock too
		search = new com.sbrat.core.SearchClear.Box(font, 10, 8, leftWidth(), 14, Component.literal("Search"));
		search.setHint(Component.literal("Search items…"));
		search.setValue(initialQuery);
		addRenderableWidget(search);
		if (initialItem != null && selected == null) select(initialItem);
		if (selected == null) setInitialFocus(search);
	}

	private int leftWidth() {
		int cols = Math.max(4, Math.min(12, (width / 2 - 30) / CELL));
		return cols * CELL + 8;
	}

	private int cols() {
		return (leftWidth() - 8) / CELL;
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}

	/** Items whose name contains the search, sorted by name. Public for the self-test. */
	public static List<String> search(java.util.Collection<ItemRepo.Info> all, String query) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		List<ItemRepo.Info> hits = new ArrayList<>();
		for (ItemRepo.Info i : all) {
			if (q.isEmpty() || i.name().toLowerCase(Locale.ROOT).contains(q) || i.id().toLowerCase(Locale.ROOT).contains(q.replace(' ', '_'))) hits.add(i);
		}
		hits.sort(Comparator.comparing((ItemRepo.Info i) -> !i.name().toLowerCase(Locale.ROOT).startsWith(q)).thenComparing(ItemRepo.Info::name));
		List<String> out = new ArrayList<>(hits.size());
		for (ItemRepo.Info i : hits) out.add(i.id());
		return out;
	}

	/** How many crafts it takes to make {@code amount} items when one craft makes {@code makes}. Public for the self-test. */
	public static int craftsFor(int amount, int makes) {
		return (amount + Math.max(1, makes) - 1) / Math.max(1, makes);
	}

	/** Hypixel's items, plus the ones it leaves out (pets, books, Kuudra keys…). */
	private static List<ItemRepo.Info> everything() {
		List<ItemRepo.Info> out = new ArrayList<>(ItemRepo.all());
		if (out.isEmpty()) return out; // still loading
		java.util.Set<String> known = new java.util.HashSet<>();
		for (ItemRepo.Info i : out) known.add(i.id());
		for (ItemRepo.Info i : ExtraItems.all()) if (!known.contains(i.id())) out.add(i);
		return out;
	}

	private ItemStack icon(String id) {
		if (ItemRepo.count() == 0) return LegacyItems.icon(id); // don't remember the placeholder
		return icons.computeIfAbsent(id, LegacyItems::icon);
	}

	private void select(String id) {
		if (id == null || id.equals(selected)) return;
		if (selected != null) history.push(selected);
		show(id);
	}

	private void show(String id) {
		selected = id;
		variant = 0;
		listScroll = 0;
		if (id != null) {
			RECENT.remove(id);
			RECENT.addFirst(id);
			while (RECENT.size() > 12) RECENT.removeLast();
			Recipes.all(id); // start fetching
		}
	}

	private void back() {
		show(history.isEmpty() ? null : history.pop());
	}

	/** Goes back until {@code id} is shown again (a click on the trail). */
	private void backTo(String id) {
		while (!history.isEmpty() && !id.equals(selected)) show(history.pop());
	}

	private void changeAmount(int by) {
		amount = Math.max(1, Math.min(99_999, amount + by));
	}

	private List<Recipes.Recipe> recipes() {
		return selected == null ? null : Recipes.all(selected);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		int step = minecraft.hasShiftDown() ? 10 : 1;
		if (selected != null && in(amountBox, mx, my)) {
			changeAmount(v > 0 ? step : -step);
			return true;
		}
		if (selected != null && in(listBox, mx, my)) {
			listScroll = Math.max(0, Math.min(Math.max(0, listRows - listBox[3] / 18), listScroll - v));
			return true;
		}
		int rows = (results.size() + cols() - 1) / cols();
		int visible = Math.max(1, (height - TOP - 12) / CELL);
		scroll = Math.max(0, Math.min(Math.max(0, rows - visible), scroll - v * 2));
		return true;
	}

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		double mx = event.x(), my = event.y();
		int lw = leftWidth();
		if (event.button() == Keys.MOUSE_BUTTON_RIGHT && mx > lw + 20) {
			back();
			return true;
		}
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		for (Hit h : List.copyOf(hits)) {
			if (h.contains(mx, my)) {
				h.action().run();
				return true;
			}
		}
		if (mx >= 14 && mx < 14 + cols() * CELL && my >= TOP + 4) {
			int col = (int) ((mx - 14) / CELL), row = (int) ((my - TOP - 4) / CELL) + (int) scroll;
			int i = row * cols() + col;
			if (col < cols() && i >= 0 && i < results.size()) {
				select(results.get(i));
				if (search != null) search.setFocused(false);
				setFocused(null);
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		boolean typing = search != null && search.isFocused();
		if (key == Keys.KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (typing && (key == Keys.KEY_RETURN || key == Keys.KEY_NUMPADENTER) && !results.isEmpty()) {
			select(results.get(0));
			search.setFocused(false);
			setFocused(null);
			return true;
		}
		if (!typing) {
			if (Keybinds.craftingMenu != null && Keybinds.craftingMenu.matches(event)) {
				onClose(); // O again closes it
				return true;
			}
			if (key == Keys.KEY_BACKSPACE) {
				back();
				return true;
			}
			List<Recipes.Recipe> rs = recipes();
			if ((key == Keys.KEY_LEFT || key == Keys.KEY_RIGHT) && rs != null && rs.size() > 1) {
				variant = Math.floorMod(variant + (key == Keys.KEY_RIGHT ? 1 : -1), rs.size());
				return true;
			}
			if (key == Keys.KEY_UP || key == Keys.KEY_DOWN) {
				changeAmount(key == Keys.KEY_UP ? 1 : -1);
				return true;
			}
			if (key == Keys.KEY_TAB) {
				tab = 1 - tab;
				listScroll = 0;
				return true;
			}
			if (key == Keys.KEY_F && event.hasControlDown() && search != null) {
				setFocused(search);
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		g.fill(0, 0, width, height, 0xC0080810);
		hits.clear();
		String q = search == null ? "" : search.getValue();
		if (!q.equals(lastQuery) || (results.isEmpty() && ItemRepo.count() > 0)) {
			lastQuery = q;
			results = search(everything(), q);
			scroll = 0;
		}
		int lw = leftWidth(), cols = cols();
		ItemStack hovered = ItemStack.EMPTY;
		List<net.minecraft.util.FormattedCharSequence> textTip = null;

		// Left: every item matching the search.
		Theme.panel(g, 10, TOP, lw, height - TOP - 8, 0xF0141420);
		int visibleRows = Math.max(1, (height - TOP - 12) / CELL);
		int first = (int) scroll * cols;
		for (int i = first; i < Math.min(results.size(), first + visibleRows * cols); i++) {
			int x = 14 + ((i - first) % cols) * CELL, y = TOP + 4 + ((i - first) / cols) * CELL;
			String id = results.get(i);
			boolean over = mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17;
			if (id.equals(selected)) g.fill(x - 1, y - 1, x + 17, y + 17, Theme.withAlpha(Theme.ACCENT, 0x80));
			else if (over) g.fill(x - 1, y - 1, x + 17, y + 17, 0x30FFFFFF);
			ItemStack s = icon(id);
			g.item(s, x, y);
			if (over) hovered = s;
		}
		if (results.isEmpty()) g.text(font, ItemRepo.count() == 0 ? "Loading items…" : "No items match.", 16, TOP + 8, Theme.MUTED, false);

		// Right: the selected item.
		int rx = lw + 20, rw = width - rx - 10, bottom = height - 8;
		Theme.panel(g, rx, TOP, rw, bottom - TOP, 0xF0141420);
		amountBox = new int[]{0, 0, 0, 0};
		listBox = new int[]{0, 0, 0, 0};
		if (selected == null) {
			hovered = emptyState(g, rx, rw, mx, my, hovered);
		} else {
			int y = TOP + 6;
			trail(g, rx + 8, y, rw - 16, mx, my);

			// Header: icon, name, buy price, wiki link.
			y += 14;
			ItemStack s = icon(selected);
			g.item(s, rx + 8, y);
			if (mx >= rx + 8 && mx < rx + 24 && my >= y && my < y + 16) hovered = s;
			String wiki = "Wiki ↗";
			int wx = rx + rw - 10 - font.width(wiki);
			boolean wikiOver = mx >= wx - 3 && mx < wx + font.width(wiki) + 3 && my >= y && my < y + 12;
			Theme.accentButton(g, wx - 3, y, font.width(wiki) + 6, 12, wikiOver);
			g.text(font, wiki, wx, y + 2, Theme.TEXT, false);
			String name = ItemRepo.displayName(selected);
			hits.add(new Hit(wx - 3, y, font.width(wiki) + 6, 12, () -> ConfirmLinkScreen.confirmLinkNow(this,
					java.net.URI.create(ItemHotkeys.wikiSearchUrl(name)))));
			g.text(font, font.plainSubstrByWidth(name, wx - rx - 40), rx + 30, y + 1, Theme.TEXT, false);
			double buy = Recipes.buyPrice(selected);
			List<Recipes.Recipe> rs = recipes();
			Recipes.Recipe shown = rs == null || rs.isEmpty() ? null : rs.get(Math.floorMod(variant, rs.size()));
			g.text(font, "Buy: " + (Double.isNaN(buy) ? "not for sale" : Numbers.coins(buy) + " each")
					+ (shown == null || shown.kind() == Recipes.Kind.CRAFT ? "" : " · " + shown.kind().label
					+ (shown.seconds() > 0 ? ": " + Numbers.duration(shown.seconds() * 1000) : "")), rx + 30, y + 11, Theme.MUTED, false);

			y += 26;
			if (rs == null) {
				g.text(font, Recipes.failed(selected) ? "Couldn't load the recipe. Trying again in a minute." : "Loading recipe…", rx + 8, y, Theme.MUTED, false);
			} else if (rs.isEmpty()) {
				g.text(font, "No recipe for this item.", rx + 8, y, Theme.MUTED, false);
				ItemRepo.Info info = ItemRepo.get(selected);
				if (info != null && info.npcSellPrice() > 0) g.text(font, "NPC pays " + Numbers.coins(info.npcSellPrice()), rx + 8, y + 12, Theme.MUTED, false);
			} else {
				variant = Math.floorMod(variant, rs.size());
				Recipes.Recipe r = rs.get(variant);
				var gridHover = grid(g, r, rx + 8, y, mx, my, rs.size());
				if (gridHover != null) hovered = gridHover;
				amountControl(g, rx + 130, y, rw - 138, mx, my);
				y += 64;
				var listHover = details(g, r, buy, rx, y, rw, bottom, mx, my);
				if (listHover != null) {
					if (listHover.isEmpty()) textTip = List.of(Component.literal("Has its own recipe: click to open it").getVisualOrderText());
					else hovered = listHover;
				}
			}
			g.text(font, history.isEmpty() ? "↑↓ amount · Tab: switch view" : "Right-click or Backspace: back · ↑↓ amount · Tab: switch view",
					rx + 8, bottom - 11, Theme.FAINT, false);
		}
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
		else if (textTip != null) g.setTooltipForNextFrame(font, textTip, mx, my);
	}

	/** Nothing picked yet: recently viewed items and the controls. */
	private ItemStack emptyState(GuiGraphicsExtractor g, int rx, int rw, int mx, int my, ItemStack hovered) {
		int y = TOP + 10;
		g.text(font, "Crafting", rx + 8, y, Theme.ACCENT, false);
		y += 14;
		g.text(font, "Pick an item on the left, or type and press Enter.", rx + 8, y, Theme.MUTED, false);
		y += 18;
		if (!RECENT.isEmpty()) {
			g.text(font, "Recently viewed", rx + 8, y, Theme.TEXT, false);
			y += 12;
			int x = rx + 8;
			for (String id : List.copyOf(RECENT)) {
				if (x + 18 > rx + rw - 8) break;
				boolean over = mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17;
				if (over) g.fill(x - 1, y - 1, x + 17, y + 17, 0x30FFFFFF);
				ItemStack s = icon(id);
				g.item(s, x, y);
				if (over) hovered = s;
				hits.add(new Hit(x - 1, y - 1, 18, 18, () -> select(id)));
				x += 20;
			}
			y += 26;
		}
		String[] tips = {
				"O opens this anywhere. In an inventory, O over an item opens its recipe.",
				"Click an ingredient to open its recipe; right-click goes back.",
				"Scroll over the amount (Shift: ×10) to plan a bigger craft.",
				"\"Cheapest from scratch\" crafts each part yourself when that's cheaper than buying it."};
		for (String t : tips) {
			for (var line : font.split(Component.literal("• " + t), rw - 16)) {
				g.text(font, line, rx + 8, y, Theme.MUTED, false);
				y += 10;
			}
			y += 2;
		}
		return hovered;
	}

	/** "Crafting › A › B › C": click a step to go back to it. */
	private void trail(GuiGraphicsExtractor g, int x, int y, int maxW, int mx, int my) {
		List<String> steps = new ArrayList<>(history);
		java.util.Collections.reverse(steps);
		steps.add(selected);
		int start = Math.max(0, steps.size() - 4), end = x + maxW;
		String home = "Crafting";
		boolean homeOver = mx >= x && mx < x + font.width(home) && my >= y - 1 && my < y + 10;
		g.text(font, home, x, y, homeOver ? Theme.TEXT : Theme.ACCENT, false);
		hits.add(new Hit(x, y - 1, font.width(home), 11, () -> {
			history.clear();
			show(null);
		}));
		x += font.width(home);
		if (start > 0) {
			g.text(font, " › …", x, y, Theme.FAINT, false);
			x += font.width(" › …");
		}
		for (int i = start; i < steps.size(); i++) {
			String sep = " › ";
			g.text(font, sep, x, y, Theme.FAINT, false);
			x += font.width(sep);
			String id = steps.get(i);
			String label = font.plainSubstrByWidth(ItemRepo.displayName(id), 90);
			boolean last = i == steps.size() - 1;
			if (x + font.width(label) > end) break;
			boolean over = !last && mx >= x && mx < x + font.width(label) && my >= y - 1 && my < y + 10;
			g.text(font, label, x, y, last ? Theme.TEXT : over ? Theme.TEXT : Theme.MUTED, false);
			if (!last) hits.add(new Hit(x, y - 1, font.width(label), 11, () -> backTo(id)));
			x += font.width(label);
		}
	}

	/** The 3×3 grid, the arrow and the output. Returns the hovered stack, if any. */
	private ItemStack grid(GuiGraphicsExtractor g, Recipes.Recipe r, int x, int y, int mx, int my, int variants) {
		ItemStack hovered = null;
		Theme.panel(g, x - 2, y - 2, 3 * CELL + 4, 3 * CELL + 4, 0xFF0C0C14);
		for (int i = 0; i < 9; i++) {
			int sx = x + (i % 3) * CELL, sy = y + (i / 3) * CELL;
			g.fill(sx, sy, sx + 17, sy + 17, 0xFF262636);
			Recipes.Slot slot = r.grid().get(i);
			if (slot == null) continue;
			boolean over = mx >= sx && mx < sx + 17 && my >= sy && my < sy + 17;
			if (over) g.fill(sx, sy, sx + 17, sy + 17, 0x40FFFFFF);
			ItemStack s = icon(slot.id());
			g.item(s, sx, sy);
			if (slot.count() > 1) count(g, slot.count(), sx, sy);
			if (over) hovered = s;
			String id = slot.id();
			hits.add(new Hit(sx, sy, 17, 17, () -> select(id)));
		}
		int ax = x + 3 * CELL + 8, ay = y + CELL + 4;
		g.text(font, "→", ax, ay, Theme.MUTED, false);
		int ox = ax + 16, oy = y + CELL;
		Theme.panel(g, ox - 3, oy - 3, 22, 22, 0xFF0C0C14);
		g.fill(ox - 1, oy - 1, ox + 17, oy + 17, 0xFF262636);
		ItemStack out = icon(selected);
		g.item(out, ox, oy);
		if (r.makes() > 1) count(g, r.makes(), ox, oy);
		if (mx >= ox && mx < ox + 16 && my >= oy && my < oy + 16) hovered = out;
		if (variants > 1) {
			String label = "◀ " + (variant + 1) + "/" + variants + " ▶";
			int lx = ax - 2, ly = y + 3 * CELL - 6;
			g.text(font, label, lx, ly, Theme.MUTED, false);
			int half = font.width(label) / 2;
			hits.add(new Hit(lx - 2, ly - 2, half + 2, 12, () -> variant--));
			hits.add(new Hit(lx + half, ly - 2, half + 2, 12, () -> variant++));
			g.text(font, "recipe", lx, ly + 10, Theme.FAINT, false);
		}
		return hovered;
	}

	private void count(GuiGraphicsExtractor g, int n, int x, int y) {
		String c = n >= 1000 ? (n / 1000) + "k" : String.valueOf(n);
		g.text(font, c, x + 17 - font.width(c), y + 9, 0xFFFFFFFF, true);
	}

	/** "Make: [-] 16 [+]" with quick presets. */
	private void amountControl(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my) {
		if (w < 60) return;
		g.text(font, "Make", x, y, Theme.TEXT, false);
		int by = y + 12;
		button(g, "−", x, by, 14, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? -10 : -1));
		String n = String.valueOf(amount);
		int nw = Math.max(30, font.width(n) + 8);
		g.fill(x + 16, by, x + 16 + nw, by + 14, 0xFF0C0C14);
		Theme.outline(g, x + 16, by, nw, 14, Theme.LINE);
		g.text(font, n, x + 16 + (nw - font.width(n)) / 2, by + 3, GOLD, false);
		button(g, "+", x + 18 + nw, by, 14, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? 10 : 1));
		amountBox = new int[]{x, y, Math.min(w, 34 + nw), 28};
		int px = x, py = by + 18;
		for (int p : PRESETS) {
			String label = "×" + p;
			int pw = font.width(label) + 6;
			if (px + pw > x + w) break;
			boolean active = amount == p;
			boolean over = mx >= px && mx < px + pw && my >= py && my < py + 12;
			if (active) g.fill(px, py, px + pw, py + 12, Theme.withAlpha(Theme.ACCENT, 0x80));
			else Theme.accentButton(g, px, py, pw, 12, over);
			g.text(font, label, px + 3, py + 2, Theme.TEXT, false);
			hits.add(new Hit(px, py, pw, 12, () -> amount = p));
			px += pw + 3;
		}
	}

	private void button(GuiGraphicsExtractor g, String label, int x, int y, int w, int mx, int my, Runnable action) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + 14;
		Theme.accentButton(g, x, y, w, 14, over);
		g.text(font, label, x + (w - font.width(label)) / 2, y + 3, Theme.TEXT, false);
		hits.add(new Hit(x, y, w, 14, action));
	}

	/**
	 * Tabs, the ingredient list for the chosen amount and the cost summary. Returns the hovered stack, EMPTY when
	 * the mouse is on a "has a recipe" marker, or null.
	 */
	private ItemStack details(GuiGraphicsExtractor g, Recipes.Recipe r, double buy, int rx, int y, int rw, int bottom, int mx, int my) {
		ItemStack hovered = null;
		String[] tabs = {"Ingredients", "Cheapest from scratch"};
		int tx = rx + 8;
		for (int i = 0; i < tabs.length; i++) {
			int tw = font.width(tabs[i]) + 10;
			boolean over = mx >= tx && mx < tx + tw && my >= y && my < y + 14;
			if (tab == i) g.fill(tx, y, tx + tw, y + 14, Theme.withAlpha(Theme.ACCENT, 0x90));
			else Theme.panel(g, tx, y, tw, 14, over ? Theme.ROW_HOVER : Theme.ROW);
			g.text(font, tabs[i], tx + 5, y + 3, tab == i || over ? Theme.TEXT : Theme.MUTED, false);
			int which = i;
			hits.add(new Hit(tx, y, tw, 14, () -> {
				tab = which;
				listScroll = 0;
			}));
			tx += tw + 4;
		}
		y += 20;

		int crafts = craftsFor(amount, r.makes());
		List<String> ids = new ArrayList<>();
		List<Double> counts = new ArrayList<>();
		if (tab == 0) {
			for (Map.Entry<String, Integer> e : r.totals().entrySet()) {
				ids.add(e.getKey());
				counts.add((double) e.getValue() * crafts);
			}
		} else {
			for (Map.Entry<String, Double> e : raw(r).entrySet()) {
				ids.add(e.getKey());
				counts.add(e.getValue());
			}
		}

		int summaryH = 34;
		int listTop = y, listBottom = bottom - 14 - summaryH;
		listBox = new int[]{rx, listTop, rw, Math.max(18, listBottom - listTop)};
		listRows = ids.size();
		int maxRows = Math.max(1, (listBottom - listTop) / 18);
		listScroll = Math.max(0, Math.min(listScroll, Math.max(0, ids.size() - maxRows)));
		double total = 0;
		boolean missing = false;
		for (int i = 0; i < ids.size(); i++) {
			double each = Recipes.buyPrice(ids.get(i));
			if (Double.isNaN(each)) missing = true;
			else total += each * counts.get(i);
		}
		if (ids.isEmpty()) g.text(font, "Working it out…", rx + 8, y + 4, Theme.MUTED, false);
		for (int i = (int) listScroll; i < ids.size() && i < (int) listScroll + maxRows; i++) {
			String ing = ids.get(i);
			double n = Math.ceil(counts.get(i));
			boolean over = mx >= rx + 4 && mx < rx + rw - 4 && my >= y - 1 && my < y + 17;
			if (over) g.fill(rx + 4, y - 1, rx + rw - 4, y + 17, 0x20FFFFFF);
			ItemStack is = icon(ing);
			g.item(is, rx + 8, y);
			if (mx >= rx + 8 && mx < rx + 24 && my >= y && my < y + 16) hovered = is;
			double each = Recipes.buyPrice(ing);
			String price = Double.isNaN(each) ? "?" : Numbers.coins(each * n);
			int px = rx + rw - 8 - font.width(price);
			Map<String, Integer> sub = Recipes.cached(ing);
			boolean craftable = sub != null && !sub.isEmpty();
			String label = Numbers.full(n) + "× " + ItemRepo.displayName(ing);
			int room = px - (rx + 28) - (craftable ? 14 : 4);
			g.text(font, font.plainSubstrByWidth(label, room), rx + 28, y + 4, Theme.TEXT, false);
			if (craftable) {
				int cx = px - 12;
				g.text(font, "⚒", cx, y + 4, Theme.ACCENT, false);
				if (hovered == null && mx >= cx && mx < cx + 9 && my >= y && my < y + 16) hovered = ItemStack.EMPTY;
			}
			g.text(font, price, px, y + 4, GOLD, false);
			hits.add(new Hit(rx + 4, y - 1, rw - 8, 18, () -> select(ing)));
			y += 18;
		}
		if (ids.size() > maxRows) {
			String more = ((int) listScroll + 1) + "–" + Math.min(ids.size(), (int) listScroll + maxRows) + " of " + ids.size() + " (scroll)";
			g.text(font, more, rx + rw - 8 - font.width(more), listBottom + 1, Theme.FAINT, false);
		}

		// Summary: what it costs vs buying it.
		int sy = bottom - 14 - summaryH + 8;
		String what = amount == 1 ? "" : " for " + Numbers.full(amount);
		g.text(font, (tab == 0 ? "Craft cost" : "From scratch") + what + ": " + Numbers.coins(total) + (missing ? "+" : ""), rx + 8, sy, GOLD, false);
		if (crafts * r.makes() > amount) {
			String extra = "(makes " + Numbers.full(crafts * r.makes()) + ")";
			g.text(font, extra, rx + rw - 8 - font.width(extra), sy, Theme.FAINT, false);
		}
		if (!Double.isNaN(buy) && !missing) {
			double buyAll = buy * amount;
			boolean craft = total < buyAll;
			g.text(font, (craft ? "Crafting saves " : "Buying saves ") + Numbers.coins(Math.abs(buyAll - total))
					+ " (buying: " + Numbers.coins(buyAll) + ")", rx + 8, sy + 11, craft ? Theme.GOOD : Theme.WARN, false);
		} else if (missing) {
			g.text(font, "+ some ingredients have no price", rx + 8, sy + 11, Theme.FAINT, false);
		}
		return hovered;
	}

	/** Cheapest-from-scratch materials, recomputed at most twice a second (it walks several recipes). */
	private Map<String, Double> raw(Recipes.Recipe r) {
		String key = selected + "|" + variant + "|" + amount;
		long now = System.currentTimeMillis();
		if (!key.equals(rawKey) || now - rawAt > 500) {
			rawKey = key;
			rawAt = now;
			rawCache = Recipes.rawMaterials(r, amount);
		}
		return rawCache;
	}
}
