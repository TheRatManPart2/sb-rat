package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Storage preview: every backpack and ender chest page you open is remembered (this session), and hovering
 * it in /storage shows what's inside, without opening it.
 */
public final class StoragePreview {
	private static final Pattern BACKPACK_SCREEN = Pattern.compile("^.*Backpack.*\\(Slot #(\\d+)\\)$");
	private static final Pattern ENDER_SCREEN = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)$");
	private static final Pattern BACKPACK_ITEM = Pattern.compile("^Backpack Slot (\\d+)$");
	private static final Pattern ENDER_ITEM = Pattern.compile("^Ender Chest Page (\\d+)$");

	private static final Map<String, List<ItemStack>> pages = new ConcurrentHashMap<>();

	private StoragePreview() {}

	/** Key for an opened backpack / ender chest screen title ("bp3", "ec1"), or null. Public for the self-test. */
	public static String keyForScreen(String title) {
		Matcher b = BACKPACK_SCREEN.matcher(title);
		if (b.matches()) return "bp" + b.group(1);
		Matcher e = ENDER_SCREEN.matcher(title);
		return e.matches() ? "ec" + e.group(1) : null;
	}

	/** Key for a page's item in the /storage menu ("Backpack Slot 3" → "bp3"), or null. Public for the self-test. */
	public static String keyForItem(String name) {
		Matcher b = BACKPACK_ITEM.matcher(name);
		if (b.matches()) return "bp" + b.group(1);
		Matcher e = ENDER_ITEM.matcher(name);
		return e.matches() ? "ec" + e.group(1) : null;
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			String title = Text.strip(screen.getTitle()).trim();
			String key = keyForScreen(title);
			if (key != null) {
				// Remember the page's contents while it's open (they arrive a moment after the screen opens).
				ScreenEvents.afterTick(screen).register(s -> remember(container, key));
			} else if (title.equals("Storage")) {
				// drawn after the tooltips on purpose: the preview is the page's tooltip
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
					if (SkyToolsConfig.get().items.storagePreview && SkyblockState.inSkyblock()) drawPreview(container, g, mx, my);
				});
			}
		});
	}

	private static void remember(AbstractContainerScreen<?> screen, String key) {
		List<ItemStack> items = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			ItemStack s = slot.getItem();
			// Skip the menu row (glass panes, arrows, the close button) Hypixel puts around the page.
			if (s.isEmpty() || SkyblockItems.skyblockId(s).isEmpty() && SkyblockItems.name(s).isBlank()) {
				items.add(ItemStack.EMPTY);
			} else {
				items.add(s.copy());
			}
		}
		if (items.stream().anyMatch(i -> !i.isEmpty())) pages.put(key, items);
	}

	private static void drawPreview(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			if (mx < x || mx >= x + 16 || my < y || my >= y + 16 || !slot.hasItem()) continue;
			String key = keyForItem(SkyblockItems.name(slot.getItem()).trim());
			List<ItemStack> items = key == null ? null : pages.get(key);
			if (items == null) return;
			List<ItemStack> shown = new ArrayList<>();
			for (ItemStack s : items) {
				String id = SkyblockItems.skyblockId(s);
				// Hypixel's own controls (glass panes, arrows) have no SkyBlock ID and a pane/arrow look; keep real items.
				if (!s.isEmpty() && !(id.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("stained_glass_pane"))) shown.add(s);
				else shown.add(ItemStack.EMPTY);
			}
			// Drop trailing empties and the first row if it's just controls.
			int cols = 9, rows = (int) Math.ceil(shown.size() / 9.0);
			int pw = cols * 18 + 8, ph = rows * 18 + 8;
			int px = Math.min(mx + 12, screen.width - pw - 2), py = Math.max(2, Math.min(my - ph / 2, screen.height - ph - 2));
			g.nextStratum();
			Theme.panel(g, px, py, pw, ph, 0xF0101018);
			Theme.outline(g, px, py, pw, ph, Theme.withAlpha(Theme.ACCENT, 0xAA));
			for (int i = 0; i < shown.size(); i++) {
				ItemStack s = shown.get(i);
				int sx = px + 4 + (i % cols) * 18, sy = py + 4 + (i / cols) * 18;
				g.fill(sx, sy, sx + 16, sy + 16, 0x30FFFFFF);
				if (!s.isEmpty()) {
					g.item(s, sx, sy);
					g.itemDecorations(Minecraft.getInstance().font, s, sx, sy);
				}
			}
			return;
		}
	}

	/** Every remembered page, ender chest pages first then backpacks, in number order ("ec1", "bp3"…). */
	public static java.util.SortedMap<String, List<ItemStack>> pages() {
		java.util.TreeMap<String, List<ItemStack>> out = new java.util.TreeMap<>(java.util.Comparator
				.comparing((String k) -> k.startsWith("ec") ? 0 : 1).thenComparingInt(k -> Integer.parseInt(k.substring(2))));
		out.putAll(pages);
		return out;
	}

	/** For the self-test. */
	public static void rememberForTest(String key, List<ItemStack> items) {
		pages.put(key, items);
	}

	/** For the self-test. */
	public static int remembered() {
		return pages.size();
	}
}
