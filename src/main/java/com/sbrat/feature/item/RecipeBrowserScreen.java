package com.sbrat.feature.item;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.core.Theme;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Recipes;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.Numbers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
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
 * /sbr recipes: search every SkyBlock item, see its crafting recipe with what each ingredient costs, and click an
 * ingredient to look at its recipe in turn (right-click or Backspace goes back). Recipes come from the
 * NotEnoughUpdates repo, prices from the bazaar and auction house.
 */
public final class RecipeBrowserScreen extends Screen {
	private static final int CELL = 18, TOP = 28;
	private final Screen parent;
	private final String initialQuery;
	private EditBox search;
	private String lastQuery;
	private List<String> results = List.of();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private final ArrayDeque<String> history = new ArrayDeque<>();
	private String selected;
	private double scroll;
	private final List<int[]> ingredientRows = new ArrayList<>(); // {y, index}
	private List<String> ingredientIds = List.of();

	public RecipeBrowserScreen(Screen parent, String query) {
		super(Component.literal("Recipes"));
		this.parent = parent;
		this.initialQuery = query == null ? "" : query;
	}

	@Override
	protected void init() {
		search = new com.sbrat.core.SearchClear.Box(font, 10, 8, leftWidth(), 14, Component.literal("Search"));
		search.setHint(Component.literal("Search items…"));
		search.setValue(initialQuery);
		addRenderableWidget(search);
		setInitialFocus(search);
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

	private ItemStack icon(String id) {
		return icons.computeIfAbsent(id, LegacyItems::icon);
	}

	private void select(String id) {
		if (id == null || id.equals(selected)) return;
		if (selected != null) history.push(selected);
		selected = id;
		Recipes.get(id); // start fetching
	}

	private void back() {
		selected = history.isEmpty() ? null : history.pop();
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		int rows = (results.size() + cols() - 1) / cols();
		int visible = Math.max(1, (height - TOP - 12) / CELL);
		scroll = Math.max(0, Math.min(Math.max(0, rows - visible), scroll - v * 2));
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		double mx = event.x(), my = event.y();
		int lw = leftWidth();
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && mx > lw + 20) {
			back();
			return true;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
		if (mx >= 14 && mx < 14 + cols() * CELL && my >= TOP + 4) {
			int col = (int) ((mx - 14) / CELL), row = (int) ((my - TOP - 4) / CELL) + (int) scroll;
			int i = row * cols() + col;
			if (col < cols() && i >= 0 && i < results.size()) {
				select(results.get(i));
				return true;
			}
		}
		for (int[] r : ingredientRows) {
			if (mx > lw + 20 && my >= r[0] && my < r[0] + 18 && r[1] < ingredientIds.size()) {
				select(ingredientIds.get(r[1]));
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
			onClose();
			return true;
		}
		if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE && (search == null || !search.isFocused())) {
			back();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		g.fill(0, 0, width, height, 0xC0080810);
		String q = search == null ? "" : search.getValue();
		if (!q.equals(lastQuery) || (results.isEmpty() && ItemRepo.count() > 0)) {
			lastQuery = q;
			results = search(ItemRepo.all(), q);
			scroll = 0;
		}
		int lw = leftWidth(), cols = cols();
		ItemStack hovered = ItemStack.EMPTY;

		// Left: every item matching the search.
		Theme.panel(g, 10, TOP, lw, height - TOP - 8, 0xF0141420);
		int visibleRows = Math.max(1, (height - TOP - 12) / CELL);
		int first = (int) scroll * cols;
		for (int i = first; i < Math.min(results.size(), first + visibleRows * cols); i++) {
			int x = 14 + ((i - first) % cols) * CELL, y = TOP + 4 + ((i - first) / cols) * CELL;
			String id = results.get(i);
			if (id.equals(selected)) g.fill(x - 1, y - 1, x + 17, y + 17, Theme.withAlpha(Theme.ACCENT, 0x80));
			ItemStack s = icon(id);
			g.item(s, x, y);
			if (mx >= x && mx < x + 16 && my >= y && my < y + 16) hovered = s;
		}
		if (results.isEmpty()) g.text(font, ItemRepo.count() == 0 ? "Loading items…" : "No items match.", 16, TOP + 8, Theme.MUTED, false);

		// Right: the selected item's recipe and prices.
		int rx = lw + 20, rw = width - rx - 10;
		Theme.panel(g, rx, TOP, rw, height - TOP - 8, 0xF0141420);
		ingredientRows.clear();
		if (selected == null) {
			g.text(font, "Pick an item on the left to see its recipe.", rx + 8, TOP + 10, Theme.MUTED, false);
		} else {
			ItemStack s = icon(selected);
			g.item(s, rx + 8, TOP + 8);
			if (mx >= rx + 8 && mx < rx + 24 && my >= TOP + 8 && my < TOP + 24) hovered = s;
			g.text(font, ItemRepo.displayName(selected), rx + 30, TOP + 9, Theme.TEXT, false);
			double buy = Recipes.buyPrice(selected);
			g.text(font, "Buy: " + (Double.isNaN(buy) ? "not for sale" : Numbers.coins(buy)), rx + 30, TOP + 20, Theme.MUTED, false);
			int y = TOP + 36;
			Map<String, Integer> recipe = Recipes.get(selected);
			if (recipe == null) {
				g.text(font, "Loading recipe…", rx + 8, y, Theme.MUTED, false);
				ingredientIds = List.of();
			} else if (recipe.isEmpty()) {
				g.text(font, "No crafting recipe.", rx + 8, y, Theme.MUTED, false);
				ingredientIds = List.of();
			} else {
				g.text(font, "Ingredients (click one to see its recipe)", rx + 8, y, Theme.ACCENT, false);
				y += 12;
				ingredientIds = new ArrayList<>(recipe.keySet());
				for (int i = 0; i < ingredientIds.size(); i++) {
					String ing = ingredientIds.get(i);
					int n = recipe.get(ing);
					boolean over = mx >= rx && mx < rx + rw && my >= y && my < y + 18;
					if (over) g.fill(rx + 4, y - 1, rx + rw - 4, y + 17, 0x20FFFFFF);
					ItemStack is = icon(ing);
					g.item(is, rx + 8, y);
					if (mx >= rx + 8 && mx < rx + 24 && my >= y && my < y + 16) hovered = is;
					g.text(font, n + "× " + ItemRepo.displayName(ing), rx + 28, y + 4, Theme.TEXT, false);
					double each = Recipes.buyPrice(ing);
					String price = Double.isNaN(each) ? "?" : Numbers.coins(each * n);
					g.text(font, price, rx + rw - 8 - font.width(price), y + 4, 0xFFFFAA00, false);
					ingredientRows.add(new int[]{y, i});
					y += 18;
				}
				double[] cost = Recipes.cost(recipe);
				y += 4;
				g.text(font, "Craft cost: " + Numbers.coins(cost[0]) + (cost[1] > 0 ? "+" : ""), rx + 8, y, 0xFFFFAA00, false);
				if (!Double.isNaN(buy) && cost[1] == 0) {
					y += 11;
					boolean craft = cost[0] < buy;
					g.text(font, (craft ? "Crafting saves " : "Buying saves ") + Numbers.coins(Math.abs(buy - cost[0])),
							rx + 8, y, craft ? 0xFF55FF55 : 0xFFFFFF55, false);
				}
			}
			ItemRepo.Info info = ItemRepo.get(selected);
			if (info != null && info.npcSellPrice() > 0) {
				g.text(font, "NPC pays " + Numbers.coins(info.npcSellPrice()), rx + 8, height - 32, Theme.MUTED, false);
			}
			g.text(font, history.isEmpty() ? "" : "Right-click or Backspace: back", rx + 8, height - 21, Theme.MUTED, false);
		}
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
	}
}
