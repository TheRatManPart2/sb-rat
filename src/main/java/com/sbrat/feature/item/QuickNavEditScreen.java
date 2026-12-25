package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	private static final int TAB = 20, GAP = 2, W = 292, H = 190, PAD = 12;

	private final Screen parent;
	/** {name, command, icon item} per tab. */
	private final List<String[]> tabs = new ArrayList<>();
	private int selected;

	public QuickNavEditScreen(Screen parent, int selected) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Inventory tabs"));
		this.parent = parent;
		for (String line : SkyToolsConfig.get().items.quickNavTabs) {
			QuickNav.Tab t = QuickNav.parse(line);
			if (t != null && tabs.size() < QuickNav.MAX) tabs.add(new String[]{t.label(), t.command(), t.item()});
		}
		this.selected = Math.max(0, Math.min(selected, tabs.size() - 1));
	}

	private int left() { return (width - W) / 2; }
	private int top() { return Math.max(8, (height - H) / 2); }
	private int slots() { return tabs.size() + (tabs.size() < QuickNav.MAX ? 1 : 0); }
	private int rowX() { return (width - (slots() * (TAB + GAP) - GAP)) / 2; }
	private int rowY() { return top() + 34; }

	@Override
	protected void init() {
		int x = left() + PAD, w = W - PAD * 2, y = rowY() + TAB + 10;
		if (!tabs.isEmpty()) {
			String[] t = tabs.get(selected);
			field(x + 56, y, w - 56, 0, t, "Bazaar");
			field(x + 56, y + 22, w - 56, 1, t, "bz");
			field(x + 56, y + 44, w - 80, 2, t, "emerald");
			int by = y + 66;
			addRenderableWidget(Ui.button(Component.literal("◀"), x, by, 20, 18, Ui.Kind.NEUTRAL, b -> move(-1)));
			addRenderableWidget(Ui.button(Component.literal("▶"), x + 24, by, 20, 18, Ui.Kind.NEUTRAL, b -> move(1)));
			addRenderableWidget(Ui.button(Component.literal("Delete"), x + w - 60, by, 60, 18, Ui.Kind.DANGER, b -> {
				tabs.remove(selected);
				selected = Math.max(0, Math.min(selected, tabs.size() - 1));
				rebuild();
			}));
		}
		int fy = top() + H - PAD - 18;
		addRenderableWidget(Ui.button(Component.literal("Reset"), x, fy, 56, 18, Ui.Kind.NEUTRAL, b -> {
			tabs.clear();
			for (String line : QuickNav.DEFAULTS) {
				QuickNav.Tab t = QuickNav.parse(line);
				tabs.add(new String[]{t.label(), t.command(), t.item()});
			}
			selected = 0;
			rebuild();
		}));
		addRenderableWidget(Ui.button(Component.literal("Cancel"), x + w - 124, fy, 60, 18, Ui.Kind.NEUTRAL, b -> back()));
		addRenderableWidget(Ui.button(Component.literal("Done"), x + w - 60, fy, 60, 18, Ui.Kind.PRIMARY, b -> {
			SkyToolsConfig.get().items.quickNavTabs = lines(tabs);
			SkyToolsConfig.save();
			back();
		}));
	}

	private void field(int x, int y, int w, int index, String[] tab, String hint) {
		EditBox box = new Ui.Field(font, x, y, w, 18, Component.literal(hint));
		box.setMaxLength(index == 1 ? 64 : 32);
		box.setValue(tab[index]);
		box.setHint(Ui.hint(hint));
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
		Theme.window(g, x, y, W, H);
		int end = Ui.header(g, "Inventory tabs", x + PAD, y, W - PAD * 2);
		String help = "Click a tab to edit it";
		if (end + 8 + Ui.SMALL.width(help) <= x + W - PAD) Ui.left(g, Ui.SMALL, help, x + W - PAD - Ui.SMALL.width(help), y + 8, 16, Theme.FAINT);
		for (int i = 0; i < slots(); i++) {
			int tx = rowX() + i * (TAB + GAP), ty = rowY();
			boolean hov = mx >= tx && mx < tx + TAB && my >= ty && my < ty + TAB;
			boolean sel = i == selected && i < tabs.size();
			Theme.soft(g, tx, ty, TAB, TAB, sel ? Theme.ACCENT : hov ? Theme.BUTTON : Theme.TILE);
			if (i < tabs.size()) icon(g, tabs.get(i), tx + 2, ty + 2);
			else com.sbrat.core.Icon.PLUS.draw(g, tx + 5, ty + 5, 10, hov ? Theme.TEXT : Theme.MUTED, Theme.ACCENT);
		}
		if (tabs.isEmpty()) {
			Ui.empty(g, com.sbrat.core.Icon.LAYOUT, "No tabs", "Click + to add one.", x + PAD, rowY() + TAB + 10, W - PAD * 2, 82);
		} else {
			int fy = rowY() + TAB + 10;
			Ui.left(g, font, "Name", x + PAD, fy, 18, Theme.MUTED);
			Ui.left(g, font, "Command", x + PAD, fy + 22, 18, Theme.MUTED);
			Ui.left(g, font, "Icon", x + PAD, fy + 44, 18, Theme.MUTED);
			icon(g, tabs.get(selected), x + W - PAD - 17, fy + 45);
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
