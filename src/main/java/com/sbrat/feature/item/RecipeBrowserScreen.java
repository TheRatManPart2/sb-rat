package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.Keybinds;
import com.sbrat.core.SearchClear;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Recipes;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.Numbers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
 * The crafting menu (O, or Tools › Recipes): search every SkyBlock item and see its 3×3 crafting grid (or what
 * the Forge, Kat or a villager needs), what each ingredient costs for however many you want to make, and the
 * cheapest way to make it from scratch. Click any ingredient (in the grid or the list) to open its recipe; right-click, Backspace or the trail at the top goes back.
 * Recipes come from the NotEnoughUpdates repo, prices from the bazaar and auction house.
 */
public final class RecipeBrowserScreen extends Screen {
	private static final int CELL = 18, HEADER = 32, PAD = 12, GAP = 4;
	/** Height of an item tile on the left and of an ingredient line on the right. */
	private static final int ROW = 28, LINE = 18;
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
	private SearchClear.Box search;
	private String lastQuery;
	private int searched = -1;
	private List<String> results = List.of();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private final ArrayDeque<String> history = new ArrayDeque<>();
	private String selected;
	private double scroll, listScroll;
	private int variant, amount = 1;
	private int x0, y0, w, h;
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
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Crafting"));
		this.parent = parent;
		this.initialQuery = query == null ? "" : query;
		this.initialItem = itemId == null || itemId.isEmpty() ? null : itemId;
	}

	@Override
	protected void init() {
		if (ItemRepo.count() == 0) ItemRepo.load(); // O works off SkyBlock too
		w = Math.min(width - 16, 576);
		h = Math.min(height - 16, 336);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typed = search == null ? initialQuery : search.getValue();
		int sw = Math.min(130, w / 3);
		search = new SearchClear.Box(font, x0 + w - PAD - 20 - sw, y0 + 8, sw, 16, "Search items");
		search.setValue(typed);
		addRenderableWidget(search);
		if (initialItem != null && selected == null) select(initialItem);
		if (selected == null) setInitialFocus(search);
	}

	private int[] closeRect() { return new int[]{x0 + w - PAD - 16, y0 + 8, 16, 16}; }
	private int top() { return y0 + HEADER; }
	private int bottom() { return y0 + h - PAD; }
	private int listW() { return w >= 520 ? 168 : 140; }
	private int visibleRows() { return Math.max(1, (bottom() - top() + GAP) / (ROW + GAP)); }

	/** The panel on the right: {x, y, width, height}. */
	private int[] panel() {
		int x = x0 + PAD + listW() + 11;
		return new int[]{x, top(), x0 + w - PAD - x, bottom() - top()};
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
		if (id == null || id.equals(selected) || Recipes.COINS.equals(id)) return;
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
			listScroll = Math.max(0, Math.min(Math.max(0, listRows - listBox[3] / LINE), listScroll - v));
			return true;
		}
		scroll = Math.max(0, Math.min(Math.max(0, results.size() - visibleRows()), scroll - Math.signum(v) * (minecraft.hasShiftDown() ? 12 : 3)));
		return true;
	}

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (search.clearClicked(event)) {
			setFocused(search);
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) return true;
		double mx = event.x(), my = event.y();
		if (event.button() == Keys.MOUSE_BUTTON_RIGHT && in(panel(), mx, my)) {
			back();
			return true;
		}
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		if (in(closeRect(), mx, my)) {
			onClose();
			return true;
		}
		for (Hit hit : List.copyOf(hits)) {
			if (hit.contains(mx, my)) {
				hit.action().run();
				return true;
			}
		}
		for (int i = 0; i < visibleRows(); i++) {
			int at = (int) scroll + i;
			if (at >= results.size() || !in(new int[]{x0 + PAD, top() + i * (ROW + GAP), listW(), ROW}, mx, my)) continue;
			select(results.get(at));
			search.setFocused(false);
			setFocused(null);
			return true;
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
		hits.clear();
		String q = search.getValue();
		if (!q.equals(lastQuery) || searched != ItemRepo.count()) {
			lastQuery = q;
			searched = ItemRepo.count(); // search again once the item list has loaded
			results = search(everything(), q);
			scroll = 0;
		}
		ItemStack hovered = ItemStack.EMPTY;
		List<net.minecraft.util.FormattedCharSequence> textTip = null;
		Theme.window(g, x0, y0, w, h);
		Ui.title(g, "Crafting", x0 + PAD, y0 + 11, Theme.TEXT);
		Ui.button(g, closeRect(), "✕", Ui.Kind.PLAIN, true, in(closeRect(), mx, my));
		int trailX = x0 + PAD + Ui.TITLE.width("Crafting") + 8;
		if (selected != null) trail(g, trailX, y0 + 13, closeRect()[0] - 4 - Math.min(130, w / 3) - 8 - trailX, mx, my);

		// Left: every item matching the search.
		int lx = x0 + PAD, lw = listW(), rows = visibleRows();
		scroll = Math.max(0, Math.min(Math.max(0, results.size() - rows), scroll));
		for (int i = 0; i < rows && (int) scroll + i < results.size(); i++) {
			String id = results.get((int) scroll + i);
			int y = top() + i * (ROW + GAP);
			boolean over = in(new int[]{lx, y, lw, ROW}, mx, my);
			if (id.equals(selected)) Ui.selected(g, lx, y, lw, ROW);
			else Theme.soft(g, lx, y, lw, ROW, over ? Theme.TILE_HOVER : Theme.TILE);
			ItemStack s = icon(id);
			g.item(s, lx + 7, y + (ROW - 16) / 2);
			double price = Recipes.buyPrice(id);
			boolean two = !Double.isNaN(price);
			g.text(Ui.BOLD, Ui.fit(Ui.BOLD, ItemRepo.displayName(id), lw - 35), lx + 28, y + (two ? 5 : 10), Theme.TEXT, false);
			if (two) g.text(Ui.SMALL, Numbers.coins(price) + " to buy", lx + 28, y + 15, Theme.MUTED, false);
			if (mx >= lx + 7 && mx < lx + 23 && over) hovered = s;
		}
		if (results.isEmpty()) {
			Ui.tile(g, lx, top(), lw, ROW);
			g.text(font, ItemRepo.count() == 0 ? "Loading items…" : "No items match.", lx + 9, top() + 10, Theme.MUTED, false);
		}
		Ui.scrollbar(g, lx + lw + 4, top(), bottom() - top(), scroll, Math.max(0, results.size() - rows));

		// Right: the selected item.
		int[] pan = panel();
		int rx = pan[0] + 10, rw = pan[2] - 20, y = pan[1] + 10, end = pan[1] + pan[3] - 8;
		Ui.tile(g, pan[0], pan[1], pan[2], pan[3]);
		amountBox = new int[]{0, 0, 0, 0};
		listBox = new int[]{0, 0, 0, 0};
		if (selected == null) {
			hovered = emptyState(g, rx, y, rw, end, mx, my, hovered);
		} else {
			List<Recipes.Recipe> rs = recipes();
			boolean craftable = rs != null && !rs.isEmpty();
			double buy = Recipes.buyPrice(selected);
			int tx = rx;
			if (craftable) {
				variant = Math.floorMod(variant, rs.size());
				var gridHover = grid(g, rs.get(variant), rx, y, mx, my, rs.size());
				if (gridHover != null) hovered = gridHover;
				tx = rx + 3 * CELL + 28;
			}
			Recipes.Recipe shown = craftable ? rs.get(variant) : null;
			// the result, twice its size
			Theme.soft(g, tx, y, 40, 40, Theme.WINDOW);
			ItemStack out = icon(selected);
			g.pose().pushMatrix();
			g.pose().translate(tx + 4, y + 4);
			g.pose().scale(2, 2);
			g.item(out, 0, 0);
			g.pose().popMatrix();
			if (shown != null && shown.makes() > 1) count(g, shown.makes(), tx + 21, y + 22);
			if (in(new int[]{tx, y, 40, 40}, mx, my)) hovered = out;
			int nx = tx + 48, nw = rx + rw - nx;
			ItemRepo.Info info = ItemRepo.get(selected);
			int rarity = com.sbrat.util.SkyblockItems.rarityColor(info == null ? "COMMON" : info.tier());
			int ny = y;
			for (String line : Ui.wrap(Ui.BOLD, ItemRepo.displayName(selected), nw, 2)) {
				g.text(Ui.BOLD, line, nx, ny, rarity < 0 ? Theme.TEXT : 0xFF000000 | rarity, false);
				ny += 10;
			}
			String about = Double.isNaN(buy) ? "Not for sale" : Numbers.coins(buy) + " to buy";
			if (shown != null && shown.kind() != Recipes.Kind.CRAFT) {
				about = shown.kind().label + (shown.seconds() > 0 ? ": " + Numbers.duration(shown.seconds() * 1000) : "") + " · " + about;
			}
			g.text(font, Ui.fit(font, about, nw), nx, ny, Theme.MUTED, false);
			if (craftable) {
				amountControl(g, nx, y + 32, nw, mx, my);
				y += 3 * CELL + 8;
				var listHover = details(g, shown, buy, rx, y, rw, end - 25, mx, my);
				if (listHover != null) {
					if (listHover.isEmpty()) textTip = List.of(Component.literal("Has its own recipe: click to open it").getVisualOrderText());
					else hovered = listHover;
				}
			} else {
				y += 52;
				g.text(font, rs != null ? "No recipe for this item."
						: Recipes.failed(selected) ? "Couldn't load the recipe. Trying again in a minute." : "Loading recipe…", rx, y, Theme.MUTED, false);
				if (rs != null && info != null && info.npcSellPrice() > 0) g.text(font, "An NPC pays " + Numbers.coins(info.npcSellPrice()) + " for it.", rx, y + 12, Theme.MUTED, false);
			}
			bottomButtons(g, rx, end - 17, rw, shown != null && shown.kind() == Recipes.Kind.CRAFT, mx, my);
		}
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
		else if (textTip != null) g.setTooltipForNextFrame(font, textTip, mx, my);
	}

	/** Open Hypixel's recipe page (to craft it there), find it on the bazaar or auction house, or read the wiki. */
	private void bottomButtons(GuiGraphicsExtractor g, int x, int y, int bw, boolean craftable, int mx, int my) {
		String id = selected, name = ItemRepo.displayName(id);
		boolean onSkyblock = com.sbrat.util.SkyblockState.inSkyblock();
		boolean bazaar = com.sbrat.data.Prices.bazaar(ExtraItems.marketId(id)) != null;
		int cw = (bw - GAP * 2) / 3;
		wide(g, new int[]{x, y, cw, 17}, "Craft it", Ui.Kind.PRIMARY, onSkyblock && craftable, mx, my, () -> command("viewrecipe " + id));
		wide(g, new int[]{x + cw + GAP, y, cw, 17}, bazaar ? "Buy on bazaar" : "Find on auction", Ui.Kind.NEUTRAL, onSkyblock, mx, my,
				() -> command((bazaar ? "bz " : "ahs ") + name));
		wide(g, new int[]{x + (cw + GAP) * 2, y, bw - (cw + GAP) * 2, 17}, "Wiki", Ui.Kind.NEUTRAL, true, mx, my,
				() -> ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(ItemHotkeys.wikiSearchUrl(name))));
	}

	private void wide(GuiGraphicsExtractor g, int[] r, String label, Ui.Kind kind, boolean enabled, int mx, int my, Runnable action) {
		Ui.button(g, r, label, kind, enabled, enabled && in(r, mx, my));
		if (enabled) hits.add(new Hit(r[0], r[1], r[2], r[3], action));
	}

	private void command(String command) {
		var connection = minecraft.getConnection();
		if (connection == null) return;
		minecraft.setScreenAndShow(null);
		connection.sendCommand(command);
	}

	/** Nothing picked yet: recently viewed items and the controls. */
	private ItemStack emptyState(GuiGraphicsExtractor g, int x0, int y, int rw, int end, int mx, int my, ItemStack hovered) {
		g.text(Ui.BOLD, "Pick an item on the left, or type and press Enter", x0, y, Theme.TEXT, false);
		y += 17;
		if (!RECENT.isEmpty()) {
			g.text(font, "Recently viewed", x0, y, Theme.MUTED, false);
			y += 12;
			int x = x0;
			for (String id : List.copyOf(RECENT)) {
				if (x + 18 > x0 + rw) break;
				boolean over = mx >= x && mx < x + 17 && my >= y && my < y + 17;
				g.fill(x, y, x + 17, y + 17, over ? Theme.ACCENT : Theme.WINDOW);
				ItemStack s = icon(id);
				g.item(s, x, y);
				if (over) hovered = s;
				hits.add(new Hit(x, y, 17, 17, () -> select(id)));
				x += 18;
			}
			y += 25;
		}
		String[] tips = {
				"O opens this anywhere. In an inventory, O over an item opens its recipe.",
				"Click an ingredient to open its recipe. Right-click or Backspace goes back.",
				"Scroll over the amount, or press ↑ and ↓, to plan a bigger craft (Shift: ×10).",
				"\"From scratch\" crafts each part yourself when that's cheaper than buying it. Tab switches to it."};
		for (String t : tips) {
			for (var line : font.split(Component.literal(t), rw)) {
				if (y + 9 > end) return hovered;
				g.text(font, line, x0, y, Theme.MUTED, false);
				y += 10;
			}
			y += 4;
		}
		return hovered;
	}

	/** "A › B › C": click a step to go back to it. */
	private void trail(GuiGraphicsExtractor g, int x, int y, int maxW, int mx, int my) {
		if (history.isEmpty()) return;
		List<String> steps = new ArrayList<>(history);
		java.util.Collections.reverse(steps);
		steps.add(selected);
		int end = x + maxW, start = steps.size() - 1, used = 0;
		// as many of the last steps as fit
		while (start >= 0) {
			int need = font.width(Ui.fit(font, ItemRepo.displayName(steps.get(start)), 80)) + font.width(" › ");
			if (used + need > maxW) break;
			used += need;
			start--;
		}
		for (int i = start + 1; i < steps.size(); i++) {
			String id = steps.get(i);
			String label = Ui.fit(font, ItemRepo.displayName(id), 80);
			boolean last = i == steps.size() - 1;
			if (x + font.width(label) > end) break;
			boolean over = !last && mx >= x && mx < x + font.width(label) && my >= y - 1 && my < y + 10;
			g.text(font, label, x, y, last ? Theme.TEXT : over ? Theme.ACCENT : Theme.MUTED, false);
			if (!last) hits.add(new Hit(x, y - 1, font.width(label), 11, () -> backTo(id)));
			x += font.width(label);
			if (!last) {
				g.text(font, " › ", x, y, Theme.FAINT, false);
				x += font.width(" › ");
			}
		}
	}

	/** The 3×3 grid and the arrow to the result. Returns the hovered stack, if any. */
	private ItemStack grid(GuiGraphicsExtractor g, Recipes.Recipe r, int x, int y, int mx, int my, int variants) {
		ItemStack hovered = null;
		for (int i = 0; i < 9; i++) {
			int sx = x + (i % 3) * CELL, sy = y + (i / 3) * CELL;
			Ui.slot(g, sx, sy);
			Recipes.Slot slot = r.grid().get(i);
			if (slot == null) continue;
			boolean over = mx >= sx && mx < sx + 17 && my >= sy && my < sy + 17;
			if (over) g.fill(sx, sy, sx + 17, sy + 17, Theme.ACCENT);
			ItemStack s = icon(slot.id());
			g.item(s, sx, sy);
			if (slot.count() > 1) count(g, slot.count(), sx, sy);
			if (over) hovered = s;
			String id = slot.id();
			hits.add(new Hit(sx, sy, 17, 17, () -> select(id)));
		}
		// a pixel arrow in the accent color
		int ax = x + 3 * CELL + 6, ay = y + 20;
		g.fill(ax, ay - 1, ax + 9, ay + 2, Theme.ACCENT);
		for (int i = 0; i < 5; i++) g.fill(ax + 9 + i, ay - 4 + i, ax + 10 + i, ay + 5 - i, Theme.ACCENT);
		if (variants > 1) {
			String label = "‹ " + (variant + 1) + "/" + variants + " ›";
			int lw = Ui.SMALL.width(label), lx = ax + 7 - lw / 2, ly = y + 3 * CELL - 10;
			boolean over = in(new int[]{lx - 2, ly - 2, lw + 4, 12}, mx, my);
			g.text(Ui.SMALL, label, lx, ly, over ? Theme.ACCENT : Theme.MUTED, false);
			hits.add(new Hit(lx - 2, ly - 2, lw / 2 + 2, 12, () -> variant--));
			hits.add(new Hit(lx + lw / 2, ly - 2, lw / 2 + 2, 12, () -> variant++));
		}
		return hovered;
	}

	private void count(GuiGraphicsExtractor g, int n, int x, int y) {
		String c = n >= 1000 ? (n / 1000) + "k" : String.valueOf(n);
		g.text(minecraft.font, c, x + 17 - minecraft.font.width(c), y + 9, 0xFFFFFFFF, true);
	}

	/** "− 16 +" with quick presets next to it when there's room. */
	private void amountControl(GuiGraphicsExtractor g, int x, int y, int aw, int mx, int my) {
		if (aw < 60) return;
		String n = String.valueOf(amount);
		int nw = Math.max(28, Ui.BOLD.width(n) + 8);
		small(g, "−", x, y, 14, false, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? -10 : -1));
		g.fill(x + 16, y, x + 16 + nw, y + 14, Theme.WINDOW);
		Ui.center(g, Ui.BOLD, n, x + 16, nw, y + 3, Theme.GOLD);
		small(g, "+", x + 18 + nw, y, 14, false, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? 10 : 1));
		amountBox = new int[]{x, y, 34 + nw, 14};
		int px = x + 38 + nw;
		for (int p : PRESETS) {
			String label = "×" + p;
			int pw = Ui.SMALL.width(label) + 8;
			if (px + pw > x + aw) break;
			small(g, label, px, y, pw, amount == p, mx, my, () -> amount = p);
			px += pw + 2;
		}
	}

	private void small(GuiGraphicsExtractor g, String label, int x, int y, int bw, boolean on, int mx, int my, Runnable action) {
		int[] r = {x, y, bw, 14};
		Ui.button(g, Ui.SMALL, r, label, on ? Ui.Kind.PRIMARY : Ui.Kind.NEUTRAL, true, in(r, mx, my));
		hits.add(new Hit(x, y, bw, 14, action));
	}

	/**
	 * Tabs, the ingredient list for the chosen amount and the cost summary. Returns the hovered stack, EMPTY when
	 * the mouse is on a "has a recipe" marker, or null.
	 */
	private ItemStack details(GuiGraphicsExtractor g, Recipes.Recipe r, double buy, int rx, int y, int rw, int bottom, int mx, int my) {
		ItemStack hovered = null;
		String[] tabs = {"Ingredients", "From scratch"};
		int tx = rx;
		for (int i = 0; i < tabs.length; i++) {
			int tw = Ui.SMALL.width(tabs[i]) + 14;
			int which = i;
			small(g, tabs[i], tx, y, tw, tab == i, mx, my, () -> {
				tab = which;
				listScroll = 0;
			});
			tx += tw + 3;
		}

		int crafts = craftsFor(amount, r.makes());
		if (crafts * r.makes() > amount) Ui.right(g, Ui.SMALL, "makes " + Numbers.full(crafts * r.makes()), rx + rw, y + 3, Theme.FAINT);
		y += 19;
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

		int sy = bottom - 32;
		int listBottom = sy - 6;
		listBox = new int[]{rx, y, rw, Math.max(LINE, listBottom - y)};
		listRows = ids.size();
		int maxRows = Math.max(1, (listBottom - y) / LINE);
		listScroll = Math.max(0, Math.min(listScroll, Math.max(0, ids.size() - maxRows)));
		double total = 0;
		boolean missing = false;
		for (int i = 0; i < ids.size(); i++) {
			double each = Recipes.buyPrice(ids.get(i));
			if (Double.isNaN(each)) missing = true;
			else total += each * counts.get(i);
		}
		if (ids.isEmpty()) g.text(font, "Working it out…", rx, y + 4, Theme.MUTED, false);
		boolean scrolls = ids.size() > maxRows;
		int right = rx + rw - (scrolls ? 8 : 0);
		if (scrolls) Ui.scrollbar(g, rx + rw - 3, y, maxRows * LINE, listScroll, ids.size() - maxRows);
		for (int i = (int) listScroll; i < ids.size() && i < (int) listScroll + maxRows; i++) {
			String ing = ids.get(i);
			double n = Math.ceil(counts.get(i));
			boolean over = mx >= rx - 3 && mx < right + 3 && my >= y && my < y + LINE;
			if (over) Theme.panel(g, rx - 3, y, right - rx + 6, LINE, Theme.BUTTON);
			ItemStack is = icon(ing);
			g.item(is, rx, y + 1);
			if (over && mx < rx + 16) hovered = is;
			double each = Recipes.buyPrice(ing);
			String amountText = Numbers.full(n);
			String price = Double.isNaN(each) ? "no price" : Numbers.coins(each * n);
			int nx = right - Math.max(24, Ui.BOLD.width(amountText)), px = nx - 10 - font.width(price);
			Ui.right(g, Ui.BOLD, amountText, right, y + 5, Theme.TEXT);
			g.text(font, price, px, y + 5, Theme.MUTED, false);
			Map<String, Integer> sub = Recipes.cached(ing);
			boolean craftable = sub != null && !sub.isEmpty();
			String label = Ui.fit(font, ItemRepo.displayName(ing), px - (rx + 21) - (craftable ? 16 : 6));
			g.text(font, label, rx + 21, y + 5, Theme.TEXT, false);
			if (craftable) {
				int cx = rx + 21 + font.width(label) + 4;
				g.text(font, "›", cx, y + 5, Theme.ACCENT, false);
				if (hovered == null && mx >= cx - 2 && mx < cx + 8 && over) hovered = ItemStack.EMPTY;
			}
			hits.add(new Hit(rx - 3, y, right - rx + 6, LINE, () -> select(ing)));
			y += LINE;
		}

		// Summary: what it costs vs buying it.
		g.fill(rx, sy - 3, rx + rw, sy - 2, Theme.TRACK);
		String what = amount == 1 ? "" : " for " + Numbers.full(amount);
		Ui.pair(g, (tab == 0 ? "Craft cost" : "Cost from scratch") + what, Numbers.coins(total) + (missing ? "+" : ""), rx, rw, sy + 1, Theme.TEXT);
		if (!Double.isNaN(buy)) Ui.pair(g, "Buying" + what, Numbers.coins(buy * amount), rx, rw, sy + 11, Theme.TEXT);
		if (missing) g.text(font, "Some ingredients have no price", rx, sy + 21, Theme.FAINT, false);
		else if (!Double.isNaN(buy)) {
			double save = buy * amount - total;
			Ui.pair(g, save > 0 ? "Crafting saves" : "Buying saves", Numbers.coins(Math.abs(save)), rx, rw, sy + 21, save > 0 ? Theme.GOOD : Theme.GOLD);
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
