package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.SearchClear;
import com.sbrat.core.Shapes;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.data.ItemValue;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every backpack and ender chest page you've opened (remembered per profile) on one screen, with a search
 * box that dims everything that doesn't match, and what it's all worth. Read-only: open the page in game to move items.
 */
public final class StorageOverlayScreen extends Screen {
	private static final int CELL = 18, COLS = 9, PAD = 12, INNER = 7, GAP = 4, HEADER = 32, TITLE = 17, SUMMARY = 58;
	private static final int PAGE_W = COLS * CELL - 1 + INNER * 2;

	/** One stack somewhere in your storage and what it's worth. */
	private record Worth(ItemStack stack, double value) {}

	private final Screen parent;
	private SearchClear.Box search;
	private double scroll;
	private int contentHeight;
	private int x0, y0, w, h, perRow;
	/** What everything is worth, worked out when the screen opens and every few seconds after (prices load late). */
	private List<Worth> worth = List.of();
	private double total;
	private int stored;
	private long worthAt;

	public StorageOverlayScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Storage"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		perRow = Math.max(1, Math.min(3, (width - 16 - PAD * 2 - 7 + GAP) / (PAGE_W + GAP)));
		w = perRow * (PAGE_W + GAP) - GAP + PAD * 2 + 7;
		h = fitting();
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typed = search == null ? "" : search.getValue();
		int sw = Math.min(130, w / 3);
		search = new SearchClear.Box(font, x0 + w - PAD - 20 - sw, y0 + 8, sw, 16, "Search items");
		search.setValue(typed);
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	private int[] closeRect() { return new int[]{x0 + w - PAD - 16, y0 + 8, 16, 16}; }
	private int top() { return y0 + HEADER; }
	private int bottom() { return y0 + h - PAD; }

	/** As high as everything in it, or as the screen when that's less. */
	private int fitting() {
		int need = HEADER + SUMMARY + PAD, row = 0, col = 0;
		for (List<ItemStack> items : StoragePreview.pages().values()) {
			row = Math.max(row, pageH(items));
			if (++col < perRow) continue;
			need += GAP + row;
			row = col = 0;
		}
		if (row > 0) need += GAP + row;
		return Math.min(height - 16, Math.max(180, need));
	}

