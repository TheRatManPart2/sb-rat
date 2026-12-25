package com.sbrat.feature.solver;

import com.sbrat.core.Theme;
import com.sbrat.feature.item.ChestValue;
import com.sbrat.feature.item.QuickNav;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * Finds the solver for the open menu, feeds it slot updates, ticks and your clicks, and draws what it
 * asks for over the slots. Nothing here sends clicks — the solvers only show you what to do.
 */
public final class ContainerSolvers {
	private static final List<ContainerSolver> SOLVERS = List.of(
			new Experiments.Chronomatron(), new Experiments.Ultrasequencer(), new Experiments.Superpairs(),
			new Terminals.Order(), new Terminals.StartsWith(), new Terminals.SelectColor(), new Terminals.Panes(),
			new Terminals.SameColor(), new Terminals.Melody(),
			new DungeonChests.Croesus(), new DungeonChests.RewardChest(), new DungeonChests.KuudraChest(),
			new MarketMenus.BazaarOrders(), new MarketMenus.Auctions(),
			new MoreMenus.ChocolateFactory(), new MoreMenus.CropMilestones(), new MoreMenus.Anvil(), new MoreMenus.MuseumPages(),
			new com.sbrat.feature.misc.ReadyAlerts.ForgeMenu(), new com.sbrat.feature.misc.ReadyAlerts.ComposterUpgrades(),
			new FossilSolver(), new NetworkRelay(), new Harp(), new LeapMenu(), new BeaconTuner());

	private static ContainerSolver active;
	private static AbstractContainerScreen<?> activeScreen;
	private static long closedAt;

	private ContainerSolvers() {}

	public static List<ContainerSolver> all() {
		return SOLVERS;
	}

