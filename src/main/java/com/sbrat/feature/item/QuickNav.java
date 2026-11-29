package com.sbrat.feature.item;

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
			"Storage | storage | chest", "Pets | pets | bone", "Wardrobe | wardrobe | leather_chestplate",
			"Sacks | sacks | bundle", "Skills | skills | diamond_sword", "Collections | collection | painting");
	private static final int TAB = 20, GAP = 2;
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
				if (event.button() == 1) { // right-click: edit the tabs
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

	/** Tabs sit in a row right under the inventory, centered. Returns {x, y} of the first tab or null if no room. */
	private static int[] origin(AbstractContainerScreen<?> screen, int count) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int total = count * TAB + (count - 1) * GAP;
		int x = acc.sbrat$left() + (acc.sbrat$imageWidth() - total) / 2;
		int y = acc.sbrat$top() + acc.sbrat$imageHeight() + 3;
		// on small screens the search bar sits below the inventory too: go under it
		if (SkyToolsConfig.get().items.inventorySearch && acc.sbrat$top() < 20) y += 18;
		if (y + TAB > screen.height - 1) return null;
		return new int[]{x, y};
	}

	private static Tab tabAt(AbstractContainerScreen<?> screen, double mx, double my) {
		List<Tab> tabs = tabs();
		int[] o = origin(screen, tabs.size());
		if (o == null || my < o[1] || my >= o[1] + TAB) return null;
		for (int i = 0; i < tabs.size(); i++) {
			int x = o[0] + i * (TAB + GAP);
			if (mx >= x && mx < x + TAB) return tabs.get(i);
		}
		return null;
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		List<Tab> tabs = tabs();
		int[] o = origin(screen, tabs.size());
		if (o == null) return;
		String title = Text.strip(screen.getTitle()).toLowerCase(Locale.ROOT);
		Tab hovered = tabAt(screen, mx, my);
		for (int i = 0; i < tabs.size(); i++) {
			Tab t = tabs.get(i);
			int x = o[0] + i * (TAB + GAP), y = o[1];
			boolean here = title.contains(t.label().toLowerCase(Locale.ROOT));
			boolean hov = t == hovered;
			Theme.panel(g, x, y, TAB, TAB, here ? Theme.withAlpha(Theme.ACCENT, 0xC0) : hov ? 0xF0262636 : 0xE0141420);
			Theme.outline(g, x, y, TAB, TAB, hov || here ? Theme.withAlpha(Theme.TEAL, 0xCC) : Theme.withAlpha(Theme.ACCENT, 0x55));
			g.item(icon(t.item()), x + 2, y + 2);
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