	private static int pageH(List<ItemStack> items) {
		return TITLE + (int) Math.ceil(items.size() / (double) COLS) * CELL - 1 + INNER;
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - (bottom() - top()));
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (search.clearClicked(event)) {
			setFocused(search);
			return true;
		}
		if (event.button() == Keys.MOUSE_BUTTON_LEFT && Ui.in(closeRect(), event.x(), event.y())) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - dy * 24));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == Keys.KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** Whether an item matches the search (name or lore). Public for the self-test. */
	public static boolean matches(ItemStack s, String query) {
		if (query.isBlank()) return true;
		String q = query.toLowerCase(Locale.ROOT).trim();
		if (SkyblockItems.name(s).toLowerCase(Locale.ROOT).contains(q)) return true;
		for (String l : SkyblockItems.lore(s)) if (l.toLowerCase(Locale.ROOT).contains(q)) return true;
		return false;
	}

	private void addUp(Map<String, List<ItemStack>> pages) {
		long now = System.currentTimeMillis();
		if (now - worthAt < 5000) return;
		worthAt = now;
		List<Worth> all = new ArrayList<>();
		total = 0;
		stored = 0;
		for (List<ItemStack> items : pages.values()) {
			for (ItemStack s : items) {
				if (s.isEmpty()) continue;
				String id = SkyblockItems.priceId(s);
				if (id.isEmpty()) continue;
				stored += s.getCount();
				double each = Prices.value(id);
				if (Double.isNaN(each) || each <= 0) continue;
				double value = each * s.getCount();
				if (!SkyblockItems.uuid(s).isEmpty()) value += ItemValue.estimate(SkyblockItems.customData(s), id).extras();
				total += value;
				all.add(new Worth(s, value));
			}
		}
		all.sort((a, b) -> Double.compare(b.value(), a.value()));
		worth = List.copyOf(all.subList(0, Math.min(4, all.size())));
	}

	/** Pages whose slots are only decoration (glass panes with no SkyBlock ID) count as empty. */
	private static boolean real(ItemStack s) {
		return !s.isEmpty() && !SkyblockItems.skyblockId(s).isEmpty();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		if (fitting() != h) rebuildWidgets();
		Map<String, List<ItemStack>> pages = StoragePreview.pages();
		addUp(pages);
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		String q = search.getValue();
		Theme.window(g, x0, y0, w, h);
		Ui.header(g, "Storage", x0 + PAD, y0, w / 2);
		Ui.button(g, closeRect(), "✕", Ui.Kind.PLAIN, true, Ui.in(closeRect(), mx, my));
		ItemStack hovered = ItemStack.EMPTY;
		if (pages.isEmpty()) {
			Ui.empty(g, com.sbrat.core.Icon.CHEST, "Nothing here yet", "Open your backpacks and ender chest pages once.", x0 + PAD, top(), w - PAD * 2, bottom() - top());
			super.extractRenderState(g, mx, my, delta);
			return;
		}
		boolean inside = my >= top() && my < bottom();
		int start = top() - (int) scroll, col = 0, rowY = start, rowH = 0;
		g.enableScissor(x0, top(), x0 + w, bottom());
		// everything together first: what it's worth, and what's worth the most
		int half = perRow == 1 ? PAGE_W : (w - PAD * 2 - 7 - GAP) / 2;
		int px0 = x0 + PAD, sumH = SUMMARY;
		Ui.tile(g, px0, rowY, half, sumH);
		g.text(Ui.BOLD, "Total value", px0 + 9, rowY + 8, Theme.TEXT, false);
		Ui.title(g, total > 0 ? Numbers.coins(total) : "…", px0 + 9, rowY + 22, Theme.GOLD);
		g.text(font, Numbers.full(stored) + " items on " + pages.size() + (pages.size() == 1 ? " page" : " pages"), px0 + 9, rowY + 41, Theme.MUTED, false);
		if (perRow > 1) {
			int bx = px0 + half + GAP;
			Ui.tile(g, bx, rowY, w - PAD * 2 - 7 - half - GAP, sumH);
			g.text(Ui.BOLD, "Worth the most", bx + 9, rowY + 8, Theme.TEXT, false);
			int bw = w - PAD * 2 - 7 - half - GAP - 18, across = bw < 220 ? 1 : 2, cw = (bw - 12 * (across - 1)) / across;
			for (int i = 0; i < Math.min(worth.size(), across * 2); i++) {
				Worth it = worth.get(i);
				int ix = bx + 9 + (i % across) * (cw + 12), iy = rowY + 20 + (i / across) * 18;
				g.item(it.stack(), ix, iy);
				String value = Numbers.coins(it.value());
				Ui.right(g, Ui.BOLD, value, ix + cw, iy + 4, Theme.GOLD);
				g.text(font, Ui.fit(font, SkyblockItems.name(it.stack()), cw - 24 - Ui.BOLD.width(value)), ix + 20, iy + 4, Theme.TEXT, false);
				if (inside && mx >= ix && mx < ix + cw && my >= iy && my < iy + 17) hovered = it.stack();
			}
		}
		rowY += sumH + GAP;
		for (Map.Entry<String, List<ItemStack>> e : pages.entrySet()) {
			List<ItemStack> items = e.getValue();
			int ph = pageH(items);
			int px = px0 + col * (PAGE_W + GAP);
			if (rowY + ph >= top() && rowY <= bottom()) {
				Ui.tile(g, px, rowY, PAGE_W, ph);
				String label = e.getKey().startsWith("ec") ? "Ender Chest " + e.getKey().substring(2) : "Backpack " + e.getKey().substring(2);
				g.text(Ui.BOLD, label, px + INNER, rowY + 5, Theme.TEXT, false);
				Ui.right(g, font, items.stream().filter(StorageOverlayScreen::real).count() + " / " + items.size(), px + PAGE_W - INNER, rowY + 5, Theme.MUTED);
				for (int i = 0; i < items.size(); i++) {
					ItemStack s = items.get(i);
					int sx = px + INNER + (i % COLS) * CELL, sy = rowY + TITLE + (i / COLS) * CELL;
					boolean over = inside && mx >= sx && mx < sx + CELL && my >= sy && my < sy + CELL && !s.isEmpty();
					boolean match = !s.isEmpty() && matches(s, q);
					Ui.slot(g, sx, sy);
					if (match && !q.isBlank()) Shapes.slot(g, sx, sy, Theme.mix(Theme.WINDOW, Theme.ACCENT, 0.55f));
					if (over) Shapes.slot(g, sx, sy, Theme.ACCENT);
					if (s.isEmpty()) continue;
					Ui.item(g, s, sx, sy);
					if (!match) g.fill(sx, sy, sx + 17, sy + 17, Theme.withAlpha(Theme.WINDOW, 0xC8));
					if (over) hovered = s;
				}
			}
			rowH = Math.max(rowH, ph);
			if (++col >= perRow) {
				col = 0;
				rowY += rowH + GAP;
				rowH = 0;
			}
		}
		contentHeight = rowY + rowH - start;
		g.disableScissor();
		Ui.scrollbar(g, x0 + w - PAD - 3, top(), bottom() - top(), scroll, maxScroll());
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
	}
}
