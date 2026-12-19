package com.sbrat.feature.item;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Quick-nav tabs under every inventory: one click runs a menu command (SkyBlock Menu, Bazaar, Auction House,
 * Storage, Pets…). Right-click a tab (or Settings › Items › Edit tabs) to change them.
 */
public final class QuickNav {
	public static final List<String> DEFAULTS = List.of(
			"SkyBlock Menu | sbmenu | nether_star", "Bazaar | bz | emerald", "Auction House | ah | gold_ingot",
			"Storage | storage | chest", "Pets | pets | bone", "Loadouts | loadout | armor_stand",
			"Sacks | sacks | bundle", "Skills | skills | diamond_sword", "Collections | collection | painting");
	public static final int MAX = 12;

	public record Tab(String label, String command, String item) {}

	private QuickNav() {}

	/** "Label | command | item" -> tab (item optional), or null. Public for the self-test. */
	public static Tab parse(String line) {
		if (line == null) return null;
		String[] p = line.split("\\|");
		if (p.length < 2) return null;
		String label = p[0].trim(), cmd = p[1].trim();
		while (cmd.startsWith("/")) cmd = cmd.substring(1);
		if (label.isEmpty() || cmd.isEmpty()) return null;
		String item = p.length > 2 ? p[2].trim().toLowerCase(Locale.ROOT) : "paper";
		return new Tab(label, cmd, item.isEmpty() ? "paper" : item);
	}

	static List<Tab> tabs() {
		List<Tab> out = new ArrayList<>();
		for (String l : SkyToolsConfig.get().items.quickNavTabs) {
			Tab t = parse(l);
			if (t != null) out.add(t);
			if (out.size() >= MAX) break;
		}
		return out;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (visible()) draw(container, g, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!visible() || event.button() > 1) return true;
				Tab t = tabAt(container, event.x(), event.y());
				if (t == null) return true;
				var p = mc.player;
				if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) { // right-click: edit the tabs
					int index = tabs().indexOf(t);
					if (p != null) p.closeContainer();
					com.sbrat.Commands.openLater(parent -> new QuickNavEditScreen(null, index));
					return false;
				}
				if (p != null) {
					p.connection.sendCommand(t.command());
					mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1f));
				}
				return false;
			});
		});
	}

	static boolean visible() {
		return SkyToolsConfig.get().items.quickNav && SkyblockState.inSkyblock();
	}

	public static final java.util.List<String> PLACES = java.util.List.of("Below", "Above", "Left", "Right");
	public static final java.util.List<String> SIZES = java.util.List.of("Small", "Normal", "Large");

	private static int size() {
		return switch (SkyToolsConfig.get().items.quickNavSize) {
			case "Small" -> 16;
			case "Large" -> 24;
			default -> 20;
		};
	}

	/**
	 * Where each button goes ({x, y} per tab) for an inventory at (left, top) of this size, or null if they
	 * don't fit there. Rows are centred above or below the inventory (clear of the search bar); columns run down
	 * its left or right side, wrapping into a second column. Public for the self-test.
	 */
	public static int[][] layout(String place, int count, int size, int left, int top, int imageW, int imageH,
								 int screenW, int screenH, boolean searchAbove, boolean searchBelow) {
		int[][] out = new int[count][];
		int gap = 2, step = size + gap;
		switch (place) {
			case "Left", "Right" -> {
				int perColumn = Math.max(1, (imageH + gap) / step);
				for (int i = 0; i < count; i++) {
					int col = i / perColumn, row = i % perColumn;
					int x = place.equals("Left") ? left - 3 - size - col * step : left + imageW + 3 + col * step;
					int y = top + row * step;
					if (x < 0 || x + size > screenW) return null;
					out[i] = new int[]{x, y};
				}
			}
			default -> {
				int total = count * step - gap;
				int x = left + (imageW - total) / 2;
				int y = place.equals("Above") ? top - 3 - size - (searchAbove ? 18 : 0) : top + imageH + 3 + (searchBelow ? 18 : 0);
				if (y < 0 || y + size > screenH) return null;
				for (int i = 0; i < count; i++) out[i] = new int[]{x + i * step, y};
			}
		}
		return out;
	}

	private static int[][] layout(AbstractContainerScreen<?> screen, int count) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		var c = SkyToolsConfig.get().items;
		boolean search = c.inventorySearch, roomAbove = acc.sbrat$top() >= 20;
		return layout(c.quickNavPlacement, count, size(), acc.sbrat$left(), acc.sbrat$top(), acc.sbrat$imageWidth(), acc.sbrat$imageHeight(),
				screen.width, screen.height, search && roomAbove, search && !roomAbove);
	}

	/** Whether the buttons are on the right of the inventory (the chest value box moves left then). */
	public static boolean onRight() {
		return visible() && SkyToolsConfig.get().items.quickNavPlacement.equals("Right");
	}

	private static Tab tabAt(AbstractContainerScreen<?> screen, double mx, double my) {
		List<Tab> tabs = tabs();
		int[][] pos = layout(screen, tabs.size());
		if (pos == null) return null;
		int size = size();
		for (int i = 0; i < tabs.size(); i++) {
			if (mx >= pos[i][0] && mx < pos[i][0] + size && my >= pos[i][1] && my < pos[i][1] + size) return tabs.get(i);
		}
		return null;
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		List<Tab> tabs = tabs();
		int[][] pos = layout(screen, tabs.size());
		if (pos == null) return;
		int size = size();
		String title = Text.strip(screen.getTitle()).toLowerCase(Locale.ROOT);
		Tab hovered = tabAt(screen, mx, my);
		for (int i = 0; i < tabs.size(); i++) {
			Tab t = tabs.get(i);
			int x = pos[i][0], y = pos[i][1];
			boolean here = title.contains(t.label().toLowerCase(Locale.ROOT));
			boolean hov = t == hovered;
			Theme.panel(g, x, y, size, size, hov ? Theme.ROW_HOVER : Theme.withAlpha(Theme.ROW, 0xE8));
			Theme.outline(g, x, y, size, size, here ? Theme.withAlpha(Theme.ACCENT, 0xDD) : hov ? 0x55FFFFFF : 0x22FFFFFF);
			int pad = (size - 16) / 2;
			ItemStack icon = icon(t.item());
			if (size >= 16 && !icon.isEmpty()) {
				if (size == 16) g.item(icon, x, y);
				else g.item(icon, x + pad, y + pad);
			}
			if (hov) g.setTooltipForNextFrame(Minecraft.getInstance().font, java.util.List.of(
					Component.literal(t.label() + "  /" + t.command()).getVisualOrderText(),
					Component.literal("Right-click to edit").withStyle(net.minecraft.ChatFormatting.DARK_GRAY).getVisualOrderText()), mx, my);
		}
	}

	/** The icon for an item id (paper if unknown), or EMPTY before items can be made (no world loaded yet). */
	static ItemStack icon(String id) {
		try {
			Identifier key = Identifier.tryParse(id.contains(":") ? id : "minecraft:" + id);
			ItemStack stack = key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(key));
			return stack.isEmpty() ? new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("paper"))) : stack;
		} catch (RuntimeException e) {
			return ItemStack.EMPTY;
		}
	}
}
