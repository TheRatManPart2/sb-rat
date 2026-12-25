package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.AuctionStats;
import com.sbrat.data.Prices;

import java.util.List;

/** What you'd really get for something from a reward chest, the way you said you sell in the settings. */
public final class ChestPrices {
	public static final String NOW = "Sell now", OFFER = "Sell offer";
	public static final List<String> WAYS = List.of(NOW, OFFER);

	private ChestPrices() {}

	/** Coins for one of these (NaN if it has no known price). */
	static double each(String id) {
		SkyToolsConfig c = SkyToolsConfig.get();
		return each(Prices.bazaar(id), Prices.lowestBin(id), Prices.npc(id), c.solvers.chestSell.equals(OFFER),
				c.solvers.chestTax, c.misc.bazaarTaxPercent / 100);
	}

	/**
	 * Bazaar first, then the lowest BIN. An NPC takes no tax, so when it pays more than what's left, that counts.
	 * Public for the tests.
	 */
	public static double each(Prices.Bazaar bazaar, double lowestBin, double npc, boolean offer, boolean tax, double bazaarTax) {
		double sale = Double.NaN;
		if (bazaar != null) {
			double wanted = offer ? bazaar.instaBuy() : bazaar.instaSell();
			double other = offer ? bazaar.instaSell() : bazaar.instaBuy();
			double price = wanted > 0 ? wanted : other; // nobody is buying (or selling) it right now
			if (price > 0) sale = tax ? price * (1 - bazaarTax) : price;
		}
		if (Double.isNaN(sale) && lowestBin > 0) sale = tax ? AuctionStats.afterTax(lowestBin) : lowestBin;
		if (npc > 0 && !(sale > npc)) return npc;
		return sale;
	}
}
