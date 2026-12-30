package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Icon;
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
 * The crafting menu (O, or Tools › Crafting): search every SkyBlock item and see its 3×3 crafting grid (or what
 * the Forge, Kat or a villager needs), what each ingredient costs for however many you want to make, and the
 * cheapest way to make it from scratch. Click any ingredient (in the grid or the list) to open its recipe;
 * right-click, Backspace or the trail at the top goes back.
 * Recipes come from the NotEnoughUpdates repo, prices from the bazaar and auction house.
 */
public final class RecipeBrowserScreen extends Screen {
	private static final int CELL = 18, PAD = 10, GAP = 4;
	/** Height of the search box and of an ingredient's line. */
	private static final int SEARCH = 16, LINE = 18;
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
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Crafting"));
		this.parent = parent;
		this.initialQuery = query == null ? "" : query;
		this.initialItem = itemId == null || itemId.isEmpty() ? null : itemId;
	}

	@Override
	protected void init() {
		if (ItemRepo.count() == 0) ItemRepo.load(); // O works off SkyBlock too
		w = Math.min(width - 16, 600);
		h = Math.min(height - 16, 344);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typed = search == null ? initialQuery : search.getValue();
		search = new SearchClear.Box(font, x0 + PAD, top(), listW(), SEARCH, "Search items");
		search.setValue(typed);
		addRenderableWidget(search);
		if (initialItem != null && selected == null) select(initialItem);
		if (selected == null) setInitialFocus(search);
	}

	private int[] closeRect() { return new int[]{x0 + w - 21, y0 + 5, 16, 16}; }
	private int top() { return y0 + Ui.HEADER + 8; }
	private int bottom() { return y0 + h - PAD; }
	private int cols() { return Math.max(4, Math.min(12, (w / 2 - 40) / CELL)); }
	/** Width of the item grid, with room for its scrollbar. */
	private int listW() { return cols() * CELL + 2 + Ui.SCROLLBAR; }
	private int gridTop() { return top() + SEARCH + 6; }
	private int visibleRows() { return Math.max(1, (bottom() - gridTop()) / CELL); }
	private int rowCount() { return (results.size() + cols() - 1) / cols(); }
	/** The line between the item grid and the recipe. */
	private int divider() { return x0 + PAD + listW() + 6; }

	/** The recipe's side: {x, y, width, height}. */
	private int[] panel() {
		int x = divider() + PAD;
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
		if (selected != null && Ui.in(amountBox, mx, my)) {
			if (v != 0) changeAmount(v > 0 ? step : -step); // a sideways scroll has no v
			return true;
		}
		if (selected != null && Ui.in(listBox, mx, my)) {
			listScroll = Math.max(0, Math.min(Math.max(0, listRows - listBox[3] / LINE), listScroll - v));
			return true;
		}
		scroll = Math.max(0, Math.min(Math.max(0, rowCount() - visibleRows()), scroll - Math.signum(v) * (minecraft.hasShiftDown() ? 8 : 2)));
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (search.clearClicked(event)) {
			setFocused(search);
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) return true;
		double mx = event.x(), my = event.y();
		if (event.button() == Keys.MOUSE_BUTTON_RIGHT && Ui.in(panel(), mx, my)) {
			back();
			return true;
		}
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		if (Ui.in(closeRect(), mx, my)) {
			onClose();
			return true;
		}
		for (Hit hit : List.copyOf(hits)) {
			if (hit.contains(mx, my)) {
				hit.action().run();
				return true;
			}
		}
		int at = itemAt(mx, my);
		if (at >= 0) {
			select(results.get(at));
			search.setFocused(false);
			setFocused(null);
			return true;
		}
		return false;
	}

	/** Which of the results is under the mouse, or -1. */
	private int itemAt(double mx, double my) {
		if (!Ui.in(new int[]{x0 + PAD, gridTop(), cols() * CELL, visibleRows() * CELL}, mx, my)) return -1;
		int i = ((int) scroll + (int) (my - gridTop()) / CELL) * cols() + (int) (mx - x0 - PAD) / CELL;
		return i < results.size() ? i : -1;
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
		int titleEnd = Ui.header(g, "Crafting", x0 + PAD, y0);
		Ui.button(g, closeRect(), Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(closeRect(), mx, my));
		if (selected != null) trail(g, titleEnd + 8, y0 + 9, closeRect()[0] - 8 - titleEnd - 8, mx, my);
		g.fill(divider(), y0 + Ui.HEADER, divider() + 1, y0 + h - 1, Theme.LINE);

		// Left: every item matching the search.
		int lx = x0 + PAD, cols = cols(), rows = visibleRows();
		scroll = Math.max(0, Math.min(Math.max(0, rowCount() - rows), scroll));
		int first = (int) scroll * cols, over = itemAt(mx, my);
		for (int i = first; i < Math.min(results.size(), first + rows * cols); i++) {
			int x = lx + 1 + ((i - first) % cols) * CELL, y = gridTop() + 1 + ((i - first) / cols) * CELL;
			boolean on = results.get(i).equals(selected);
			if (on || i == over) g.fill(x - 1, y - 1, x + 17, y + 17, on ? Theme.ROW_HOVER : Theme.ROW);
			if (on) Theme.outline(g, x - 1, y - 1, 18, 18, Theme.ACCENT);
			ItemStack s = icon(results.get(i));
			g.item(s, x, y);
			if (i == over) hovered = s;
		}
		if (results.isEmpty()) Ui.text(g, ItemRepo.count() == 0 ? "Loading items…" : "No items match.", lx + 1, gridTop() + 4, Theme.MUTED);
		Ui.scrollbar(g, lx + listW() - Ui.SCROLLBAR, gridTop(), rows * CELL, scroll, Math.max(0, rowCount() - rows));

		// Right: the selected item.
		int[] pan = panel();
		int rx = pan[0], rw = pan[2], y = pan[1], end = pan[1] + pan[3];
		amountBox = new int[]{0, 0, 0, 0};
		listBox = new int[]{0, 0, 0, 0};
		if (selected == null) {
			hovered = emptyState(g, rx, y, rw, end, mx, my, hovered);
		} else {
			List<Recipes.Recipe> rs = recipes();
			boolean craftable = rs != null && !rs.isEmpty();
			double buy = Recipes.buyPrice(selected);
			if (craftable) variant = Math.floorMod(variant, rs.size());
			Recipes.Recipe shown = craftable ? rs.get(variant) : null;

			// what it is and what it costs
			ItemStack out = icon(selected);
			g.item(out, rx, y + 1);
			if (Ui.in(new int[]{rx, y + 1, 16, 16}, mx, my)) hovered = out;
			ItemRepo.Info info = ItemRepo.get(selected);
			int rarity = com.sbrat.util.SkyblockItems.rarityColor(info == null ? "COMMON" : info.tier());
			Ui.text(g, Ui.fit(ItemRepo.displayName(selected), rw - 22), rx + 22, y, rarity < 0 ? Theme.TEXT : 0xFF000000 | rarity);
			String about = Double.isNaN(buy) ? "Not for sale" : Numbers.coins(buy) + " to buy";
			if (shown != null && shown.kind() != Recipes.Kind.CRAFT) {
				about += ", " + shown.kind().label + (shown.seconds() > 0 ? " takes " + Numbers.duration(shown.seconds() * 1000) : "");
			}
			Ui.text(g, Ui.fit(about, rw - 22), rx + 22, y + 11, Theme.MUTED);
			y += 26;
			if (craftable) {
				var gridHover = grid(g, shown, rx + 1, y + 1, out, mx, my, rs.size());
				if (gridHover != null) hovered = gridHover;
				amountControl(g, rx + 126, y, rw - 126, mx, my);
				y += 3 * CELL + 8;
				var listHover = details(g, shown, buy, rx, y, rw, end - 24, mx, my);
				if (listHover != null) {
					if (listHover.isEmpty()) textTip = List.of(Component.literal("Has its own recipe: click to open it").getVisualOrderText());
					else hovered = listHover;
				}
			} else {
				Ui.text(g, rs != null ? "No recipe for this item."
						: Recipes.failed(selected) ? "Couldn't load the recipe. Trying again in a minute." : "Loading recipe…", rx, y, Theme.MUTED);
				if (rs != null && info != null && info.npcSellPrice() > 0) Ui.text(g, "An NPC pays " + Numbers.coins(info.npcSellPrice()) + " for it.", rx, y + 12, Theme.MUTED);
			}
			bottomButtons(g, rx, end - 16, rw, shown != null && shown.kind() == Recipes.Kind.CRAFT, mx, my);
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
		wide(g, new int[]{x, y, cw, 16}, "Craft it", Ui.Kind.PRIMARY, onSkyblock && craftable, mx, my, () -> command("viewrecipe " + id));
		wide(g, new int[]{x + cw + GAP, y, cw, 16}, bazaar ? "Buy on bazaar" : "Find on AH", Ui.Kind.NEUTRAL, onSkyblock, mx, my,
				() -> command((bazaar ? "bz " : "ahs ") + name));
		wide(g, new int[]{x + (cw + GAP) * 2, y, bw - (cw + GAP) * 2, 16}, "Wiki", Ui.Kind.NEUTRAL, true, mx, my,
				() -> ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(ItemHotkeys.wikiSearchUrl(name))));
	}

	private void wide(GuiGraphicsExtractor g, int[] r, String label, Ui.Kind kind, boolean enabled, int mx, int my, Runnable action) {
		Ui.button(g, r, label, kind, enabled, enabled && Ui.in(r, mx, my));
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
		Ui.text(g, "Pick an item on the left, or type and press Enter.", x0, y, Theme.TEXT);
		y += 17;
		if (!RECENT.isEmpty()) {
			Ui.text(g, "Recently viewed", x0, y, Theme.MUTED);
			y += 13;
			int x = x0 + 1;
			for (String id : List.copyOf(RECENT)) {
				if (x + 18 > x0 + rw) break;
				boolean over = mx >= x && mx < x + 17 && my >= y && my < y + 17;
				Ui.slot(g, x, y);
				ItemStack s = icon(id);
				Ui.item(g, s, x, y);
				if (over) {
					Ui.slotHover(g, x, y);
					hovered = s;
				}
				hits.add(new Hit(x, y, 17, 17, () -> select(id)));
				x += 18;
			}
			y += 25;
		}
		String[] tips = {
				Keybinds.hint(Keybinds.craftingMenu, "%s opens this anywhere. In an inventory, %s over an item opens its recipe."),
				"Click an ingredient to open its recipe. Right-click or Backspace goes back.",
				"Scroll over the amount, or press ↑ and ↓, to plan a bigger craft (Shift for 10 at a time).",
				"\"From scratch\" crafts each part yourself when that's cheaper than buying it. Tab switches to it."};
		for (String t : tips) {
			if (t.isEmpty()) continue; // its key is unbound
			for (String line : Ui.wrap(t, rw, 4)) {
				if (y + 9 > end) return hovered;
				Ui.text(g, line, x0, y, Theme.MUTED);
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
			int need = font.width(Ui.fit(ItemRepo.displayName(steps.get(start)), 80)) + font.width(" › ");
			if (used + need > maxW) break;
			used += need;
			start--;
		}
		for (int i = start + 1; i < steps.size(); i++) {
			String id = steps.get(i);
			String label = Ui.fit(ItemRepo.displayName(id), 80);
			boolean last = i == steps.size() - 1;
			if (x + font.width(label) > end) break;
			boolean over = !last && mx >= x && mx < x + font.width(label) && my >= y - 1 && my < y + 10;
			Ui.text(g, label, x, y, last ? Theme.TEXT : over ? Theme.ACCENT : Theme.MUTED);
			if (!last) hits.add(new Hit(x, y - 1, font.width(label), 11, () -> backTo(id)));
			x += font.width(label);
			if (!last) {
				Ui.text(g, " › ", x, y, Theme.FAINT);
				x += font.width(" › ");
			}
		}
	}

	/** The 3×3 grid, the arrow and the result. Returns the hovered stack, if any. */
	private ItemStack grid(GuiGraphicsExtractor g, Recipes.Recipe r, int x, int y, ItemStack out, int mx, int my, int variants) {
		ItemStack hovered = null;
		for (int i = 0; i < 9; i++) {
			int sx = x + (i % 3) * CELL, sy = y + (i / 3) * CELL;
			Ui.slot(g, sx, sy);
			Recipes.Slot slot = r.grid().get(i);
			if (slot == null) continue;
			boolean over = mx >= sx && mx < sx + 17 && my >= sy && my < sy + 17;
			ItemStack s = icon(slot.id());
			Ui.item(g, s, sx, sy);
			if (slot.count() > 1) count(g, slot.count(), sx, sy);
			if (over) {
				Ui.slotHover(g, sx, sy);
				hovered = s;
			}
			String id = slot.id();
			hits.add(new Hit(sx, sy, 17, 17, () -> select(id)));
		}
		int ax = x + 3 * CELL + 4, ox = ax + 20, oy = y + CELL;
		Icon.ARROW.middle(g, ax - 1, oy - 1, 16, CELL, Theme.MUTED);
		Ui.slot(g, ox, oy);
		Ui.item(g, out, ox, oy);
		if (r.makes() > 1) count(g, r.makes(), ox, oy);
		if (Ui.in(new int[]{ox, oy, 17, 17}, mx, my)) {
			Ui.slotHover(g, ox, oy);
			hovered = out;
		}
		if (variants > 1) {
			// this item has more than one recipe
			String label = (variant + 1) + "/" + variants;
			int lw = font.width(label) + 24, lx = (ax + ox + 16 - lw) / 2 + 1, ly = y + 3 * CELL - 12;
			small(g, Icon.LEFT, lx, ly, 11, mx, my, () -> variant--);
			Ui.middle(g, label, lx, ly, lw, 11, Theme.MUTED);
			small(g, Icon.RIGHT, lx + lw - 11, ly, 11, mx, my, () -> variant++);
		}
		return hovered;
	}

	private void count(GuiGraphicsExtractor g, int n, int x, int y) {
		Ui.amount(g, n >= 1000 ? n / 1000 + "k" : String.valueOf(n), x, y);
	}

	/** How many to make: "− 16 +", with quick presets under it. */
	private void amountControl(GuiGraphicsExtractor g, int x, int y, int aw, int mx, int my) {
		if (aw < 60) return;
		String n = String.valueOf(amount);
		int nw = Math.max(32, font.width(n) + 8);
		Ui.text(g, "Make", x, y + 1, Theme.MUTED);
		y += 13;
		small(g, Icon.MINUS, x, y, 14, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? -10 : -1));
		Ui.field(g, x + 16, y, nw, 14, false);
		Ui.middle(g, n, x + 16, y, nw, 14, Theme.TEXT);
		small(g, Icon.PLUS, x + 18 + nw, y, 14, mx, my, () -> changeAmount(minecraft.hasShiftDown() ? 10 : 1));
		amountBox = new int[]{x, y, 32 + nw, 14};
		int px = x;
		y += 18;
		for (int p : PRESETS) {
			String label = String.valueOf(p);
			int pw = font.width(label) + 10;
			if (px + pw > x + aw) break;
			int[] b = {px, y, pw, 14};
			Ui.button(g, b, label, Ui.Kind.NEUTRAL, true, Ui.in(b, mx, my));
			hits.add(new Hit(px, y, pw, 14, () -> amount = p));
			px += pw + 2;
		}
	}

	/** A small square button with an icon. */
	private void small(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, int mx, int my, Runnable action) {
		int[] r = {x, y, size, size};
		Ui.button(g, r, icon, size < 14 ? Ui.Kind.PLAIN : Ui.Kind.NEUTRAL, true, Ui.in(r, mx, my));
		hits.add(new Hit(x, y, size, size, action));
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
			int which = i;
			int[] b = {tx, y, font.width(tabs[i]) + 12, 14};
			Ui.tab(g, b, tabs[i], tab == i, Ui.in(b, mx, my));
			hits.add(new Hit(tx, y, b[2], 14, () -> {
				tab = which;
				listScroll = 0;
			}));
			tx += b[2] + 3;
		}

		int crafts = craftsFor(amount, r.makes());
		if (crafts * r.makes() > amount) Ui.right(g, "makes " + Numbers.full(crafts * r.makes()), rx + rw, y + 3, Theme.FAINT);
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
		if (ids.isEmpty()) Ui.text(g, "Working it out…", rx, y + 4, Theme.MUTED);
		boolean scrolls = ids.size() > maxRows;
		int right = rx + rw - (scrolls ? 8 : 0);
		if (scrolls) Ui.scrollbar(g, rx + rw - 3, y, maxRows * LINE, listScroll, ids.size() - maxRows);
		for (int i = (int) listScroll; i < ids.size() && i < (int) listScroll + maxRows; i++) {
			String ing = ids.get(i);
			double n = Math.ceil(counts.get(i));
			boolean over = mx >= rx - 3 && mx < right + 3 && my >= y && my < y + LINE;
			if (over) Theme.panel(g, rx - 3, y, right - rx + 6, LINE, Theme.ROW);
			ItemStack is = icon(ing);
			g.item(is, rx, y + 1);
			if (over && mx < rx + 16) hovered = is;
			double each = Recipes.buyPrice(ing);
			String amountText = Numbers.full(n);
			String price = Double.isNaN(each) ? "no price" : Numbers.coins(each * n);
			int nx = right - Math.max(24, font.width(amountText)), px = nx - 10 - font.width(price);
			Ui.right(g, amountText, right, y + 5, Theme.TEXT);
			Ui.text(g, price, px, y + 5, Theme.MUTED);
			Map<String, Integer> sub = Recipes.cached(ing);
			boolean craftable = sub != null && !sub.isEmpty();
			String label = Ui.fit(ItemRepo.displayName(ing), px - (rx + 21) - (craftable ? 16 : 6));
			Ui.text(g, label, rx + 21, y + 5, Theme.TEXT);
			if (craftable) {
				int cx = rx + 21 + font.width(label) + 4;
				Ui.text(g, "›", cx, y + 5, Theme.ACCENT);
				if (hovered == null && mx >= cx - 2 && mx < cx + 8 && over) hovered = ItemStack.EMPTY;
			}
			hits.add(new Hit(rx - 3, y, right - rx + 6, LINE, () -> select(ing)));
			y += LINE;
		}

		// Summary: what it costs vs buying it.
		g.fill(rx, sy - 3, rx + rw, sy - 2, Theme.LINE);
		String what = amount == 1 ? "" : " for " + Numbers.full(amount);
		Ui.pair(g, (tab == 0 ? "Craft cost" : "Cost from scratch") + what, Numbers.coins(total) + (missing ? "+" : ""), rx, rw, sy + 1, Theme.TEXT);
		if (!Double.isNaN(buy)) Ui.pair(g, "Buying" + what, Numbers.coins(buy * amount), rx, rw, sy + 11, Theme.TEXT);
		if (missing) Ui.text(g, "Some ingredients have no price", rx, sy + 21, Theme.FAINT);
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
