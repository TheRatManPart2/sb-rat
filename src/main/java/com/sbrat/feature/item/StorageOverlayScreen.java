package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.core.Theme;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every backpack and ender chest page you've opened (remembered per profile) on one screen, with a search
 * box that dims everything that doesn't match. Read-only: open the page in game to move items.
 */
public final class StorageOverlayScreen extends Screen {
	private static final int CELL = 18, COLS = 9, PAD = 6;
	private final Screen parent;
	private EditBox search;
	private double scroll;
	private int contentHeight;

	public StorageOverlayScreen(Screen parent) {
		super(Component.literal("Storage"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		search = new com.sbrat.core.SearchClear.Box(font, width / 2 - 90, 8, 180, 14, Component.literal("Search"));
		search.setHint(Component.literal("Search storage…"));
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		scroll = Math.max(0, Math.min(Math.max(0, contentHeight - (height - 30)), scroll - v * 24));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == com.mojang.blaze3d.platform.Keys.KEY_ESCAPE) {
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		g.fill(0, 0, width, height, 0xC0080810);
		Map<String, List<ItemStack>> pages = StoragePreview.pages();
		String q = search == null ? "" : search.getValue();
		int pageW = COLS * CELL + PAD * 2;
		int perRow = Math.max(1, (width - 20) / (pageW + 8));
		int x0 = (width - perRow * (pageW + 8) + 8) / 2;
		int top = 30 - (int) scroll;
		g.enableScissor(0, 28, width, height);
		int col = 0, rowY = top, rowH = 0;
		ItemStack hovered = ItemStack.EMPTY;
		if (pages.isEmpty()) {
			g.text(font, "Open your backpacks and ender chest pages once; they'll show up here.", width / 2 - 170, 60, Theme.MUTED, false);
		}
		for (Map.Entry<String, List<ItemStack>> e : pages.entrySet()) {
			List<ItemStack> items = e.getValue();
			int rows = (int) Math.ceil(items.size() / (double) COLS);
			int ph = rows * CELL + PAD * 2 + 12;
			int px = x0 + col * (pageW + 8);
			Theme.panel(g, px, rowY, pageW, ph, 0xF0141420);
			Theme.outline(g, px, rowY, pageW, ph, Theme.withAlpha(Theme.ACCENT, 0x66));
			String label = e.getKey().startsWith("ec") ? "Ender Chest " + e.getKey().substring(2) : "Backpack " + e.getKey().substring(2);
			g.text(font, label, px + PAD, rowY + 4, Theme.TEXT, false);
			for (int i = 0; i < items.size(); i++) {
				ItemStack s = items.get(i);
				int sx = px + PAD + (i % COLS) * CELL, sy = rowY + 14 + (i / COLS) * CELL;
				g.fill(sx, sy, sx + 16, sy + 16, 0x30FFFFFF);
				if (s.isEmpty()) continue;
				g.item(s, sx, sy);
				g.itemDecorations(font, s, sx, sy);
				if (!matches(s, q)) g.fill(sx, sy, sx + 16, sy + 16, 0xC0000000);
				else if (!q.isBlank()) Theme.outline(g, sx - 1, sy - 1, 18, 18, 0xFFFFFF55);
				if (mx >= sx && mx < sx + 16 && my >= sy && my < sy + 16 && my > 28) hovered = s;
			}
			rowH = Math.max(rowH, ph);
			if (++col >= perRow) {
				col = 0;
				rowY += rowH + 8;
				rowH = 0;
			}
		}
		contentHeight = rowY + rowH - top + 8;
		g.disableScissor();
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
	}
}
