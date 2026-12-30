package com.sbrat.feature.item;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sbrat.feature.item.TradeMath.Side.*;
import static org.junit.jupiter.api.Assertions.*;

class TradeMathTest {
	@Test
	void onlyPlayerTradesAreTrades() {
		assertEquals("Steve", TradeMath.partner("You                  Steve"));
		assertEquals("", TradeMath.partner("Trades"));
		assertEquals("", TradeMath.partner("Large Chest"));
		assertEquals("", TradeMath.partner("You"));
	}

	@Test
	void sidesOfTheMenu() {
		assertEquals(YOURS, TradeMath.side(0, 45));
		assertEquals(YOURS, TradeMath.side(30, 45));
		assertEquals(NONE, TradeMath.side(4, 45));
		assertEquals(THEIRS, TradeMath.side(5, 45));
		assertEquals(THEIRS, TradeMath.side(35, 45));
		assertEquals(NONE, TradeMath.side(36, 45)); // the coins button
		assertEquals(NONE, TradeMath.side(50, 45)); // your inventory
	}

	@Test
	void coinsAtTheirRealAmount() {
		assertEquals(100_000, TradeMath.coins("100,000 coins", List.of()));
		assertEquals(5_000_000, TradeMath.coins("5M coins", List.of("Lump-sum amount")));
		assertEquals(1, TradeMath.coins("1 coin", List.of()));
		assertEquals(1_250_000, TradeMath.coins("1.2M coins", List.of("Lump-sum amount", "1,250,000")));
		assertEquals(1_500_000_000, TradeMath.coins("1.5B coins", List.of()));
		// a total over several offers isn't this one
		assertEquals(1_200_000, TradeMath.coins("1.2M coins", List.of("Total Coins Offered:", "3,700,000")));
		assertTrue(Double.isNaN(TradeMath.coins("Coins transaction", List.of())));
		assertTrue(Double.isNaN(TradeMath.coins("Coin Talisman", List.of())));
	}

	@Test
	void saysHowEvenItIs() {
		assertEquals("§eAbout even §7(-3K)", TradeMath.verdict(100_000, 97_000, false));
		assertEquals("§aYou're up 1M (50%)", TradeMath.verdict(2_000_000, 3_000_000, false));
		assertEquals("§cYou're down 1M (50%) §8(not counting ?)", TradeMath.verdict(2_000_000, 1_000_000, true));
		assertEquals("§cYou're down 1M", TradeMath.verdict(1_000_000, 0, false));
		assertEquals("§7No prices known", TradeMath.verdict(0, 0, true));
	}
}
