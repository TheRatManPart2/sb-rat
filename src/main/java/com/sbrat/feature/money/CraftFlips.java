package com.sbrat.feature.money;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.AuctionStats;
import com.sbrat.data.CraftBook;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.Prices;
import com.sbrat.data.Recipes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Craft flips: items that sell for more than their parts cost to buy, after tax. One lowest BIN says little about what
 * an item really sells for, so auction items only count once Coflnet's sales are in, at the lower of the two.
 */
public final class CraftFlips {
	/**
	 * @param cost   the parts for one of the item
	 * @param sale   what one sells for after tax
	 * @param perDay how many are sold a day
	 */
	public record Flip(CraftBook.Way way, double cost, double sale, double perDay, boolean bazaar) {
		public String id() { return way.id(); }
		public double profit() { return sale - cost; }
		/** 0.25 = you get your coins back and a quarter more. */
		public double back() { return profit() / cost; }

		/** Roughly what a day of it could make: no more than are sold, than 7 Forge slots finish or than 640 crafts by hand. */
		public double daily() {
			double make = way.forge() ? 7 * 86400.0 / Math.max(1, way.seconds()) * way.makes() : 640.0 * way.makes();
			return profit() * Math.min(perDay, make);
		}
	}

	/** @param checked how many of the {@code toCheck} auction items have their sales in */
	public record Result(List<Flip> flips, int checked, int toCheck) {}

	public enum Sort {
		BEST("Best", Comparator.comparingDouble(Flip::daily)),
		PROFIT("Profit", Comparator.comparingDouble(Flip::profit)),
		RETURN("Return", Comparator.comparingDouble(Flip::back));

		public final String label;
		final Comparator<Flip> order;

		Sort(String label, Comparator<Flip> order) {
			this.label = label;
			this.order = order.reversed();
		}
	}

	/** Most auction items to ask Coflnet about. */
	private static final int MAX_CHECKED = 40;
	private static final int BAZAAR_PER_DAY = 50;
	/** Their price depends on what was once bid for them at the Dark Auction, so the usual price says nothing about yours. */
	private static final java.util.Set<String> BID_ITEMS = java.util.Set.of("STARRED_MIDAS_SWORD", "STARRED_MIDAS_STAFF");

	private CraftFlips() {}

	/** The flips at today's prices. Asks for auction sales little by little, so call it again while some are missing. */
	public static Result find(Sort sort) {
		List<Flip> flips = new ArrayList<>(), auctions = new ArrayList<>();
		boolean offer = SkyToolsConfig.get().items.flipSellOffer;
		double tax = SkyToolsConfig.get().misc.bazaarTaxPercent / 100;
		for (Map.Entry<String, List<CraftBook.Way>> e : CraftBook.all().entrySet()) {
			if (BID_ITEMS.contains(e.getKey())) continue;
			String market = ExtraItems.marketId(e.getKey());
			Prices.Bazaar bz = Prices.bazaar(market);
			double bin = bz == null ? Prices.lowestBin(market) : Double.NaN;
			double sale = bz != null ? bazaarSale(bz, offer, tax) : AuctionStats.afterTax(bin);
			if (Double.isNaN(sale)) continue;
			CraftBook.Way way = cheapest(e.getValue(), Recipes::buyPrice);
			if (way == null) continue;
			double cost = cost(way, Recipes::buyPrice);
			if (sale <= cost) continue;
			if (bz != null) {
				Flip f = new Flip(way, cost, sale, (offer ? bz.buyWeek() : bz.sellWeek()) / 7.0, true);
				if (f.perDay() >= BAZAAR_PER_DAY) flips.add(f);
			} else {
				auctions.add(new Flip(way, cost, sale, 0, false));
			}
		}
		// The biggest gaps are mostly silly listings: an item listed at far more than its parts doesn't go first for that.
		auctions.sort(Comparator.comparingDouble((Flip f) -> Math.min(f.profit(), f.cost() / 2)).reversed());
		int toCheck = Math.min(MAX_CHECKED, auctions.size()), checked = 0;
		for (Flip f : auctions.subList(0, toCheck)) {
			AuctionStats.Stats s = AuctionStats.get(ExtraItems.marketId(f.id()));
			if (s == null) continue;
			checked++;
			Flip real = checked(f, Prices.lowestBin(ExtraItems.marketId(f.id())), s);
			if (real != null) flips.add(real);
		}
		flips.sort(sort.order);
		return new Result(List.copyOf(flips), checked, toCheck);
	}

	/** An auction flip at what the item really sells for, or null if that's no profit or it hardly sells. Public for the tests. */
	public static Flip checked(Flip f, double lowestBin, AuctionStats.Stats s) {
		if (Double.isNaN(s.median()) || !(s.volume() >= 1)) return null;
		Flip real = new Flip(f.way(), f.cost(), AuctionStats.afterTax(Math.min(lowestBin, s.median())), s.volume(), false);
		return real.profit() > 0 ? real : null;
	}

	/** Coins for one on the bazaar after tax, NaN if nobody trades it. Public for the tests. */
	public static double bazaarSale(Prices.Bazaar bz, boolean offer, double tax) {
		double price = offer ? bz.instaBuy() : bz.instaSell();
		return price > 0 ? price * (1 - tax) : Double.NaN;
	}

	/** What the parts of one item cost, NaN if one can't be bought. Public for the tests. */
	public static double cost(CraftBook.Way way, ToDoubleFunction<String> price) {
		double total = 0;
		for (Map.Entry<String, Integer> p : way.parts().entrySet()) total += price.applyAsDouble(p.getKey()) * p.getValue();
		return total > 0 ? total / way.makes() : Double.NaN;
	}

	/** The way whose parts cost the least, or null if none can be bought. Public for the tests. */
	public static CraftBook.Way cheapest(List<CraftBook.Way> ways, ToDoubleFunction<String> price) {
		CraftBook.Way best = null;
		double low = Double.NaN;
		for (CraftBook.Way w : ways) {
			double c = cost(w, price);
			if (!Double.isNaN(c) && (best == null || c < low)) {
				best = w;
				low = c;
			}
		}
		return best;
	}
}
