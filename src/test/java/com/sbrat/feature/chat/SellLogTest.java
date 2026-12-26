package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SellLogTest {
	@Test
	void parse() {
		assertEquals(new SellLog.Sale("[Lvl 1] Ghoul", 1, 25_000), SellLog.parse("You sold your [Lvl 1] Ghoul to George for 25,000 Coins!"));
		assertEquals(new SellLog.Sale("Enchanted Coal", 5, 1_000), SellLog.parse("You sold Enchanted Coal x5 for 1,000 Coins!"));
		assertEquals(new SellLog.Sale("Rotten Flesh", 1, 1), SellLog.parse("You sold Rotten Flesh x1 for 1 Coin!"));
		assertEquals(new SellLog.Sale("Enchanted Coal", 1_064, 5_678.9), SellLog.parse("[Bazaar] Sold 1,064x Enchanted Coal for 5,678.9 coins!"));
		assertEquals(new SellLog.Sale("Enchanted Coal", 5, 1_000), SellLog.parse("[Bazaar] Claimed 1,000 coins from selling 5x Enchanted Coal at 200 each!"));
		assertEquals(new SellLog.Sale("Aspect of the End", 1, 5_000),
				SellLog.parse("You collected 5,000 coins from selling Aspect of the End to [VIP] Alice_8 in an auction!"));
	}

	@Test
	void notSales() {
		assertNull(SellLog.parse("Party > Bob: You sold your [Lvl 1] Ghoul to George for 25,000 Coins!"));
		assertNull(SellLog.parse("You bought Enchanted Coal x5 for 1,000 Coins!"));
		assertNull(SellLog.parse("You sold out!"));
		assertNull(SellLog.parse(""));
	}

	@Test
	void adds() {
		SellLog log = new SellLog();
		for (int i = 0; i < 7; i++) log.read("You sold your [Lvl 1] Ghoul to George for 25,000 Coins!");
		log.read("You sold your [Lvl 2] Ghoul to George for 26,000 Coins!");
		log.read("You sold Enchanted Coal x5 for 1,000 Coins!");
		log.read("Hello!");
		assertEquals(List.of(new SellLog.Entry("Ghoul", 8, 201_000), new SellLog.Entry("Enchanted Coal", 5, 1_000)), log.entries());
		assertEquals(202_000, log.total());
	}

	@Test
	void boughtBack() {
		SellLog log = new SellLog();
		log.read("You bought back Enchanted Coal x5 for 1,000 Coins!"); // sold before this session
		assertEquals(0, log.total());
		log.read("You sold Enchanted Coal x5 for 1,000 Coins!");
		log.read("You sold Enchanted Coal x5 for 1,000 Coins!");
		log.read("You bought back Enchanted Coal x5 for 1,000 Coins!");
		assertEquals(List.of(new SellLog.Entry("Enchanted Coal", 5, 1_000)), log.entries());
		log.read("You bought back Enchanted Coal x5 for 1,000 Coins!");
		assertTrue(log.entries().isEmpty());
	}
}
