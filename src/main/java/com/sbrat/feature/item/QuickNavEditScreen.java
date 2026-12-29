package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Icon;
import com.sbrat.core.SearchClear;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.feature.item.QuickNav.Spot;
import com.sbrat.feature.item.QuickNav.Tab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Edits the inventory buttons. The window in the middle stands in for an inventory, with every place a button can go
 * around it: click an empty one to add a button, click a button to edit it, drag it to move it. Done saves; Cancel
 * throws the changes away.
 */
public final class QuickNavEditScreen extends Screen {
	private static final int SIZE = 20, W = 196, PAD = 10, LABEL = 48, ROW = 18, FIELD = 16;
	private static final int CELL = 18, PICK_COLS = 9;

	private enum Page { EDIT, ICONS, READY_MADE }

	private final Screen parent;
	private final List<Tab> tabs = new ArrayList<>();
	private int selected;
	private Page page = Page.EDIT;
	/** Where the button goes that's being added from the ready-made list. */
	private Spot adding;
	private String query = "";
	private List<String> icons = List.of();
	private int scroll;
	/** The button under the pressed mouse, and whether it moved far enough to be a drag. */
	private int held = -1;
	private boolean dragging;
	private double heldX, heldY;

	public QuickNavEditScreen(Screen parent, int selected) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Inventory buttons"));
		this.parent = parent;
		tabs.addAll(QuickNav.tabs());
		this.selected = Math.min(selected, tabs.size() - 1);
	}

	private int h() { return Math.max(156, Math.min(166, height - 96)); }
	private int left() { return (width - W) / 2; }
	private int top() { return (height - h()) / 2; }
	private int bodyY() { return top() + Ui.HEADER + 4; }
	private int footY() { return top() + h() - 6 - ROW; }

	private int[] rect(Spot spot, int wide) {
		return QuickNav.rect(spot, wide, SIZE, left(), top(), W, h(), false, false);
	}

	private Tab tab() {
		return selected >= 0 && selected < tabs.size() ? tabs.get(selected) : null;
	}

	/** Every place around the inventory. */
	private static List<Spot> spots() {
		List<Spot> out = new ArrayList<>();
		for (String side : QuickNav.PLACES) {
			boolean row = side.equals("Below") || side.equals("Above");
			for (int r = 0; r < (row ? QuickNav.ROWS : QuickNav.COLUMN); r++)
				for (int c = 0; c < (row ? QuickNav.ROW : QuickNav.COLUMNS); c++) out.add(new Spot(side, r, c));
		}
		return out;
	}

	private static final List<Spot> SPOTS = spots();

	private Set<Spot> takenBy(int except) {
		Set<Spot> out = new HashSet<>();
		for (int i = 0; i < tabs.size(); i++) if (i != except) out.addAll(tabs.get(i).spot().cells(tabs.get(i).wide()));
		return out;
	}

	// ---------------------------------------------------------------- widgets

	@Override
	protected void init() {
		int x = left() + PAD, w = W - PAD * 2, y = bodyY();
		if (page != Page.EDIT) {
			if (page == Page.ICONS) {
				var search = new SearchClear.Box(font, x, y, w, FIELD, "Search items");
				search.setValue(query);
				search.setResponder(v -> {
					query = v;
					icons = QuickNavIcons.search(v);
					scroll = 0;
				});
				addRenderableWidget(search);
				setInitialFocus(search);
				icons = QuickNavIcons.search(query);
			}
			addRenderableWidget(Ui.button(Icon.LEFT, "Back", left() + W - 22, top() + 5, FIELD, FIELD, Ui.Kind.NEUTRAL, b -> show(Page.EDIT)));
			return;
		}
		Tab t = tab();
		if (t != null) {
			int fx = x + LABEL, fw = w - LABEL;
			field(fx, y, fw, 32, t.label(), "Bazaar", v -> change(v, tab().command(), tab().item(), tab().text(), tab().color(), tab().wide()));
			field(fx, y + ROW, fw, 64, t.command(), "bz", v -> change(tab().label(), v, tab().item(), tab().text(), tab().color(), tab().wide()));
			field(fx, y + ROW * 2, fw, QuickNav.MAX_TEXT, t.text(), "none", v -> change(tab().label(), tab().command(), tab().item(), v, tab().color(), tab().wide()));
			int ly = y + ROW * 4;
			addRenderableWidget(Ui.button("Icon", fx, ly, 28, FIELD, Ui.Kind.NEUTRAL, b -> show(Page.ICONS)));
			addRenderableWidget(Ui.button("Width " + t.wide(), fx + 30, ly, 48, FIELD, Ui.Kind.NEUTRAL, b -> widen()));
			addRenderableWidget(Ui.button("Delete", fx + 80, ly, fw - 80, FIELD, Ui.Kind.DANGER, b -> {
				tabs.remove(selected);
				selected = -1;
				rebuild();
			}));
		}
		int fy = footY();
		addRenderableWidget(Ui.button("Reset", x, fy, 48, ROW, Ui.Kind.NEUTRAL, b -> {
			tabs.clear();
			tabs.addAll(QuickNav.place(QuickNav.DEFAULTS.stream().map(QuickNav::parse).toList(), "Below"));
			selected = 0;
			rebuild();
		}));
		addRenderableWidget(Ui.button("Cancel", x + w - 100, fy, 48, ROW, Ui.Kind.NEUTRAL, b -> back()));
		addRenderableWidget(Ui.button("Done", x + w - 48, fy, 48, ROW, Ui.Kind.PRIMARY, b -> {
			SkyToolsConfig.get().items.quickNavTabs = lines(tabs);
			SkyToolsConfig.save();
			back();
		}));
	}

	private void field(int x, int y, int w, int max, String value, String hint, Consumer<String> set) {
		EditBox box = new Ui.Field(font, x, y, w, FIELD, Component.literal(hint));
		box.setMaxLength(max);
		box.setValue(value);
		box.setHint(Ui.hint(hint));
		box.setResponder(set);
		addRenderableWidget(box);
	}

	private void change(String label, String command, String item, String text, String color, int wide) {
		tabs.set(selected, new Tab(label, command, item, text, color, wide, tab().spot()));
	}

	/** 1, 2, 3 and back to 1. With no room where it is, the button moves to the next spot that has some. */
	private void widen() {
		Tab t = tab();
		Set<Spot> taken = takenBy(selected);
		for (int i = 1; i < QuickNav.MAX_WIDE; i++) {
			int wide = (t.wide() - 1 + i) % QuickNav.MAX_WIDE + 1;
			Spot spot = t.spot().valid(wide) && QuickNav.free(taken, t.spot().cells(wide)) ? t.spot()
					: QuickNav.nextFree(taken, t.spot().side(), wide, 0);
			if (spot == null) continue;
			tabs.set(selected, new Tab(t.label(), t.command(), t.item(), t.text(), t.color(), wide, spot));
			break;
		}
		rebuild();
	}

	/** The saved form of every button with a name and a command. Public for the self-test. */
	public static List<String> lines(List<Tab> tabs) {
		List<String> out = new ArrayList<>();
		for (Tab t : tabs) if (QuickNav.parse(t.line()) != null) out.add(t.line());
		return out;
	}

	private void show(Page to) {
		page = to;
		scroll = 0;
		query = "";
		rebuild();
	}

	/** Opens the icon picker with a search, or the ready-made list for null. For the self-test. */
	public void showPicker(String search) {
		adding = QuickNav.nextFree(takenBy(-1), "Right", 1, 0);
		show(search == null ? Page.READY_MADE : Page.ICONS);
		if (search == null) return;
		query = search;
		rebuild();
	}

	private void rebuild() {
		clearWidgets();
		setFocused(null);
		init();
	}

	// ---------------------------------------------------------------- pages

	private int pickY() { return bodyY() + ROW + 3; }
	private int pickRows() { return (top() + h() - 6 - pickY()) / CELL; }

	/** The icon under the mouse, or -1. */
	private int iconAt(double mx, double my) {
		int x = left() + (W - PICK_COLS * CELL) / 2;
		if (mx < x || mx >= x + PICK_COLS * CELL || my < pickY() || my >= pickY() + pickRows() * CELL) return -1;
		int i = (scroll + (int) (my - pickY()) / CELL) * PICK_COLS + (int) (mx - x) / CELL;
		return i < icons.size() ? i : -1;
	}

	private static final int LINE = 14;
	private int readyRows() { return (top() + h() - 6 - bodyY()) / LINE; }
	private int readyCount() { return QuickNav.READY_MADE.size() + 1; }

	/** The ready-made button under the mouse (0: an empty one), or -1. */
	private int readyAt(double mx, double my) {
		int x = left() + PAD, w = W - PAD * 2;
		if (mx < x || mx >= x + w || my < bodyY() || my >= bodyY() + readyRows() * LINE) return -1;
		int i = scroll + (int) (my - bodyY()) / LINE;
		return i < readyCount() ? i : -1;
	}

	private int maxScroll() {
		return switch (page) {
			case ICONS -> Math.max(0, (icons.size() + PICK_COLS - 1) / PICK_COLS - pickRows());
			case READY_MADE -> Math.max(0, readyCount() - readyRows());
			default -> 0;
		};
	}

	private int[] swatch(int i) {
		int n = QuickNavKey.COLORS.size(), room = W - PAD * 2 - LABEL;
		return new int[]{left() + PAD + LABEL + i * room / n, bodyY() + ROW * 3 + 3, 10, 10};
	}

	// ---------------------------------------------------------------- input

	private int tabAt(double mx, double my) {
		for (int i = 0; i < tabs.size(); i++) if (Ui.in(rect(tabs.get(i).spot(), tabs.get(i).wide()), mx, my)) return i;
		return -1;
	}

	private Spot spotAt(double mx, double my) {
		for (Spot s : SPOTS) if (Ui.in(rect(s, 1), mx, my)) return s;
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		double mx = event.x(), my = event.y();
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		int at = tabAt(mx, my);
		if (at >= 0) {
			held = at;
			heldX = mx;
			heldY = my;
			selected = at;
			show(Page.EDIT);
			return true;
		}
		Spot spot = spotAt(mx, my);
		if (spot != null) {
			if (tabs.size() >= QuickNav.MAX) return true;
			adding = spot;
			show(Page.READY_MADE);
			return true;
		}
		if (page == Page.ICONS) {
			int i = iconAt(mx, my);
			Tab t = tab();
			if (i < 0 || t == null) return false;
			change(t.label(), t.command(), icons.get(i), t.text(), t.color(), t.wide());
			show(Page.EDIT);
			return true;
		}
		if (page == Page.READY_MADE) {
			int i = readyAt(mx, my);
			if (i < 0) return false;
			Tab t = i == 0 ? new Tab("New button", "", "paper", "", "Dark", 1, null) : QuickNav.READY_MADE.get(i - 1);
			tabs.add(t.at(adding));
			selected = tabs.size() - 1;
			show(Page.EDIT);
			return true;
		}
		Tab t = tab();
		for (int i = 0; t != null && i < QuickNavKey.COLORS.size(); i++) {
			if (!Ui.in(swatch(i), mx, my)) continue;
			change(t.label(), t.command(), t.item(), t.text(), QuickNavKey.COLORS.get(i), t.wide());
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (held < 0) return super.mouseDragged(event, dx, dy);
		if (Math.abs(event.x() - heldX) + Math.abs(event.y() - heldY) > 4) dragging = true;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (held < 0) return super.mouseReleased(event);
		Spot to = dragging ? target(event.x(), event.y()) : null;
		if (to != null) drop(held, to);
		held = -1;
		dragging = false;
		rebuild();
		return true;
	}

	/** Where the dragged button would go: its left end is as far from the mouse as when you grabbed it. */
	private Spot target(double mx, double my) {
		int[] from = rect(tabs.get(held).spot(), tabs.get(held).wide());
		int grabbed = (int) (heldX - from[0]) / (SIZE + 2) * (SIZE + 2);
		Spot under = null;
		for (Spot s : SPOTS) {
			int[] r = rect(s, 1); // with the gap around it, so there's always one under the mouse
			if (Ui.in(new int[]{r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2}, mx - grabbed, my)) under = s;
		}
		// on the left side, columns count away from the inventory, so the left end is the highest one
		if (under != null && under.side().equals("Left")) under = new Spot("Left", under.row(), under.col() - tabs.get(held).wide() + 1);
		return under != null && canDrop(held, under) ? under : null;
	}

	/** The button that would swap places, or -1. */
	private int swapWith(int moved, Spot to) {
		Tab t = tabs.get(moved);
		for (int i = 0; i < tabs.size(); i++) if (i != moved && tabs.get(i).spot().equals(to) && tabs.get(i).wide() == t.wide()) return i;
		return -1;
	}

	private boolean canDrop(int moved, Spot to) {
		Tab t = tabs.get(moved);
		return to.valid(t.wide()) && (swapWith(moved, to) >= 0 || QuickNav.free(takenBy(moved), to.cells(t.wide())));
	}

	private void drop(int moved, Spot to) {
		int other = swapWith(moved, to);
		if (other >= 0) tabs.set(other, tabs.get(other).at(tabs.get(moved).spot()));
		tabs.set(moved, tabs.get(moved).at(to));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(dy)));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == Keys.KEY_ESCAPE && page != Page.EDIT) {
			show(Page.EDIT);
			return true;
		}
		return super.keyPressed(event);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		String tip = null;
		Set<Spot> taken = takenBy(-1);
		boolean canAdd = tabs.size() < QuickNav.MAX;
		for (Spot s : SPOTS) {
			if (taken.contains(s)) continue;
			int[] r = rect(s, 1);
			boolean chosen = page == Page.READY_MADE && s.equals(adding);
			boolean hov = !dragging && canAdd && Ui.in(r, mx, my);
			Theme.panel(g, r[0], r[1], SIZE, SIZE, 0x48000000);
			Theme.outline(g, r[0], r[1], SIZE, SIZE, chosen ? Theme.ACCENT : hov ? Theme.MUTED : 0x38FFFFFF);
			if (hov || chosen) Icon.PLUS.middle(g, r[0], r[1], SIZE, SIZE, chosen ? Theme.ACCENT : Theme.TEXT);
		}
		int over = dragging ? -1 : tabAt(mx, my);
		for (int i = 0; i < tabs.size(); i++) {
			if (dragging && i == held) continue;
			Tab t = tabs.get(i);
			QuickNavKey.draw(g, shown(t), rect(t.spot(), t.wide()), i == over, i == selected && page != Page.READY_MADE, false);
		}
		if (over >= 0 && over != selected) tip = tabs.get(over).label();

		int x = left(), y = top();
		Theme.window(g, x, y, W, h());
		String title = page == Page.ICONS ? "Pick an icon" : page == Page.READY_MADE ? "Add a button" : "Inventory buttons";
		Ui.header(g, title, x + PAD, y);
		switch (page) {
			case ICONS -> {
				String hovered = icons(g, mx, my);
				if (hovered != null) tip = hovered;
			}
			case READY_MADE -> readyMade(g, mx, my);
			default -> {
				String hovered = edit(g, mx, my);
				if (hovered != null) tip = hovered;
			}
		}
		super.extractRenderState(g, mx, my, delta);
		if (dragging && held >= 0) {
			Tab t = tabs.get(held);
			Spot to = target(mx, my);
			int[] from = rect(t.spot(), t.wide());
			if (to != null) {
				int[] r = rect(to, t.wide());
				Theme.outline(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, Theme.ACCENT);
			}
			QuickNavKey.draw(g, shown(t), new int[]{mx - (int) heldX + from[0], my - (int) heldY + from[1], from[2], from[3]}, true, false, false);
		} else if (tip != null) {
			g.setTooltipForNextFrame(font, Component.literal(tip), mx, my);
		}
	}

	/** While its name is being typed, a button can have none. */
	private static Tab shown(Tab t) {
		return t.label().isEmpty() ? new Tab("?", t.command(), t.item(), t.text(), t.color(), t.wide(), t.spot()) : t;
	}

	/** Returns the name of the color under the mouse. */
	private String edit(GuiGraphicsExtractor g, int mx, int my) {
		int x = left() + PAD, y = bodyY();
		Tab t = tab();
		if (t == null) {
			Ui.empty(g, "Pick a button", "Click a button to edit it, or drag it to move it. Click an empty spot to add one.", x, y + 6, W - PAD * 2);
			return null;
		}
		String[] labels = {"Name", "Command", "Text", "Color", "Look"};
		for (int i = 0; i < labels.length; i++) Ui.left(g, labels[i], x, y + ROW * i, FIELD, Theme.MUTED);
		String tip = null;
		for (int i = 0; i < QuickNavKey.COLORS.size(); i++) {
			String color = QuickNavKey.COLORS.get(i);
			int[] r = swatch(i);
			boolean on = color.equals(t.color()), hov = Ui.in(r, mx, my);
			if (color.equals("None")) Icon.CLOSE.middle(g, r[0], r[1], r[2] + 1, r[3] + 1, hov || on ? Theme.TEXT : Theme.FAINT);
			else Theme.panel(g, r[0] + 1, r[1] + 1, r[2] - 2, r[3] - 2, QuickNavKey.face(color));
			if (on || hov) Theme.outline(g, r[0], r[1], r[2], r[3], on ? Theme.TEXT : Theme.MUTED);
			if (hov) tip = color;
		}
		return tip;
	}

	/** Returns the name of the icon under the mouse. */
	private String icons(GuiGraphicsExtractor g, int mx, int my) {
		int x = left() + (W - PICK_COLS * CELL) / 2, y = pickY(), at = iconAt(mx, my);
		Tab t = tab();
		for (int i = 0; i < pickRows() * PICK_COLS; i++) {
			int n = scroll * PICK_COLS + i, sx = x + i % PICK_COLS * CELL + 1, sy = y + i / PICK_COLS * CELL + 1;
			Ui.slot(g, sx, sy);
			if (n >= icons.size()) continue;
			String id = icons.get(n);
			if (id.equals(QuickNavIcons.NONE)) Icon.CLOSE.middle(g, sx, sy, 16, 16, Theme.MUTED);
			else Ui.item(g, QuickNavIcons.stack(id), sx, sy);
			if (n == at) Ui.slotHover(g, sx, sy);
			if (t != null && id.equals(t.item())) Theme.outline(g, sx - 1, sy - 1, 18, 18, Theme.ACCENT);
		}
		Ui.scrollbar(g, left() + W - 7, y, pickRows() * CELL, maxScroll() == 0 ? 0 : scroll * CELL, maxScroll() * CELL);
		return at < 0 ? null : QuickNavIcons.name(icons.get(at));
	}

	private void readyMade(GuiGraphicsExtractor g, int mx, int my) {
		int x = left() + PAD, w = W - PAD * 2, at = readyAt(mx, my);
		for (int i = 0; i < readyRows() && scroll + i < readyCount(); i++) {
			int n = scroll + i, y = bodyY() + i * LINE;
			if (n == at) Theme.panel(g, x - 4, y, w + 6, LINE, Theme.ROW_HOVER);
			Tab t = n == 0 ? null : QuickNav.READY_MADE.get(n - 1);
			Ui.left(g, t == null ? "Your own command" : t.label(), x, y, LINE, Theme.TEXT);
			if (t != null) {
				String command = "/" + t.command();
				Ui.left(g, command, x + w - font.width(command) - 2, y, LINE, Theme.FAINT);
			}
		}
		Ui.scrollbar(g, left() + W - 6, bodyY(), readyRows() * LINE, scroll * LINE, maxScroll() * LINE);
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
