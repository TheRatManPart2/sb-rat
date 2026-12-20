package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.Calc;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A search + calculator bar right above every chest and inventory. Type to search: items that don't match
 * (by name or lore) are dimmed, and the search carries over as you open the next chest. Type maths instead
 * ("1.5m*64 - 20k") and it shows the answer; Enter copies it. Ctrl+F jumps to the bar.
 */
public final class InventorySearch {
	/** Digits, k/m/b/t, operators and brackets only — and at least one operator — means "calculate". */
	private static final Pattern MATH = Pattern.compile("^[\\d.,\\s()kmbtKMBT]*[\\d)kmbtKMBT]\\s*[-+*/^%x][\\d.,\\s()+\\-*/^%xkmbtKMBT]+$");
	private static final long KEEP_QUERY_MS = 15_000;

	private static String query = "";
	private static long lastClosedAt;

	private InventorySearch() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen) return;
			if (!SkyToolsConfig.get().items.inventorySearch) return;
			if (System.currentTimeMillis() - lastClosedAt > KEEP_QUERY_MS) query = "";

			ContainerScreenAccessor acc = (ContainerScreenAccessor) container;
			SearchBar bar = new SearchBar(mc.font, () -> place(acc.sbrat$left(), acc.sbrat$top(), acc.sbrat$imageWidth(), acc.sbrat$imageHeight(), container.height));
			bar.setValue(query);
			bar.setResponder(text -> query = text);
			Screens.getWidgets(screen).add(bar);

			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F && event.hasControlDown()) {
					s.setFocused(bar);
					bar.setFocused(true);
					return false;
				}
				if (!bar.isFocused()) return true;
				if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
					bar.setFocused(false);
					s.setFocused(null);
					return false;
				}
				if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
					Double v = calculate(bar.getValue());
					if (v != null) mc.keyboardHandler.setClipboard(plainNumber(v));
					return false;
				}
				// Every other key goes to the bar, so typing "e" doesn't close the inventory.
				bar.keyPressed(event);
				return false;
			});
			ScreenEvents.remove(screen).register(s -> lastClosedAt = System.currentTimeMillis());
		});
	}

	/**
	 * Where the bar's box goes for an inventory at (left, top) of this size: {x, y, width}. Centred on the
	 * inventory, right above it if there's room, otherwise right below. Public for the self-test.
	 */
	public static int[] place(int left, int top, int imageWidth, int imageHeight, int screenHeight) {
		int w = Math.min(imageWidth, 176) - 12;
		int x = left + (imageWidth - w) / 2;
		int y = top >= 20 ? top - 18 : Math.min(screenHeight - 18, top + imageHeight + 2);
		return new int[]{x, y, w};
	}

	/** True while a search (not a calculation) is typed: items get dimmed. */
	public static boolean active() {
		return !query.isBlank() && calculate(query) == null && com.sbrat.util.EasterEgg.reply(query) == null;
	}

	public static boolean matches(ItemStack stack) {
		String q = query.toLowerCase(Locale.ROOT).trim();
		if (q.isEmpty()) return true;
		if (SkyblockItems.name(stack).toLowerCase(Locale.ROOT).contains(q)) return true;
		for (String line : SkyblockItems.lore(stack)) {
			if (line.toLowerCase(Locale.ROOT).contains(q)) return true;
		}
		return false;
	}

	/** The answer if {@code text} is maths ("1.5m*64"), otherwise null. Public for the self-test. */
	public static Double calculate(String text) {
		String t = text == null ? "" : text.trim();
		if (t.startsWith("=")) t = t.substring(1).trim();
		else if (!MATH.matcher(t).matches()) return null;
		if (t.isEmpty()) return null;
		try {
			double v = Calc.eval(t.replace('x', '*').replace('X', '*'));
			return Double.isFinite(v) ? v : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static String plainNumber(double v) {
		return v == Math.rint(v) && Math.abs(v) < 1e15 ? String.format(Locale.ROOT, "%.0f", v)
				: String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
	}

	/** The bar itself: a dark rounded field with a ⌕ icon, and the answer on the right when it's maths. */
	/** Bar hints, longest first; the bar shows the longest one that fits. Public for the self-test. */
	public static final String[] HINTS = {"Search or do maths", "Search or maths", "Search"};

	/** Which hint shows on a bar this wide. Public for the self-test. */
	public static String hint(Font font, int width) {
		return SearchBar.hintFor(font, width);
	}

	private static final class SearchBar extends EditBox {
		/** Room for the ⌕ icon on the left and the ✕ (clear) on the right. */
		private static final int LEFT = 14, RIGHT = 4 + com.sbrat.core.SearchClear.SPACE;
		private final Font font;
		private final java.util.function.Supplier<int[]> box;

		SearchBar(Font font, java.util.function.Supplier<int[]> box) {
			super(font, 0, 0, 10, 8, Component.literal("Search"));
			this.font = font;
			this.box = box;
			setBordered(false);
			setMaxLength(80);
			setTextColor(Theme.TEXT);
			follow();
			setHint(Component.literal(hintFor(font, getWidth())).withStyle(ChatFormatting.DARK_GRAY));
		}

		/** Keeps the bar centred on the inventory, even when the recipe book slides it over. */
		private void follow() {
			int[] b = box.get();
			setX(b[0] + LEFT);
			setY(b[1] + 4);
			setWidth(b[2] - LEFT - RIGHT);
		}

		/** The longest hint that fits the bar, so it's never cut off. */
		static String hintFor(Font font, int width) {
			for (String h : HINTS) {
				if (font.width(h) <= width - 2) return h;
			}
			return HINTS[HINTS.length - 1];
		}

		private int[] clearRect() {
			return com.sbrat.core.SearchClear.rect(getX() - LEFT, getY() - 4, getWidth() + LEFT + RIGHT, 16);
		}

		/**
		 * The whole dark box counts as the bar, not just the text part. Screens only pass a click to the widget
		 * under the mouse, so without this a click on the ✕ (or the ⌕) never reached the bar.
		 */
		@Override
		public boolean isMouseOver(double mx, double my) {
			int bx = getX() - LEFT, by = getY() - 4, bw = getWidth() + LEFT + RIGHT;
			return visible && mx >= bx && mx < bx + bw && my >= by && my < by + 16;
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
			if (com.sbrat.core.SearchClear.clicked(this, clearRect(), event)) {
				setValue("");
				setFocused(true);
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
			follow();
			int bx = getX() - LEFT, by = getY() - 4, bw = getWidth() + LEFT + RIGHT, bh = 16;
			Theme.panel(g, bx, by, bw, bh, isFocused() ? 0xF01E1E2C : 0xE0141420);
			Theme.outline(g, bx, by, bw, bh, isFocused() ? Theme.withAlpha(Theme.ACCENT, 0xCC) : 0x30FFFFFF);
			g.text(font, "⌕", bx + (LEFT - font.width("⌕")) / 2, getY(), isFocused() ? Theme.ACCENT : Theme.FAINT, false);
			com.sbrat.core.SearchClear.draw(g, font, clearRect(), mx, my, 0, !getValue().isEmpty());
			Double answer = calculate(getValue());
			String easterEggReply = com.sbrat.util.EasterEgg.reply(getValue());
			if (easterEggReply != null) {
				int answerWidth = font.width(easterEggReply);
				Theme.panel(g, bx + bw + 3, by, answerWidth + 10, bh, 0xF01E1E2C);
				Theme.outline(g, bx + bw + 3, by, answerWidth + 10, bh, Theme.withAlpha(Theme.ACCENT, 0xCC));
				g.text(font, easterEggReply, bx + bw + 8, getY(), Theme.ACCENT, false);
			} else if (answer != null) {
				String a = "= " + Numbers.coins(answer);
				int aw = font.width(a);
				Theme.panel(g, bx + bw + 3, by, aw + 10, bh, 0xF0151F18);
				Theme.outline(g, bx + bw + 3, by, aw + 10, bh, Theme.withAlpha(Theme.GOOD, 0x99));
				g.text(font, a, bx + bw + 8, getY(), Theme.GOOD, false);
			}
			super.extractWidgetRenderState(g, mx, my, delta);
		}
	}
}
