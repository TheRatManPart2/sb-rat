package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.Icon;
import com.sbrat.core.SearchClear;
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
	private static final int CELL = 18, COLS = 9, PAD = 6, GAP = 6, TITLE = 17;
	private static final int PAGE_W = COLS * CELL + PAD * 2;
	/** Height of the line with the most valuable items. */
	private static final int BEST = 26;

	/** One stack somewhere in your storage and what it's worth. */
	private record Worth(ItemStack stack, double value) {}

	private final Screen parent;
	private SearchClear.Box search;
	private double scroll;
	private int contentHeight;
	private int x0, w, perRow;
	/** What everything is worth, worked out when the screen opens and every few seconds after (prices load late). */
	private List<Worth> worth = List.of();
	private double total;
	private int stored;
	private long worthAt;

	public StorageOverlayScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Storage"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		perRow = Math.max(1, (width - 20 + GAP) / (PAGE_W + GAP));
		w = perRow * (PAGE_W + GAP) - GAP;
		x0 = (width - w) / 2;
		String typed = search == null ? "" : search.getValue();
		int sw = Math.min(150, width / 3);
		search = new SearchClear.Box(font, closeRect()[0] - 6 - sw, 5, sw, 16, "Search storage");
		search.setValue(typed);
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	private int[] closeRect() { return new int[]{width - 21, 5, 16, 16}; }
	private int top() { return Ui.HEADER; }

	private static int pageH(List<ItemStack> items) {
		return TITLE + (int) Math.ceil(items.size() / (double) COLS) * CELL + PAD;
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - (height - top()));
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
		Map<String, List<ItemStack>> pages = StoragePreview.pages();
		addUp(pages);
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		String q = search.getValue();
		g.fill(0, 0, width, height, 0xB0000000);
		ItemStack hovered = ItemStack.EMPTY;
		boolean inside = my >= top();
		int start = top() + GAP - (int) scroll, col = 0, rowY = start, rowH = 0;
		g.enableScissor(0, top(), width, height);
		if (pages.isEmpty()) {
			Theme.sheet(g, x0, rowY, w, 40);
			Ui.empty(g, "Nothing here yet", "Open your backpacks and ender chest pages once and they show up here.", x0 + 10, rowY + 10, w - 20);
		} else if (!worth.isEmpty()) {
			// the most valuable items, as many as fit on one line
			Theme.sheet(g, x0, rowY, w, BEST);
			String label = "Worth the most";
			Ui.left(g, label, x0 + 9, rowY, BEST, Theme.MUTED);
			// one after the other, as many as fit; the last one's name can be cut short
			int ix = x0 + 9 + font.width(label) + 14, end = x0 + w - 9;
			for (Worth it : worth) {
				String value = Numbers.coins(it.value()), name = SkyblockItems.name(it.stack());
				int room = end - ix - 25 - font.width(value);
				if (room < 50) break;
				name = Ui.fit(name, room);
				g.item(it.stack(), ix, rowY + 5);
				Ui.left(g, name, ix + 20, rowY, BEST, Theme.TEXT);
				int next = ix + 25 + font.width(name) + font.width(value);
				Ui.left(g, value, next - font.width(value), rowY, BEST, Theme.GOLD);
				if (inside && mx >= ix && mx < next && my >= rowY && my < rowY + BEST) hovered = it.stack();
				ix = next + 18;
			}
			rowY += BEST + GAP;
		}
		for (Map.Entry<String, List<ItemStack>> e : pages.entrySet()) {
			List<ItemStack> items = e.getValue();
			int ph = pageH(items), px = x0 + col * (PAGE_W + GAP);
			if (rowY + ph >= top() && rowY <= height) {
				Theme.sheet(g, px, rowY, PAGE_W, ph);
				String label = e.getKey().startsWith("ec") ? "Ender Chest " + e.getKey().substring(2) : "Backpack " + e.getKey().substring(2);
				Ui.text(g, label, px + PAD, rowY + 6, Theme.TEXT);
				Ui.right(g, items.stream().filter(StorageOverlayScreen::real).count() + " / " + items.size(), px + PAGE_W - PAD, rowY + 6, Theme.FAINT);
				for (int i = 0; i < items.size(); i++) {
					ItemStack s = items.get(i);
					int sx = px + PAD + 1 + (i % COLS) * CELL, sy = rowY + TITLE + 1 + (i / COLS) * CELL;
					Ui.slot(g, sx, sy);
					if (s.isEmpty()) continue;
					Ui.item(g, s, sx, sy);
					if (!matches(s, q)) g.fill(sx, sy, sx + 16, sy + 16, Theme.withAlpha(Theme.SIDE, 0xD0));
					else if (!q.isBlank()) Theme.outline(g, sx - 1, sy - 1, CELL, CELL, Theme.ACCENT);
					if (inside && mx >= sx - 1 && mx < sx + 17 && my >= sy - 1 && my < sy + 17) {
						Ui.slotHover(g, sx, sy);
						hovered = s;
					}
				}
			}
			rowH = Math.max(rowH, ph);
			if (++col >= perRow) {
				col = 0;
				rowY += rowH + GAP;
				rowH = 0;
			}
		}
		contentHeight = rowY + rowH + GAP - start + GAP;
		g.disableScissor();
		Ui.scrollbar(g, width - Ui.SCROLLBAR - 1, top() + 2, height - top() - 4, scroll, maxScroll());

		// the bar along the top
		g.fill(0, 0, width, top() - 1, Theme.SIDE);
		g.fill(0, top() - 1, width, top(), Theme.LINE);
		int titleEnd = Ui.header(g, "Storage", 10, 0);
		if (!pages.isEmpty()) {
			String about = Numbers.full(stored) + " items" + (total > 0 ? " worth " + Numbers.coins(total) : "");
			Ui.text(g, Ui.fit(about, search.getX() - Ui.SEARCH - 8 - titleEnd - 8), titleEnd + 8, 9, Theme.MUTED);
		}
		Ui.button(g, closeRect(), Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(closeRect(), mx, my));
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
	}
}
