package com.sbrat.feature.money;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Icon;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.data.CraftBook;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.data.Recipes;
import com.sbrat.feature.item.Accessories;
import com.sbrat.feature.item.RecipeBrowserScreen;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tools › Money: craft flips, what to upgrade next, the accessories you're missing and your price alerts, each as one
 * list. Click an item to open its recipe.
 */
public final class MoneyScreen extends Screen {
	public enum Tab {
		FLIPS("Craft flips", "Parts", "Sells for", "Profit", "Sales/day"),
		UPGRADES("Upgrades", "Cost", "You get", "Per power"),
		ACCESSORIES("Accessories", "Cost", "Power"),
		ALERTS("Price alerts", "Alert", "Now");

		final String label;
		final String[] columns;

		Tab(String label, String... columns) {
			this.label = label;
			this.columns = columns;
		}
	}

	/** One line of the list. {@code note} is gray behind the name; {@code cells} go under the tab's columns. */
	private record Row(String icon, String name, String note, String[] cells, int lastColor, List<Component> tip, Runnable click, Runnable remove) {}

	private static final int PAD = 10, ROW = 20, CELL = 58, FOOTER = 32;

	private final Screen parent;
	private Tab tab;
	private int x0, y0, w, h;
	private double scroll;
	private List<Row> rows = List.of();
	private String empty = "", emptyHelp = "", foot = "", message = "";
	private int messageColor = Theme.MUTED;
	private CraftFlips.Sort sort = CraftFlips.Sort.BEST;
	private EditBox item, price;
	private int age;
	private final Map<String, ItemStack> icons = new HashMap<>();

