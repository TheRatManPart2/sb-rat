package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.feature.item.QuickNav;
import com.sbrat.feature.solver.ChestRanking.Chest;
import com.sbrat.feature.solver.ChestRanking.Item;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.Numbers;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * The box next to a reward chest menu: every chest ranked by profit, then what's in one of them. That's the chest
 * you're pointing at (in the menu or in the list), else the open one, else the best.
 */
public final class ChestPanel {
	private static final int WIDTH = 164, NARROWEST = 96, PAD = 6, HEAD = 20, ROW = 13, LINE = 11;

	/** What to show. `open`: the chest whose own menu this is, or "" in Croesus. */
	public record Data(String title, ChestRanking ranking, String open) {}

	private ChestPanel() {}

	static void draw(AbstractContainerScreen<?> screen, Data data, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		ChestRanking r = data.ranking();
		if (r.chests.isEmpty()) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int left = acc.sbrat$left(), top = acc.sbrat$top();
		int buttonsLeft = QuickNav.reach("Left"), buttonsRight = QuickNav.reach("Right");
		int roomRight = screen.width - (left + acc.sbrat$imageWidth()) - 10 - buttonsRight, roomLeft = left - 10 - buttonsLeft;
		boolean onLeft = roomLeft > roomRight || buttonsRight > 0 && buttonsLeft == 0 && roomLeft >= NARROWEST;
		int w = Math.max(NARROWEST, Math.min(WIDTH, onLeft ? roomLeft : roomRight));
		int x = onLeft ? Math.max(2, left - buttonsLeft - w - 6) : left + acc.sbrat$imageWidth() + buttonsRight + 6;

		int list = HEAD + r.chests.size() * ROW;
		Chest shown = pointedAt(screen, r, acc, x, top + HEAD, w, mouseX, mouseY);
		boolean pointing = shown != null;
		if (shown == null) shown = r.named(data.open());
		if (shown == null) shown = r.best != null ? r.best : r.chests.get(0);

		// As many items as asked for, or as many as fit above the bottom of the screen.
		List<Item> priced = shown.items().stream().filter(Item::priced).toList();
		List<Item> unpriced = shown.items().stream().filter(i -> !i.priced()).toList();
		int fixed = list + 5 + 2 * LINE + 6 + (unpriced.isEmpty() ? 0 : LINE);
		int fit = Math.max(0, (screen.height - 4 - top - fixed) / LINE);
		int items = Math.min(priced.size(), Math.min(SkyToolsConfig.get().solvers.chestItems, fit));
		if (items < priced.size() && items == fit && items > 0) items--; // keeps a line for "more"
		boolean more = items > 0 && items < priced.size();
		int h = fixed + (items + (more ? 1 : 0)) * LINE;

		Theme.hudBox(g, x, top, w, h);
		int in = x + PAD, inner = w - 2 * PAD;
		Ui.bold(g, Ui.fit(data.title(), inner - 12), in, top + 6, Theme.TEXT);

		int y = top + HEAD;
		for (Chest c : r.chests) {
			boolean isBest = c == r.best;
			if (c == shown) g.fill(x + 2, y, x + w - 2, y + ROW, 0x24FFFFFF);
			String amount = c.opened() ? "opened" : signed(r.shownProfit(c));
			Ui.right(g, amount, x + w - PAD, y + 3, c.opened() ? Theme.FAINT : color(r.shownProfit(c)));
			int room = inner - Ui.font().width(amount) - 4;
			int nameColor = c.opened() ? Theme.FAINT : isBest ? Theme.GOOD : c == r.second ? Theme.WARN : Theme.TEXT;
			String name = Ui.fit(c.name(), room);
			Ui.text(g, name, in, y + 3, nameColor);
			String note = isBest ? "best" : c == r.second ? "with a key" : !c.opened() && c.unpriced() > 0 ? c.unpriced() + " unpriced" : "";
			int noteX = Ui.font().width(name) + 5;
			if (!note.isEmpty() && noteX + Ui.font().width(note) <= room) Ui.text(g, note, in + noteX, y + 3, Theme.MUTED);
			y += ROW;
		}

		y += 2;
		g.fill(in, y, in + inner, y + 1, 0x28FFFFFF);
		y += 5;
		Ui.pair(g, shown.name() + " is worth", Numbers.coins(shown.value()), in, inner, y, Theme.TEXT);
		y += LINE;
		Ui.pair(g, shown == r.second ? "Costs, key included" : "Costs", r.shownCost(shown) > 0 ? Numbers.coins(r.shownCost(shown)) : "free", in, inner, y, Theme.TEXT);
		y += LINE;
		for (Item i : priced.subList(0, items)) {
			row(g, i.name(), Numbers.coins(i.value()), in, inner, y);
			y += LINE;
		}
		if (more) {
			List<Item> rest = priced.subList(items, priced.size());
			row(g, "+ " + rest.size() + " more", Numbers.coins(rest.stream().mapToDouble(Item::value).sum()), in, inner, y);
			y += LINE;
		}
		if (!unpriced.isEmpty()) {
			String names = String.join(", ", unpriced.stream().map(Item::name).toList());
			Ui.text(g, Ui.fit("No price: " + names, inner), in, y, Theme.WARN);
		}

		if (pointing && shown.slot() >= 0 && shown.slot() < screen.getMenu().slots.size()) {
			Slot slot = screen.getMenu().slots.get(shown.slot());
			Theme.outline(g, left + slot.x - 1, top + slot.y - 1, 18, 18, 0xFFFFFFFF);
		}
	}

	private static void row(GuiGraphicsExtractor g, String name, String value, int x, int w, int y) {
		Ui.pair(g, name, value, x, w, y, Theme.GOLD);
	}

	/** The chest under the mouse, in the menu or in the list. Null if there's none. */
	private static Chest pointedAt(AbstractContainerScreen<?> screen, ChestRanking r, ContainerScreenAccessor acc, int x, int y, int w, int mouseX, int mouseY) {
		if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + r.chests.size() * ROW) return r.chests.get((mouseY - y) / ROW);
		for (Chest c : r.chests) {
			if (c.slot() < 0 || c.slot() >= screen.getMenu().slots.size()) continue;
			Slot slot = screen.getMenu().slots.get(c.slot());
			int sx = acc.sbrat$left() + slot.x, sy = acc.sbrat$top() + slot.y;
			if (mouseX >= sx - 1 && mouseX < sx + 17 && mouseY >= sy - 1 && mouseY < sy + 17) return c;
		}
		return null;
	}

	/** "+1.2M" or "-300K". */
	static String signed(double profit) {
		return (profit >= 0 ? "+" : "-") + Numbers.coins(Math.abs(profit));
	}

	static int color(double profit) {
		return profit >= 0 ? Theme.GOOD : Theme.BAD;
	}
}
