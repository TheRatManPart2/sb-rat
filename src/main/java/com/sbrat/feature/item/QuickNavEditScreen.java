package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Edits the tab buttons under every inventory: click a tab to change its name, command and icon, move it with
 * the arrows, add one with "+". Done saves; Cancel throws the changes away.
 */
public final class QuickNavEditScreen extends Screen {
	private static final int TAB = 20, GAP = 2, W = 280;

	private final Screen parent;
	/** {name, command, icon item} per tab. */
	private final List<String[]> tabs = new ArrayList<>();
	private int selected;

	public QuickNavEditScreen(Screen parent, int selected) {
		super(Component.literal("Inventory tabs"));
		this.parent = parent;
		for (String line : SkyToolsConfig.get().items.quickNavTabs) {
			QuickNav.Tab t = QuickNav.parse(line);
			if (t != null && tabs.size() < QuickNav.MAX) tabs.add(new String[]{t.label(), t.command(), t.item()});
		}
		this.selected = Math.max(0, Math.min(selected, tabs.size() - 1));
	}

	private int left() { return (width - W) / 2; }
	private int top() { return Math.max(8, height / 2 - 91); }
	private int slots() { return tabs.size() + (tabs.size() < QuickNav.MAX ? 1 : 0); }
	private int rowX() { return (width - (slots() * (TAB + GAP) - GAP)) / 2; }
	private int rowY() { return top() + 26; }

	@Override
	protected void init() {
		int x = left() + 10, w = W - 20, y = rowY() + TAB + 12;
		if (!tabs.isEmpty()) {
			String[] t = tabs.get(selected);
			field(x + 56, y, w - 56, 0, t, "Bazaar");
			field(x + 56, y + 22, w - 56, 1, t, "bz");
			field(x + 56, y + 44, w - 80, 2, t, "emerald");
			int by = y + 68;
			addRenderableWidget(Button.builder(Component.literal("◀"), b -> move(-1)).bounds(x, by, 20, 20).build());
			addRenderableWidget(Button.builder(Component.literal("▶"), b -> move(1)).bounds(x + 22, by, 20, 20).build());
			addRenderableWidget(Button.builder(Component.literal("Delete"), b -> {
				tabs.remove(selected);
				selected = Math.max(0, Math.min(selected, tabs.size() - 1));
				rebuild();
			}).bounds(x + w - 60, by, 60, 20).build());
		}
		int fy = top() + 154;
		addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
			tabs.clear();
			for (String line : QuickNav.DEFAULTS) {
				QuickNav.Tab t = QuickNav.parse(line);
				tabs.add(new String[]{t.label(), t.command(), t.item()});
			}
			selected = 0;
			rebuild();
		}).bounds(x, fy, 56, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> back()).bounds(x + w - 124, fy, 60, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> {
			SkyToolsConfig.get().items.quickNavTabs = lines(tabs);
			SkyToolsConfig.save();
			back();
		}).bounds(x + w - 60, fy, 60, 20).build());
	}

	private void field(int x, int y, int w, int index, String[] tab, String hint) {
		EditBox box = new EditBox(font, x, y, w, 18, Component.literal(hint));
		box.setMaxLength(index == 1 ? 64 : 32);
		box.setValue(tab[index]);
		box.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
		box.setResponder(v -> tab[index] = v);
		addRenderableWidget(box);
	}

	/** The saved form: "Name | command | item" for every tab with a name and a command. Public for the self-test. */
	public static List<String> lines(List<String[]> tabs) {
		List<String> out = new ArrayList<>();
		for (String[] t : tabs) {
			String line = clean(t[0]) + " | " + clean(t[1]) + " | " + clean(t[2]);
			if (QuickNav.parse(line) != null) out.add(line);
		}
		return out;
	}

	private static String clean(String s) {
		return s.replace("|", " ").trim().replaceAll("\s+", " ");
	}

	private void move(int by) {
		int to = selected + by;
		if (to < 0 || to >= tabs.size()) return;
		tabs.add(to, tabs.remove(selected));
		selected = to;
		rebuild();
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		int y = rowY();
		if (event.y() < y || event.y() >= y + TAB) return false;
		for (int i = 0; i < slots(); i++) {
			int x = rowX() + i * (TAB + GAP);
			if (event.x() < x || event.x() >= x + TAB) continue;
			if (i == tabs.size()) tabs.add(new String[]{"New tab", "", "paper"});
			selected = i;
			rebuild();
			return true;
		}
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int x = left(), y = top();
		Theme.panel(g, x, y, W, 182, Theme.BG);
		g.fill(x + 1, y, x + W - 1, y + 1, Theme.withAlpha(Theme.ACCENT, 0xAA));
		g.text(font, "Inventory tabs", x + 10, y + 8, Theme.TEXT, false);
		g.text(font, "Click a tab to edit it", x + W - 10 - font.width("Click a tab to edit it"), y + 8, Theme.FAINT, false);
		for (int i = 0; i < slots(); i++) {
			int tx = rowX() + i * (TAB + GAP), ty = rowY();
			boolean hov = mx >= tx && mx < tx + TAB && my >= ty && my < ty + TAB;
			boolean sel = i == selected && i < tabs.size();
			Theme.panel(g, tx, ty, TAB, TAB, sel ? Theme.withAlpha(Theme.ACCENT, 0xC0) : hov ? Theme.ROW_HOVER : Theme.ROW);
			Theme.outline(g, tx, ty, TAB, TAB, sel || hov ? Theme.withAlpha(Theme.TEAL, 0xCC) : Theme.withAlpha(Theme.ACCENT, 0x55));
			if (i < tabs.size()) icon(g, tabs.get(i), tx + 2, ty + 2);
			else g.text(font, "+", tx + (TAB - font.width("+")) / 2, ty + 6, Theme.TEAL, false);
		}
		if (tabs.isEmpty()) {
			g.text(font, "No tabs. Click + to add one.", x + 10, rowY() + TAB + 16, Theme.MUTED, false);
		} else {
			int fy = rowY() + TAB + 12;
			g.text(font, "Name", x + 10, fy + 5, Theme.MUTED, false);
			g.text(font, "Command", x + 10, fy + 27, Theme.MUTED, false);
			g.text(font, "Icon", x + 10, fy + 49, Theme.MUTED, false);
			icon(g, tabs.get(selected), x + W - 30, fy + 45);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	/** The tab's item, or its first letter when items can't be drawn yet. */
	private void icon(GuiGraphicsExtractor g, String[] tab, int x, int y) {
		var stack = QuickNav.icon(tab[2]);
		if (!stack.isEmpty()) g.item(stack, x, y);
		else if (!tab[0].isBlank()) g.text(font, tab[0].substring(0, 1).toUpperCase(java.util.Locale.ROOT), x + 5, y + 4, Theme.TEXT, false);
	}

	private void back() {
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public void onClose() {
		back();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
