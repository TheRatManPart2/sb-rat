package com.sbrat.feature.solver;

import com.sbrat.data.Prices;
import com.sbrat.feature.solver.ChestRanking.Chest;
import com.sbrat.feature.solver.ChestRanking.Item;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChestRankingTest {
	private static Chest chest(String name, double value, double cost, boolean opened) {
		return new Chest(name, -1, List.of(new Item("Loot", value)), cost, opened);
	}

	@Test
	void ranksByProfitNotByValue() {
		var r = new ChestRanking(List.of(chest("Wood", 50_000, 0, false), chest("Bedrock", 2_100_000, 2_000_000, false),
				chest("Obsidian", 1_900_000, 1_000_000, false)), 300_000);
		assertEquals(List.of("Obsidian", "Bedrock", "Wood"), r.chests.stream().map(Chest::name).toList());
		assertEquals("Obsidian", r.best.name());
		assertNull(r.second); // Bedrock's 100K doesn't cover a key
	}

	@Test
	void secondChestHasToPayForItsKey() {
		var chests = List.of(chest("Bedrock", 9_000_000, 2_000_000, false), chest("Obsidian", 1_500_000, 1_000_000, false));
		var r = new ChestRanking(chests, 300_000);
		assertEquals("Obsidian", r.second.name());
		assertEquals(200_000, r.shownProfit(r.second));
		assertEquals(7_000_000, r.shownProfit(r.best));
		assertNull(new ChestRanking(chests, 600_000).second);
	}

	@Test
	void openedChestsAreNeverBest() {
		var r = new ChestRanking(List.of(chest("Bedrock", 9_000_000, 2_000_000, true), chest("Emerald", 700_000, 500_000, false),
				chest("Gold", 200_000, 100_000, false)), 0);
		assertEquals("Emerald", r.best.name());
		assertNull(r.second); // only two chests per run
		assertEquals("Bedrock", r.chests.get(2).name());
	}

	@Test
	void kuudraGivesOneChest() {
		var r = new ChestRanking(List.of(chest("Paid", 9_000_000, 4_000_000, false), chest("Free", 300_000, 0, false)), 0, 1);
		assertEquals("Paid", r.best.name());
		assertNull(r.second);
		assertNull(new ChestRanking(List.of(chest("Paid", 9_000_000, 4_000_000, true), chest("Free", 300_000, 0, false)), 0, 1).best);
	}

	@Test
	void nothingIsBestWhenEverythingLosesMoney() {
		var r = new ChestRanking(List.of(chest("Gold", 10_000, 100_000, false), chest("Diamond", 20_000, 250_000, false)), 0);
		assertNull(r.best);
		assertNull(r.second);
		assertNull(new ChestRanking(List.of(), 0).best);
	}

	@Test
	void itemsWithoutAPriceAreLastAndCountForNothing() {
		var c = new Chest("Gold", -1, List.of(new Item("Mystery", Double.NaN), new Item("Cheap", 10), new Item("Dear", 500)), 100, false);
		assertEquals(List.of("Dear", "Cheap", "Mystery"), c.items().stream().map(Item::name).toList());
		assertEquals(410, c.profit());
		assertEquals(1, c.unpriced());
	}

	@Test
	void pricesAfterTax() {
		var bz = new Prices.Bazaar(200, 100, 0, 0, 0, 0);
		assertEquals(99, ChestPrices.each(bz, Double.NaN, 0, false, true, 0.01), 1e-6);
		assertEquals(200, ChestPrices.each(bz, Double.NaN, 0, true, false, 0.01), 1e-6);
		assertEquals(150, ChestPrices.each(bz, Double.NaN, 150, false, true, 0.01), 1e-6); // an NPC pays more
		assertEquals(4_900_000, ChestPrices.each(null, 5_000_000, 0, false, true, 0.01), 1);
		assertTrue(Double.isNaN(ChestPrices.each(null, Double.NaN, 0, false, true, 0.01)));
		// nobody buying it: what sellers ask still says something
		assertEquals(200, ChestPrices.each(new Prices.Bazaar(200, 0, 0, 0, 0, 0), Double.NaN, 0, false, false, 0), 1e-6);
	}

	@Test
	void namesBooks() {
		assertEquals("Ultimate Wise I", DungeonChests.bookName("ENCHANTMENT_ULTIMATE_WISE_1"));
		assertEquals("Duplex II", DungeonChests.bookName("ENCHANTMENT_ULTIMATE_REITERATE_2"));
		assertEquals("Enchanted Book", DungeonChests.bookName("ENCHANTED_BOOK"));
	}
}
