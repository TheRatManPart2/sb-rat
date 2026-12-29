package com.sbrat.feature.money;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.config.SkyToolsConfig.PriceAlert;
import com.sbrat.core.Notify;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Price alerts: a ping when an item's price goes below or above what you picked. "Below" looks at what buying one
 * costs, "above" at what selling one gets you. Checked whenever prices are downloaded.
 */
public final class PriceAlerts {
	public static final int MAX = 30;
	/** How far back the price has to come before an alert can go off again, so one that hovers there doesn't spam. */
	private static final double BACK = 0.03;
	private static final Pattern INPUT = Pattern.compile("^(?:(.+?)\\s+)?(below|under|<|above|over|>)\\s*([\\d.,]+[kmbt]?)$", Pattern.CASE_INSENSITIVE);

	/** What was typed: an item name (empty for the held item), which side and the price. */
	public record Parsed(String item, boolean above, double price) {}

	/** Whether an alert was added, and what to tell the player. */
	public record Added(boolean ok, String text) {}

	private static long checkedAt;

	private PriceAlerts() {}

	private static List<PriceAlert> list() {
		return SkyToolsConfig.get().items.priceAlertList;
	}

	/** "Hyperion below 900m", or null. Public for the tests. */
	public static Parsed parse(String input) {
		Matcher m = INPUT.matcher(input.trim());
		if (!m.matches()) return null;
		double price = Numbers.parse(m.group(3));
		if (!(price > 0)) return null;
		String side = m.group(2).toLowerCase(java.util.Locale.ROOT);
		return new Parsed(m.group(1) == null ? "" : m.group(1).trim(), side.equals("above") || side.equals("over") || side.equals(">"), price);
	}

	/** /sbr alert [item] below|above price. */
	public static void command(String input) {
		Parsed p = parse(input);
		if (p == null) {
			Notify.chat("Try /sbr alert Hyperion below 900m, or hold an item and type /sbr alert above 5m.");
			return;
		}
		if (p.item().isEmpty()) {
			var player = Minecraft.getInstance().player;
			ItemStack held = player == null ? ItemStack.EMPTY : player.getMainHandItem();
			String id = SkyblockItems.priceId(held);
			Notify.chat(id.isEmpty() ? "Hold a SkyBlock item, or type its name first: /sbr alert Hyperion below 900m."
					: add(id, SkyblockItems.name(held).replaceFirst("^\\[Lvl \\d+] ", ""), p.above(), p.price()).text());
		} else {
			Notify.chat(add(p.item(), p.above(), p.price()).text());
		}
	}

	/** Adds an alert for an item by name. */
	public static Added add(String name, boolean above, double price) {
		String id = ItemRepo.idByName(name);
		if (id.isEmpty()) id = ExtraItems.idByName(name);
		if (id.isEmpty() && !Double.isNaN(now(name.toUpperCase(java.util.Locale.ROOT), above))) id = name.toUpperCase(java.util.Locale.ROOT);
		if (id.isEmpty()) {
			List<ItemRepo.Info> close = ItemRepo.search(name, 1);
			return new Added(false, "No item is called \"" + name + "\"." + (close.isEmpty() ? "" : " Did you mean " + close.getFirst().name() + "?"));
		}
		return add(ExtraItems.marketId(id), ItemRepo.displayName(id), above, price);
	}

	private static Added add(String id, String name, boolean above, double price) {
		double now = now(id, above);
		if (Double.isNaN(now) && Prices.binCount() > 0 && Prices.bazaarCount() > 0) {
			return new Added(false, name + " isn't on the bazaar or the auction house right now.");
		}
		list().removeIf(a -> a.id.equals(id) && a.above == above);
		if (list().size() >= MAX) return new Added(false, "You already have " + MAX + " price alerts. Remove one first.");
		PriceAlert a = new PriceAlert(id, name, above, price);
		// Already there: it waits for the next time, rather than going off the moment you add it.
		a.reached = hit(a, now);
		list().add(a);
		SkyToolsConfig.save();
		String side = above ? "above " : "below ";
		if (a.reached) {
			return new Added(true, name + " is already " + side + Numbers.coins(price) + " (" + Numbers.coins(now) + "). I'll tell you the next time it gets there.");
		}
		return new Added(true, "I'll tell you when " + name + " goes " + side + Numbers.coins(price) + "." + (Double.isNaN(now) ? "" : " It's " + Numbers.coins(now) + " now."));
	}

	public static void remove(PriceAlert alert) {
		list().remove(alert);
		SkyToolsConfig.save();
	}

	/** The price an alert looks at, NaN if there's none. */
	public static double now(String id, boolean above) {
		Prices.Bazaar bz = Prices.bazaar(id);
		if (bz == null) return Prices.lowestBin(id);
		double price = above ? bz.instaSell() : bz.instaBuy();
		return price > 0 ? price : Double.NaN;
	}

	private static boolean hit(PriceAlert a, double now) {
		return a.above ? now >= a.price : now <= a.price;
	}

	/**
	 * Takes in the price now and says whether the alert goes off: once when the price gets there, and again only after
	 * it has been a few percent back on the other side. Public for the tests.
	 */
	public static boolean update(PriceAlert a, double now) {
		if (Double.isNaN(now)) return false;
		if (hit(a, now)) {
			boolean fire = !a.reached;
			a.reached = true;
			return fire;
		}
		if (a.above ? now < a.price * (1 - BACK) : now > a.price * (1 + BACK)) a.reached = false;
		return false;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !SkyToolsConfig.get().items.priceAlerts || list().isEmpty()) return;
		long bazaar = Prices.bazaarUpdatedAt(), bins = Prices.binsUpdatedAt(), newest = Math.max(bazaar, bins);
		// Prices saved from last time are too old to go by: wait until both were downloaded.
		if (bazaar == 0 || bins == 0 || newest == checkedAt) return;
		checkedAt = newest;
		boolean changed = false;
		for (PriceAlert a : List.copyOf(list())) {
			double now = now(a.id, a.above);
			boolean before = a.reached;
			if (update(a, now)) fire(a, now);
			changed |= before != a.reached;
		}
		if (changed) SkyToolsConfig.save();
	}

	private static void fire(PriceAlert a, double now) {
		boolean bazaar = Prices.bazaar(a.id) != null;
		String command = (bazaar ? "/bz " : "/ahs ") + a.name.replaceFirst(" Pet \\(\\w+\\)$", "");
		String is = " is " + (a.above ? "above " : "below ") + Numbers.coins(a.price);
		Notify.chat(Component.literal(a.name).withStyle(ChatFormatting.WHITE)
				.append(Component.literal(is).withStyle(ChatFormatting.GRAY))
				.append(Component.literal(": " + Numbers.coins(now)).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(bazaar ? " [Bazaar]" : " [Auctions]").withStyle(s -> s.withColor(ChatFormatting.YELLOW)
						.withClickEvent(new ClickEvent.RunCommand(command))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(command))))));
		if (SkyToolsConfig.get().items.priceAlertTitle && !com.sbrat.util.SkyblockState.inDungeon()) {
			Notify.title(Component.literal(a.name).withStyle(ChatFormatting.GOLD), Component.literal(Numbers.coins(now)
					+ (a.above ? ", above " : ", below ") + Numbers.coins(a.price)).withStyle(ChatFormatting.WHITE), 60);
		}
		Notify.ping();
	}
}