	public MoneyScreen(Screen parent, Tab tab) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Money"));
		this.parent = parent;
		this.tab = tab;
	}

	@Override
	protected void init() {
		if (ItemRepo.count() == 0) ItemRepo.load();
		if (Prices.bazaarCount() == 0) Prices.refreshBazaar();
		if (Prices.binCount() == 0) Prices.refreshBins();
		w = Math.min(width - 16, 470);
		h = Math.min(height - 16, 300);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typedItem = item == null ? "" : item.getValue(), typedPrice = price == null ? "" : price.getValue();
		item = price = null;
		if (tab == Tab.ALERTS) {
			int priceX = addRect(false)[0] - 4 - 64;
			item = field(x0 + PAD, priceX - 4 - x0 - PAD, "Item name", 60, typedItem);
			price = field(priceX, 64, "Price (5m)", 16, typedPrice);
		}
		if (tab == Tab.UPGRADES || tab == Tab.ACCESSORIES) Upgrades.loadProfile();
		refresh();
	}

	private EditBox field(int x, int fw, String hint, int max, String value) {
		EditBox b = new Ui.Field(font, x, y0 + Ui.HEADER + 20, fw, 18, Component.literal(hint));
		b.setHint(Ui.hint(hint));
		b.setMaxLength(max);
		b.setValue(value);
		return addRenderableWidget(b);
	}

	@Override
	public void tick() {
		// Prices, auction sales and your profile come in while the screen is open
		if (++age % 20 == 0) refresh();
	}

	// ---------------------------------------------------------------- what's in the list

	private void refresh() {
		empty = emptyHelp = foot = "";
		if (tab != Tab.ALERTS && (Prices.bazaarCount() == 0 || Prices.binCount() == 0)) {
			rows = List.of();
			empty = "Loading prices";
			emptyHelp = "This takes a few seconds the first time.";
			return;
		}
		rows = switch (tab) {
			case FLIPS -> flips();
			case UPGRADES -> upgrades();
			case ACCESSORIES -> accessories();
			case ALERTS -> alerts();
		};
	}

	private List<Row> flips() {
		CraftFlips.Result r = CraftFlips.find(sort);
		foot = r.checked() < r.toCheck() ? "Checking auction sales: " + r.checked() + " of " + r.toCheck() : "After tax. Click an item for its recipe.";
		empty = "Nothing sells for more than its parts right now";
		emptyHelp = "Prices change all day, so look again later.";
		List<Row> out = new ArrayList<>();
		for (CraftFlips.Flip f : r.flips()) {
			List<Component> tip = parts(f.way(), 1);
			tip.add(line("Sells for " + Numbers.coins(f.sale()) + " after tax on the " + (f.bazaar() ? "bazaar" : "auction house"), ChatFormatting.GRAY));
			tip.add(line("Profit " + Numbers.coins(f.profit()) + " (" + Math.round(f.back() * 100) + "%)", ChatFormatting.GREEN));
			out.add(new Row(f.id(), ItemRepo.displayName(f.id()), f.way().forge() ? "Forge " + Numbers.duration(f.way().seconds() * 1000) : "",
					new String[]{Numbers.coins(f.cost()), Numbers.coins(f.sale()), "+" + Numbers.coins(f.profit()), Numbers.coins(f.perDay())},
					Theme.MUTED, tip, () -> recipe(f.id()), null));
		}
		return out;
	}

	private List<Row> upgrades() {
		List<Accessories.Owned> bag = Upgrades.bag();
		List<Row> out = new ArrayList<>();
		for (Upgrades.Skill s : Upgrades.skills()) {
			String what = Numbers.full(s.amount()) + " " + ItemRepo.displayName(s.item());
			boolean brew = s.name().equals("Alchemy");
			List<Component> tip = new ArrayList<>();
			tip.add(line((brew ? "Brew " : "Craft ") + what, ChatFormatting.WHITE));
			tip.add(line(brew ? "Each one brews 3 Awkward Potions." : "Buy the parts on the bazaar and sell what you made there.", ChatFormatting.GRAY));
			tip.add(line(Numbers.coins(s.xp()) + " XP, without any Wisdom", ChatFormatting.GRAY));
			if (s.cost() < 0) tip.add(line("You'd even make about " + Numbers.coins(-s.cost()), ChatFormatting.GREEN));
			out.add(new Row(s.item(), s.level() < 0 ? s.name() + " XP" : s.name() + " " + (s.level() + 1), (brew ? "brew " : "craft ") + what,
					new String[]{s.cost() < 0 ? "free" : Numbers.coins(s.cost()),
							s.level() < 0 ? "100K XP" : "+1 level", ""}, Theme.MUTED, tip, () -> recipe(s.item()), null));
		}
		if (bag.isEmpty()) {
			foot = "Open every page of your Accessory Bag to see accessories here";
		} else {
			record Ranked(double perPower, Row row) {}
			List<Ranked> ranked = new ArrayList<>();
			for (Upgrades.Buy b : Upgrades.bestPower(bag)) ranked.add(new Ranked(b.perPower(), buy(b, true)));
			for (Upgrades.Recomb r : Upgrades.recombs(bag, Recipes.buyPrice("RECOMBOBULATOR_3000"))) {
				List<Component> tip = new ArrayList<>();
				tip.add(line("Recombobulate one of these:", ChatFormatting.WHITE));
				for (String id : r.ids().subList(0, Math.min(12, r.ids().size()))) tip.add(line(ItemRepo.displayName(id), ChatFormatting.GRAY));
				if (r.ids().size() > 12) tip.add(line("and " + (r.ids().size() - 12) + " more", ChatFormatting.DARK_GRAY));
				ranked.add(new Ranked(r.perPower(), new Row("RECOMBOBULATOR_3000", "Recombobulate " + (r.ids().size() == 1 ? ItemRepo.displayName(r.ids().getFirst())
						: "a " + word(r.from()) + " accessory"), r.ids().size() == 1 ? "" : "you have " + r.ids().size(),
						new String[]{Numbers.coins(r.cost()), "+" + r.gain() + " power", Numbers.coins(r.perPower())}, Theme.GOOD, tip, null, null)));
			}
			ranked.sort(java.util.Comparator.comparingDouble(Ranked::perPower));
			for (Ranked r : ranked) out.add(r.row());
			foot = seen();
		}
		empty = "Nothing to upgrade";
		emptyHelp = Upgrades.problem();
		return out;
	}

	private List<Row> accessories() {
		List<Accessories.Owned> bag = Upgrades.bag();
		if (bag.isEmpty()) {
			empty = "SB-Rat hasn't seen your accessories yet";
			emptyHelp = "Open every page of your Accessory Bag once.";
			return List.of();
		}
		empty = "You have every accessory that's for sale";
		List<Row> out = new ArrayList<>();
		for (Upgrades.Buy b : Upgrades.missing(bag)) out.add(buy(b, false));
		foot = seen();
		return out;
	}

	private static String seen() {
		int[] pages = Accessories.pages();
		if (pages[0] == 0) return "From your profile. Open your Accessory Bag for what's in it now.";
		return pages[0] < pages[1] ? "Seen " + pages[0] + " of " + pages[1] + " Accessory Bag pages. Open the others too." : "Click an accessory for its recipe";
	}

	private Row buy(Upgrades.Buy b, boolean perPower) {
		String id = b.accessory().id();
		List<Component> tip;
		if (b.craft() != null) {
			tip = parts(b.craft(), b.craft().makes());
		} else {
			tip = new ArrayList<>();
			tip.add(line(ItemRepo.displayName(id), ChatFormatting.WHITE));
			tip.add(line("Buy it for " + Numbers.coins(b.cost()), ChatFormatting.GRAY));
		}
		if (b.replaces() != null) tip.add(line("Better than your " + ItemRepo.displayName(b.replaces().id()), ChatFormatting.GRAY));
		String[] cells = perPower ? new String[]{Numbers.coins(b.cost()), "+" + b.gain() + " power", Numbers.coins(b.perPower())}
				: new String[]{Numbers.coins(b.cost()), "+" + b.gain()};
		return new Row(id, ItemRepo.displayName(id), b.craft() == null ? "" : b.craft().forge() ? "forge it" : "craft it", cells, Theme.GOOD, tip, () -> recipe(id), null);
	}

	private List<Row> alerts() {
		List<Row> out = new ArrayList<>();
		for (SkyToolsConfig.PriceAlert a : SkyToolsConfig.get().items.priceAlertList) {
			double now = PriceAlerts.now(a.id, a.above);
			out.add(new Row(a.id, a.name, a.reached ? "reached" : "", new String[]{(a.above ? "above " : "below ") + Numbers.coins(a.price),
					Double.isNaN(now) ? "no price" : Numbers.coins(now)}, a.reached ? Theme.GOOD : Theme.TEXT, List.of(), null, () -> PriceAlerts.remove(a)));
		}
		empty = "No price alerts yet";
		emptyHelp = "Type an item and a price above, or hold an item and use /sbr alert below 5m.";
		foot = SkyToolsConfig.get().items.priceAlerts ? "Checked while you're on SkyBlock" : "Price alerts are off (Settings › Prices › Price alerts)";
		return out;
	}

	/** "32x Enchanted Sugar: 12K" for each part of {@code of} items' worth of crafting, and what it needs. */
	private static List<Component> parts(CraftBook.Way way, int of) {
		List<Component> tip = new ArrayList<>();
		tip.add(line(ItemRepo.displayName(way.id()) + (way.makes() > 1 ? " (makes " + way.makes() + ")" : ""), ChatFormatting.WHITE));
		way.parts().forEach((id, n) -> {
			double each = Recipes.buyPrice(id);
			tip.add(line((Recipes.COINS.equals(id) ? "" : Numbers.full(n) + "x ") + ItemRepo.displayName(id) + ": " + Numbers.coins(each * n), ChatFormatting.GRAY));
		});
		if (!way.need().isEmpty()) tip.add(line("Needs " + way.need(), ChatFormatting.YELLOW));
		return tip;
	}

	private static Component line(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color);
	}

	private static String word(String rarity) {
		return rarity.charAt(0) + rarity.substring(1).toLowerCase(java.util.Locale.ROOT);
	}

	private void recipe(String id) {
		minecraft.setScreenAndShow(new RecipeBrowserScreen(this, "", id));
	}

	// ---------------------------------------------------------------- layout

	private int[] closeRect() { return new int[]{x0 + w - 21, y0 + 5, 16, 16}; }

	private int[] tabRect(Tab t) {
		int x = x0 + PAD;
		for (Tab o : Tab.values()) {
			int tw = font.width(o.label) + 14;
			if (o == t) return new int[]{x, y0 + Ui.HEADER, tw, 16};
			x += tw + 2;
		}
		return new int[4];
	}

	/** Craft flips: the ways to sort, right to left in the footer. */
	private int[] sortRect(CraftFlips.Sort s) { return new int[]{x0 + w - PAD - (CraftFlips.Sort.values().length - s.ordinal()) * 44, footY(), 42, 16}; }
	private int[] sellRect() { int[] first = sortRect(CraftFlips.Sort.BEST); return new int[]{first[0] - 4 - 66, footY(), 66, 16}; }
	private int[] addRect(boolean above) { return new int[]{x0 + w - PAD - (above ? 44 : 44 + 4 + 44), y0 + Ui.HEADER + 20, 44, 18}; }

	private int footY() { return y0 + h - 24; }
	private int listTop() { return y0 + Ui.HEADER + (tab == Tab.ALERTS ? 58 : 35); }
	private int listBottom() { return y0 + h - FOOTER; }
	private int rowW() { return w - PAD * 2 - (maxScroll() > 0 ? 7 : 0); }
	private int maxScroll() { return Math.max(0, rows.size() * ROW - (listBottom() - listTop())); }
	/** Where a column's text ends. */
	private int columnRight(int i) { return x0 + PAD + rowW() - (tab == Tab.ALERTS ? 20 : 4) - (tab.columns.length - 1 - i) * (tab == Tab.ALERTS ? CELL + 14 : CELL); }

	private Row rowAt(double mx, double my) {
		if (mx < x0 + PAD || mx >= x0 + PAD + rowW() || my < listTop() || my >= listBottom()) return null;
		int i = (int) ((my - listTop() + scroll) / ROW);
		return i >= 0 && i < rows.size() ? rows.get(i) : null;
	}

	private int[] removeRect(int y) { return new int[]{x0 + PAD + rowW() - 16, y + 3, 14, 13}; }

	// ---------------------------------------------------------------- drawing

	private ItemStack icon(String id) {
		if (ItemRepo.count() == 0 || minecraft.level == null) return LegacyItems.icon(id); // a placeholder, so not remembered
		return icons.computeIfAbsent(id, LegacyItems::icon);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		Theme.window(g, x0, y0, w, h);
		Ui.header(g, "Money", x0 + PAD, y0);
		Ui.button(g, closeRect(), Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(closeRect(), mx, my));
		for (Tab t : Tab.values()) Ui.tab(g, tabRect(t), t.label, t == tab, Ui.in(tabRect(t), mx, my));
		int top = listTop(), bottom = listBottom();
		if (!rows.isEmpty()) for (int i = 0; i < tab.columns.length; i++) Ui.right(g, tab.columns[i], columnRight(i), top - 11, Theme.FAINT);
		if (tab == Tab.ALERTS) {
			Ui.button(g, addRect(false), "Below", Ui.Kind.NEUTRAL, true, Ui.in(addRect(false), mx, my));
			Ui.button(g, addRect(true), "Above", Ui.Kind.NEUTRAL, true, Ui.in(addRect(true), mx, my));
		}

		Row over = rowAt(mx, my);
		g.enableScissor(x0 + 1, top, x0 + w - 1, bottom);
		if (rows.isEmpty()) Ui.empty(g, empty, emptyHelp, x0 + PAD, top + 6, w - PAD * 2);
		int y = top - (int) scroll;
		for (Row r : rows) {
			if (y + ROW > top && y < bottom) row(g, r, y, r == over, mx, my);
			y += ROW;
		}
		g.disableScissor();
		Ui.scrollbar(g, x0 + w - PAD - Ui.SCROLLBAR, top, bottom - top, scroll, maxScroll());

		int footEnd = x0 + w - PAD;
		if (tab == Tab.FLIPS) {
			for (CraftFlips.Sort s : CraftFlips.Sort.values()) Ui.tab(g, sortRect(s), s.label, s == sort, Ui.in(sortRect(s), mx, my));
			Ui.button(g, sellRect(), SkyToolsConfig.get().items.flipSellOffer ? "Sell offer" : "Sell now", Ui.Kind.NEUTRAL, true, Ui.in(sellRect(), mx, my));
			footEnd = sellRect()[0] - 6;
		}
		Ui.left(g, Ui.fit(message.isEmpty() ? foot : message, footEnd - x0 - PAD), x0 + PAD, footY(), 16, message.isEmpty() ? Theme.FAINT : messageColor);
		super.extractRenderState(g, mx, my, delta);

		if (over != null && !over.tip().isEmpty()) {
			List<FormattedCharSequence> tip = new ArrayList<>();
			for (Component c : over.tip()) tip.add(c.getVisualOrderText());
			g.setTooltipForNextFrame(font, tip, mx, my);
		} else if (tab == Tab.FLIPS && Ui.in(sellRect(), mx, my)) {
			g.setTooltipForNextFrame(font, font.split(Component.literal("How you sell on the bazaar: right away to the highest buy order, or with a sell offer, which gets more but takes longer."), 200), mx, my);
		}
	}

	private void row(GuiGraphicsExtractor g, Row r, int y, boolean hover, int mx, int my) {
		int x = x0 + PAD, rw = rowW();
		if (hover) Theme.panel(g, x, y, rw, ROW - 1, Theme.ROW);
		else g.fill(x + 2, y + ROW - 1, x + rw - 2, y + ROW, Theme.withAlpha(Theme.LINE, 0x90));
		g.item(icon(r.icon()), x + 2, y + 1);
		int room = columnRight(0) - (tab == Tab.ALERTS ? CELL + 14 : CELL) + 4 - (x + 23);
		ItemRepo.Info info = ItemRepo.get(r.icon());
		int color = info == null || !info.name().equals(r.name()) ? -1 : SkyblockItems.rarityColor(info.tier());
		String name = Ui.fit(r.name(), room);
		Ui.left(g, name, x + 23, y, ROW - 1, color < 0 ? Theme.TEXT : 0xFF000000 | color);
		int left = room - font.width(name) - 6;
		if (!r.note().isEmpty() && left > 24) Ui.left(g, Ui.fit(r.note(), left), x + 23 + font.width(name) + 6, y, ROW - 1, Theme.FAINT);
		for (int i = 0; i < r.cells().length; i++) {
			boolean last = i == r.cells().length - 1, profit = tab == Tab.FLIPS && i == 2;
			int c = profit ? Theme.GOOD : last ? r.lastColor() : Theme.TEXT;
			Ui.left(g, r.cells()[i], columnRight(i) - font.width(r.cells()[i]), y, ROW - 1, c);
		}
		if (r.remove() != null) Ui.button(g, removeRect(y), Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(removeRect(y), mx, my));
	}

	// ---------------------------------------------------------------- input

	private void clickSound() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	public void show(Tab t) {
		tab = t;
		scroll = 0;
		message = "";
		init(width, height);
	}

	public Tab tab() {
		return tab;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if (super.mouseClicked(event, doubleClick)) return true;
		setFocused(null);
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		if (Ui.in(closeRect(), mx, my)) {
			clickSound();
			onClose();
			return true;
		}
		for (Tab t : Tab.values()) {
			if (Ui.in(tabRect(t), mx, my)) {
				clickSound();
				show(t);
				return true;
			}
		}
		if (tab == Tab.FLIPS) {
			for (CraftFlips.Sort s : CraftFlips.Sort.values()) {
				if (!Ui.in(sortRect(s), mx, my)) continue;
				clickSound();
				sort = s;
				scroll = 0;
				refresh();
				return true;
			}
			if (Ui.in(sellRect(), mx, my)) {
				clickSound();
				SkyToolsConfig.get().items.flipSellOffer ^= true;
				SkyToolsConfig.save();
				refresh();
				return true;
			}
		}
		if (tab == Tab.ALERTS) {
			for (boolean above : new boolean[]{false, true}) {
				if (!Ui.in(addRect(above), mx, my)) continue;
				clickSound();
				addAlert(above);
				return true;
			}
		}
		Row r = rowAt(mx, my);
		if (r == null) return false;
		int y = listTop() - (int) scroll + rows.indexOf(r) * ROW;
		if (r.remove() != null) {
			if (!Ui.in(removeRect(y), mx, my)) return false;
			clickSound();
			r.remove().run();
			message = "Removed the alert for " + r.name() + ".";
			messageColor = Theme.MUTED;
			refresh();
			return true;
		}
		if (r.click() == null) return false;
		clickSound();
		r.click().run();
		return true;
	}

	private void addAlert(boolean above) {
		double p = Numbers.parse(price.getValue());
		messageColor = Theme.BAD;
		if (item.getValue().isBlank()) {
			message = "Type an item name first.";
		} else if (!(p > 0)) {
			message = "Type a price, like 500k or 1.2m.";
		} else {
			PriceAlerts.Added added = PriceAlerts.add(item.getValue().trim(), above, p);
			message = added.text();
			if (added.ok()) {
				messageColor = Theme.GOOD;
				item.setValue("");
				price.setValue("");
			}
			refresh();
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - dy * ROW * 2));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (tab == Tab.ALERTS && (event.key() == Keys.KEY_RETURN || event.key() == Keys.KEY_NUMPADENTER) && (item.isFocused() || price.isFocused())) {
			// Enter goes by today's price: a target under it is a "below" alert
			double p = Numbers.parse(price.getValue());
			String name = item.getValue().trim(), id = ItemRepo.idByName(name);
			if (id.isEmpty()) id = com.sbrat.data.ExtraItems.idByName(name);
			double now = id.isEmpty() ? Double.NaN : PriceAlerts.now(com.sbrat.data.ExtraItems.marketId(id), false);
			addAlert(p > now);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}
}
