package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.RichText;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.core.Theme;
import com.sbrat.data.ItemValue;
import com.sbrat.data.Prices;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Next to a trade with another player: what each side's offer is worth, and how even the trade is. */
public final class TradeValue {
	/** Everything with this name in one offer. A value of NaN means no known price. */
	public record Offered(String name, double amount, double value, List<Integer> slots) {}

	/** One line of the box, and the slots it lights up when you point at it. */
	public record Line(String text, List<Integer> slots) {}

	private static final String COINS = "Coins";

	private static List<Line> cached = List.of();
	/** The menu the box was worked out for, so a new trade never shows the last one's. */
	private static java.lang.ref.WeakReference<Object> cachedMenu = new java.lang.ref.WeakReference<>(null);
	private static long cachedAt;

	private TradeValue() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || !isTrade(screen.getTitle())) return;
			ScreenOverlays.add(screen, (s, g, mouseX, mouseY, delta) -> draw(container, g, mouseX, mouseY));
		});
	}

	static boolean isTrade(Component title) {
		return !TradeMath.partner(Text.strip(title)).isEmpty();
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!SkyToolsConfig.get().items.tradeValue || !SkyblockState.inSkyblock()) return;
		long now = System.currentTimeMillis();
		if (now - cachedAt > 250 || cachedMenu.get() != screen.getMenu()) {
			cachedMenu = new java.lang.ref.WeakReference<>(screen.getMenu());
			cached = read(screen);
			cachedAt = now;
		}
		List<Line> lines = cached;
		if (lines.isEmpty()) return;

		Font font = Minecraft.getInstance().font;
		int width = 0;
		for (Line l : lines) width = Math.max(width, font.width(l.text()));
		var acc = (ContainerScreenAccessor) screen;
		int left = acc.sbrat$left(), right = left + acc.sbrat$imageWidth();
		// past the inventory buttons on that side; a side without any is better
		int buttonsLeft = QuickNav.reach("Left"), buttonsRight = QuickNav.reach("Right");
		boolean leftSide = buttonsRight > 0 && buttonsLeft == 0 || right + buttonsRight + 8 + width + 6 > screen.width;
		int x = leftSide ? Math.max(6, left - buttonsLeft - width - 12) : right + buttonsRight + 8;
		int y = Math.max(3, Math.min(acc.sbrat$top(), screen.height - lines.size() * 10 - 6));
		Theme.hudBox(g, x - 4, y - 3, width + 8, lines.size() * 10 + 6);
		for (Line l : lines) {
			if (!l.slots().isEmpty() && mouseX >= x - 4 && mouseX < x + width + 4 && mouseY >= y - 1 && mouseY < y + 9) {
				g.fill(x - 3, y - 1, x + width + 3, y + 9, 0x30FFFFFF);
				ChestValue.highlight(screen, g, acc, l.slots());
			}
			RichText.draw(g, Component.literal(l.text()), x, y, 0xFFFFFFFF, false);
			y += 10;
		}
	}

	private static List<Line> read(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return List.of();
		List<Slot> slots = screen.getMenu().slots;
		int menuSlots = 0;
		for (Slot s : slots) if (s.container != mc.player.getInventory()) menuSlots++;
		Map<String, Offered> yours = new LinkedHashMap<>(), theirs = new LinkedHashMap<>();
		boolean pets = false;
		for (int i = 0; i < menuSlots; i++) {
			TradeMath.Side side = TradeMath.side(i, menuSlots);
			ItemStack stack = slots.get(i).getItem();
			if (side == TradeMath.Side.NONE || stack.isEmpty()) continue;
			String name = SkyblockItems.name(stack).trim();
			String id = SkyblockItems.skyblockId(stack);
			double coins = id.isEmpty() ? TradeMath.coins(name, SkyblockItems.lore(stack)) : Double.NaN;
			if (id.isEmpty() && Double.isNaN(coins)) continue; // glass and other menu items
			boolean isCoins = !Double.isNaN(coins);
			pets |= id.equals("PET");
			Offered one = isCoins ? new Offered(COINS, 1, coins, List.of(i))
					: new Offered(name, stack.getCount(), worth(stack), List.of(i));
			(side == TradeMath.Side.YOURS ? yours : theirs).merge(one.name(), one, TradeValue::join);
		}
		return lines(List.copyOf(yours.values()), List.copyOf(theirs.values()), pets, SkyToolsConfig.get().items.chestValueTopItems);
	}

	private static Offered join(Offered a, Offered b) {
		List<Integer> slots = new ArrayList<>(a.slots());
		slots.addAll(b.slots());
		return new Offered(a.name(), a.amount() + b.amount(), a.value() + b.value(), slots); // one "?" makes it all "?"
	}

	/** An item's price with what's on it (enchants, stars, gems...), or NaN if it has none. */
	private static double worth(ItemStack stack) {
		String id = SkyblockItems.priceId(stack);
		double each = Prices.value(id);
		if (stack.getCount() > 1) return each * stack.getCount();
		double extras = ItemValue.estimate(SkyblockItems.customData(stack), id).extras();
		// A book with several enchants has no price of its own: it's worth its enchants.
		if (Double.isNaN(each)) return id.equals("ENCHANTED_BOOK") && extras > 0 ? extras : Double.NaN;
		return each + extras;
	}

	/** The box: each side's total and most valuable offers, then how even it is. Public for the self-test. */
	public static List<Line> lines(List<Offered> yours, List<Offered> theirs, boolean pets, int top) {
		if (yours.isEmpty() && theirs.isEmpty()) return List.of();
		List<Line> out = new ArrayList<>();
		addSide(out, "You give: ", yours, top);
		addSide(out, "You get: ", theirs, top);
		boolean unknown = yours.stream().anyMatch(o -> Double.isNaN(o.value())) || theirs.stream().anyMatch(o -> Double.isNaN(o.value()));
		out.add(new Line(TradeMath.verdict(total(yours), total(theirs), unknown), List.of()));
		if (pets) out.add(new Line("§8Pets: lowest BIN, any level", List.of()));
		return out;
	}

	private static double total(List<Offered> side) {
		return side.stream().mapToDouble(Offered::value).filter(v -> !Double.isNaN(v)).sum();
	}

	private static void addSide(List<Line> out, String label, List<Offered> side, int top) {
		out.add(new Line("§6" + label + "§e" + Numbers.coins(total(side)), side.stream().flatMap(o -> o.slots().stream()).toList()));
		List<Offered> sorted = new ArrayList<>(side);
		// Things without a price come first, so the list never hides them.
		sorted.sort(Comparator.comparingDouble((Offered o) -> Double.isNaN(o.value()) ? Double.POSITIVE_INFINITY : o.value()).reversed());
		for (Offered o : sorted.subList(0, Math.min(top, sorted.size()))) {
			String text = o.name().equals(COINS) ? "§7Coins §6" + Numbers.full(o.value())
					: Double.isNaN(o.value()) ? "§7" + o.name() + (o.amount() > 1 ? " §8x" + Numbers.full(o.amount()) : "") + " §c?"
					: ChestValue.line(o.name(), o.amount(), o.value());
			out.add(new Line(" " + text, o.slots()));
		}
		if (top > 0 && sorted.size() > top) out.add(new Line(" §8+" + (sorted.size() - top) + " more", List.of()));
	}
}
