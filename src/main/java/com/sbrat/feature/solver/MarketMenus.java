package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Your bazaar orders (filled = green, outbid / undercut = red) and your auctions (sold = green, expired = red). */
public final class MarketMenus {
	private static final Pattern PRICE = Pattern.compile("^Price per unit: ([\\d,.]+) coins");
	private static final Pattern FILLED = Pattern.compile("^Filled: ([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)");

	private MarketMenus() {}

	static boolean on() {
		return SkyToolsConfig.get().misc.marketHighlights;
	}

	/** What to show for one order: 1 = filled (green), -1 = outbid / undercut (red), 0 = nothing. Public for the self-test. */
	public static int orderState(String name, List<String> lore, Prices.Bazaar market) {
		boolean buy = name.startsWith("BUY ");
		boolean sell = name.startsWith("SELL ");
		if (!buy && !sell) return 0;
		double price = Double.NaN;
		for (String raw : lore) {
			String line = raw.trim();
			Matcher f = FILLED.matcher(line);
			if (f.find() && Numbers.parse(f.group(1)) >= Numbers.parse(f.group(2)) && Numbers.parse(f.group(2)) > 0) return 1;
			if (line.contains("100%!")) return 1;
			Matcher p = PRICE.matcher(line);
			if (p.find()) price = Numbers.parse(p.group(1));
		}
		if (market == null || Double.isNaN(price)) return 0;
		// Buy order: someone bids more than you. Sell offer: someone sells for less.
		if (buy && market.instaSell() > price + 0.05) return -1;
		if (sell && market.instaBuy() > 0 && market.instaBuy() < price - 0.05) return -1;
		return 0;
	}

	public static final class BazaarOrders extends ContainerSolver {
		public BazaarOrders() { super("Bazaar orders", "^(?:Your Bazaar Orders|Bazaar Orders|Co-op Bazaar Orders)$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < board.size(); i++) {
				Cell c = board.get(i);
				if (c.isEmpty() || !(c.name().startsWith("BUY ") || c.name().startsWith("SELL "))) continue;
				String item = c.name().substring(c.name().indexOf(' ') + 1);
				String id = ItemRepo.idByName(item);
				int s = orderState(c.name(), c.lore(), id.isEmpty() ? null : Prices.bazaar(id));
				if (s == 1) out.mark(i, 0x8055FF55);
				else if (s == -1) out.mark(i, 0x80FF5555);
			}
		}
	}

	/** 1 = sold / claimable (green), -1 = expired (red), 0 = still running. Public for the self-test. */
	public static int auctionState(List<String> lore) {
		for (String raw : lore) {
			String l = raw.trim();
			if (l.startsWith("Status: Sold") || l.startsWith("Status: Ended") && l.contains("Sold")) return 1;
			if (l.startsWith("Status: Expired")) return -1;
		}
		return 0;
	}

	public static final class Auctions extends ContainerSolver {
		public Auctions() { super("Your auctions", "^(?:Manage Auctions|Your Auctions|Co-op Auctions)$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < board.size(); i++) {
				Cell c = board.get(i);
				if (c.isEmpty()) continue;
				int s = auctionState(c.lore());
				if (s == 1) out.mark(i, 0x8055FF55);
				else if (s == -1) out.mark(i, 0x80FF5555);
			}
		}
	}
}
