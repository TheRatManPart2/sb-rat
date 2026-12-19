package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Coflnet-style price lookups: /sbrat price and /sbrat bzflips. */
public final class PriceCommands {
	private PriceCommands() {}

	public static void price(String query) {
		List<ItemRepo.Info> found = ItemRepo.search(query, 5);
		if (found.isEmpty()) {
			Notify.chat("No item matches \"" + query + "\". Press Tab while typing to pick from the list.");
			return;
		}
		ItemRepo.Info best = found.get(0);
		printFor(best.id(), best.id(), best.name());
		if (found.size() > 1) {
			MutableComponent others = Component.literal("Also: ").withStyle(ChatFormatting.DARK_GRAY);
			for (int i = 1; i < found.size(); i++) {
				ItemRepo.Info info = found.get(i);
				others.append(Component.literal(info.name()).withStyle(s -> s.withColor(ChatFormatting.GRAY)
						.withClickEvent(new ClickEvent.RunCommand("/sbrat price " + info.id()))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Show prices")))));
				if (i < found.size() - 1) others.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
			}
			Notify.chat(others);
		}
	}

	public static void printPrices(ItemStack stack) {
		String id = SkyblockItems.skyblockId(stack);
		if (id.isEmpty()) {
			Notify.chat("That isn't a SkyBlock item.");
			return;
		}
		printFor(id, SkyblockItems.priceId(stack), SkyblockItems.name(stack));
	}

	private static void printFor(String id, String priceId, String name) {
		Notify.chat(Component.literal(name).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
				.append(Component.literal(" (" + priceId + ")").withStyle(ChatFormatting.DARK_GRAY)));
		boolean any = false;
		Prices.Bazaar bz = Prices.bazaar(priceId);
		if (bz != null) {
			any = true;
			Notify.chat(line("Bazaar buy", Numbers.coins(bz.instaBuy())));
			Notify.chat(line("Bazaar sell", Numbers.coins(bz.instaSell())));
			Notify.chat(line("Spread", Numbers.coins(bz.instaBuy() - bz.instaSell())
					+ " · weekly volume " + Numbers.coins(Math.min(bz.buyWeek(), bz.sellWeek()))));
		}
		double bin = Prices.lowestBin(priceId);
		if (!Double.isNaN(bin)) {
			any = true;
			Notify.chat(line("Lowest BIN", Numbers.coins(bin)));
		}
		double npc = Prices.npc(id);
		if (npc > 0) {
			any = true;
			Notify.chat(line("NPC sell", Numbers.coins(npc)));
		}
		if (!any) Notify.chat("No price data for this item yet.");
	}

	private static Component line(String label, String value) {
		return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(value).withStyle(ChatFormatting.GOLD));
	}

	private record Flip(String id, double buyAt, double sellAt, double profit, double perHour, double score) {}

	/**
	 * Best bazaar order flips right now: place a buy order at the current highest buy order,
	 * then a sell offer at the current lowest sell offer, after tax.
	 */
	public static void bazaarFlips(int count) {
		Map<String, Prices.Bazaar> all = Prices.allBazaar();
		if (all.isEmpty()) {
			Notify.chat("Bazaar prices haven't loaded yet. Give it a minute, or try /sbr refresh.");
			return;
		}
		double tax = SkyToolsConfig.get().misc.bazaarTaxPercent / 100.0;
		double purse = SkyblockState.purse();
		List<Flip> flips = new ArrayList<>();
		for (Map.Entry<String, Prices.Bazaar> e : all.entrySet()) {
			Prices.Bazaar b = e.getValue();
			double buyAt = b.instaSell();   // highest buy order
			double sellAt = b.instaBuy();   // lowest sell offer
			if (buyAt <= 0 || sellAt <= 0) continue;
			if (!Double.isNaN(purse) && buyAt > purse) continue;
			double profit = sellAt * (1 - tax) - buyAt;
			if (profit <= 0) continue;
			double perHour = Math.min(b.buyWeek(), b.sellWeek()) / 168.0;
			if (perHour < 10) continue;
			// Assume you can realistically fill a few percent of hourly volume.
			double score = profit * Math.min(perHour * 0.05, 2000);
			flips.add(new Flip(e.getKey(), buyAt, sellAt, profit, perHour, score));
		}
		flips.sort((a, b) -> Double.compare(b.score(), a.score()));

		Notify.chat(Component.literal("Top bazaar flips (after " + SkyToolsConfig.get().misc.bazaarTaxPercent + "% tax):")
				.withStyle(ChatFormatting.YELLOW));
		for (int i = 0; i < Math.min(count, flips.size()); i++) {
			Flip f = flips.get(i);
			String name = ItemRepo.displayName(f.id());
			Notify.chat(Component.literal((i + 1) + ". ").withStyle(ChatFormatting.DARK_GRAY)
					.append(Component.literal(name).withStyle(s -> s.withColor(ChatFormatting.WHITE)
							.withClickEvent(new ClickEvent.SuggestCommand("/bz " + name))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal(
									"Buy order at " + Numbers.coins(f.buyAt()) + "\nSell offer at " + Numbers.coins(f.sellAt())
											+ "\n~" + Numbers.coins(f.perHour()) + " traded per hour\nClick to open in the bazaar")))))
					.append(Component.literal(" +" + Numbers.coins(f.profit()) + " each").withStyle(ChatFormatting.GREEN))
					.append(Component.literal(" · " + Numbers.coins(f.perHour()) + "/h").withStyle(ChatFormatting.GRAY)));
		}
		if (flips.isEmpty()) {
			Notify.chat(Double.isNaN(purse) ? "No profitable flips right now. Try again in a few minutes."
					: "No profitable flips you can afford with your purse right now. Try again in a few minutes.");
		}
	}
}