	public static ContainerSolver forTitle(String plainTitle) {
		for (ContainerSolver s : SOLVERS) {
			if (s.matches(plainTitle)) return s;
		}
		return null;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof InventoryScreen
					|| screen instanceof CreativeModeInventoryScreen) return;
			if (!SkyblockState.inSkyblock()) return;
			ContainerSolver solver = forTitle(Text.strip(screen.getTitle()).trim());
			if (solver == null || !solver.enabled()) return;
			// Hypixel sometimes reopens the same menu mid-game: keep the solver's memory in that case.
			boolean reopen = solver == active && (container == activeScreen || System.currentTimeMillis() - closedAt < 1500);
			if (!reopen) {
				if (active != null) active.reset();
				solver.reset();
				solver.start();
			}
			active = solver;
			activeScreen = container;
			ScreenEvents.afterTick(screen).register(s -> {
				if (active == solver) run(() -> solver.tick(board(container)));
			});
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (active == solver) run(() -> draw(container, solver, g, mc.font, mx, my));
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (active == solver) {
					int slot = slotAt(container, event.x(), event.y());
					if (slot >= 0) run(() -> solver.clicked(slot, event.button(), board(container)));
				}
				return true; // never block or change the click
			});
			ScreenEvents.remove(screen).register(s -> {
				if (activeScreen == container) closedAt = System.currentTimeMillis();
			});
		});
	}

	/** Called (through a mixin) whenever the server sets a slot in a menu. */
	public static void onSlotSet(AbstractContainerMenu menu, int slot, ItemStack stack) {
		ContainerSolver s = active;
		if (s == null || activeScreen == null || activeScreen.getMenu() != menu) return;
		if (Minecraft.getInstance().gui.screen() != activeScreen) return;
		if (slot < 0 || slot >= containerSize(menu)) return;
		ContainerSolver.Cell cell = ContainerSolver.Cell.of(stack);
		run(() -> s.slotChanged(slot, cell));
	}

	/** Every tick: forget the solver some time after its menu closed. */
	public static void tick(Minecraft mc) {
		if (active != null && mc.gui.screen() != activeScreen && closedAt > 0 && System.currentTimeMillis() - closedAt > 1500) {
			active.reset();
			active = null;
			activeScreen = null;
			closedAt = 0;
		}
	}

	private static ContainerSolver.Board board(AbstractContainerScreen<?> screen) {
		AbstractContainerMenu menu = screen.getMenu();
		return new ContainerSolver.Board(containerSize(menu), menu.slots.size(), i -> ContainerSolver.Cell.of(menu.slots.get(i).getItem()));
	}

	/** How many of a menu's slots belong to the menu itself (they come before your inventory). */
	private static int containerSize(AbstractContainerMenu menu) {
		int n = 0;
		for (Slot slot : menu.slots) {
			if (slot.container instanceof Inventory) break;
			n++;
		}
		return n;
	}

	private static int slotAt(AbstractContainerScreen<?> screen, double mx, double my) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		AbstractContainerMenu menu = screen.getMenu();
		int size = containerSize(menu);
		for (int i = 0; i < size; i++) {
			Slot slot = menu.slots.get(i);
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			if (mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17) return i;
		}
		return -1;
	}

	private static void draw(AbstractContainerScreen<?> screen, ContainerSolver solver, GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		ContainerSolver.Overlay out = new ContainerSolver.Overlay();
		solver.draw(board(screen), out);
		if (out.isEmpty()) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		AbstractContainerMenu menu = screen.getMenu();
		int size = containerSize(menu);
		for (Map.Entry<Integer, ItemStack> e : out.reveals.entrySet()) {
			if (e.getKey() < 0 || e.getKey() >= size) continue;
			Slot slot = menu.slots.get(e.getKey());
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			if (e.getValue().isEmpty()) continue;
			g.fill(x, y, x + 16, y + 16, 0xF0141420);
			g.item(e.getValue(), x, y);
		}
		for (Map.Entry<Integer, ContainerSolver.Mark> e : out.marks.entrySet()) {
			if (e.getKey() < 0 || e.getKey() >= menu.slots.size()) continue; // marks may go on your inventory too
			Slot slot = menu.slots.get(e.getKey());
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			int c = e.getValue().color();
			g.fill(x, y, x + 16, y + 16, (c & 0x00FFFFFF) | (Math.min(0x80, c >>> 24) << 24));
			if (e.getValue().border()) {
				int b = c | 0xFF000000;
				g.fill(x - 1, y - 1, x + 17, y, b);
				g.fill(x - 1, y + 16, x + 17, y + 17, b);
				g.fill(x - 1, y, x, y + 16, b);
				g.fill(x + 16, y, x + 17, y + 16, b);
			}
		}
		for (Map.Entry<Integer, ContainerSolver.Label> e : out.labels.entrySet()) {
			if (e.getKey() < 0 || e.getKey() >= size) continue;
			Slot slot = menu.slots.get(e.getKey());
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			String t = e.getValue().text();
			int width = font.width(t);
			if (e.getValue().small() && width > 17) {
				float scale = 17f / width;
				g.pose().pushMatrix();
				g.pose().translate(x - 0.5f, y + 16 - 8 * scale);
				g.pose().scale(scale, scale);
				g.text(font, t, 0, 0, e.getValue().color(), true);
				g.pose().popMatrix();
			} else {
				g.text(font, t, x + 8 - width / 2, y + 4, e.getValue().color(), true);
			}
		}
		if (!out.panel.isEmpty()) drawPanel(screen, out, g, font, mouseX, mouseY);
	}

	/** The solver's list, right of the menu (left if there's no room), below the chest value box if that's there. */
	private static void drawPanel(AbstractContainerScreen<?> screen, ContainerSolver.Overlay out, GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int width = font.width(out.panelTitle);
		for (ChestRanking.Line l : out.panel) width = Math.max(width, font.width(l.text()));
		int left = acc.sbrat$left(), right = left + acc.sbrat$imageWidth();
		boolean leftSide = QuickNav.onRight() || right + 8 + width + 6 > screen.width;
		int x = leftSide ? Math.max(4, left - width - 12) : right + 8;
		int y = Math.max(acc.sbrat$top(), ChestValue.bottom(screen) + 6);
		int height = (out.panel.size() + 1) * 10 + 6;
		Theme.panel(g, x - 4, y - 3, width + 8, height, Theme.HUD_BG);
		Theme.outline(g, x - 4, y - 3, width + 8, height, 0x1CFFFFFF);
		g.text(font, out.panelTitle, x, y, 0xFFFFFFFF, false);
		for (ChestRanking.Line l : out.panel) {
			y += 10;
			if (l.slot() >= 0 && l.slot() < screen.getMenu().slots.size()
					&& mouseX >= x - 4 && mouseX < x + width + 4 && mouseY >= y - 1 && mouseY < y + 9) {
				g.fill(x - 3, y - 1, x + width + 3, y + 9, 0x30FFFFFF);
				Slot slot = screen.getMenu().slots.get(l.slot());
				Theme.outline(g, left + slot.x - 1, acc.sbrat$top() + slot.y - 1, 18, 18, 0xFFFFFFFF);
			}
			g.text(font, l.text(), x, y, 0xFFFFFFFF, false);
		}
	}

	private static void run(Runnable r) {
		try {
			r.run();
		} catch (RuntimeException e) {
			com.sbrat.core.ErrorLog.once("Menu helper " + r.getClass().getName(), e);
		}
	}
}
