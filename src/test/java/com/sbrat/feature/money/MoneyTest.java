package com.sbrat.feature.money;

import com.sbrat.config.SkyToolsConfig.PriceAlert;
import com.sbrat.data.AccessoryBook;
import com.sbrat.data.AuctionStats;
import com.sbrat.data.CraftBook;
import com.sbrat.data.Prices;
import com.sbrat.feature.item.Accessories;
import com.sbrat.feature.item.Accessories.Owned;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {
	private static CraftBook.Way way(String id, int makes, Map<String, Integer> parts) {
		return new CraftBook.Way(id, false, false, makes, 0, parts, "");
	}

	private static ToDoubleFunction<String> prices(Map<String, Double> p) {
		return id -> p.getOrDefault(id, Double.NaN);
	}

	@Test
	void costIsPerItemAndNeedsEveryPart() {
		var price = prices(Map.of("A", 10.0, "B", 5.0));
		assertEquals(12.5, CraftFlips.cost(way("X", 2, Map.of("A", 2, "B", 1)), price));
		assertTrue(Double.isNaN(CraftFlips.cost(way("X", 1, Map.of("A", 1, "GONE", 1)), price)));
		var cheap = way("X", 1, Map.of("B", 1));
		assertSame(cheap, CraftFlips.cheapest(List.of(way("X", 1, Map.of("A", 1)), way("X", 1, Map.of("GONE", 1)), cheap), price));
		assertNull(CraftFlips.cheapest(List.of(way("X", 1, Map.of("GONE", 1))), price));
	}

	@Test
	void auctionFlipsGoByRealSales() {
		var listed = new CraftFlips.Flip(way("X", 1, Map.of("A", 1)), 100_000, 490_000_000, 0, false);
		// listed at 500M, really sells for 200K
		var real = CraftFlips.checked(listed, 500_000_000, new AuctionStats.Stats(200_000, 1, 1, 4, 1, 1, 0));
		assertEquals(198_000, real.sale(), 1);
		assertEquals(4, real.perDay());
		assertNull(CraftFlips.checked(listed, 500_000_000, new AuctionStats.Stats(90_000, 1, 1, 4, 1, 1, 0)));
		assertNull(CraftFlips.checked(listed, 500_000_000, new AuctionStats.Stats(200_000, 1, 1, Double.NaN, 1, 1, 0)));
	}

	@Test
	void onlyTheBestOfAFamilyCounts() {
		var owned = List.of(Owned.plain("SPEED_TALISMAN", false), Owned.plain("SPEED_RING", false));
		var all = List.of(AccessoryBook.get("SPEED_RING"), AccessoryBook.get("SPEED_ARTIFACT"), AccessoryBook.get("BAT_RING"));
		var missing = Accessories.missing(all, owned);
		assertEquals(List.of("SPEED_ARTIFACT", "BAT_RING"), missing.stream().map(AccessoryBook.Accessory::id).toList());
		var offers = Upgrades.offers(missing, owned, prices(Map.of("SPEED_ARTIFACT", 9_000.0, "SPEED_RING", 5_000.0, "CANE", 100.0, "BAT_RING", 700.0)),
				id -> id.equals("SPEED_ARTIFACT") ? List.of(way(id, 1, Map.of("SPEED_RING", 1, "CANE", 48))) : List.of());
		// the ring is already there, so crafting only costs the cane
		assertEquals(4_800, offers.get(0).cost());
		assertNotNull(offers.get(0).craft());
		assertEquals(3, offers.get(0).gain());
		assertEquals("SPEED_RING", offers.get(0).replaces().id());
		assertEquals(12, offers.get(1).gain()); // a new family, so all of an Epic one
		assertNull(offers.get(1).craft());
	}

	@Test
	void recombobulatorsAreGroupedByRarity() {
		var r = Upgrades.recombs(List.of(Owned.plain("SPEED_TALISMAN", false), Owned.plain("SPEED_RING", false), Owned.plain("BAT_RING", true),
				Owned.plain("HEGEMONY_ARTIFACT", false)), 6_000_000);
		assertEquals(2, r.size());
		assertEquals(List.of("HEGEMONY_ARTIFACT"), r.get(0).ids()); // Legendary to Mythic, and it counts double
		assertEquals(12, r.get(0).gain());
		assertEquals(List.of("SPEED_RING"), r.get(1).ids());
		assertEquals(3, r.get(1).gain());
	}

	@Test
	void ownedAccessoriesSurviveSaving() {
		var o = new Owned("X", "VERY SPECIAL", true, 5);
		assertEquals(o, Owned.read(o.save()));
		assertNull(Owned.read("X"));
		assertEquals("RARE", Owned.plain("SPEED_RING", true).rarity());
		assertEquals(8, Owned.plain("SPEED_RING", true).power());
	}

	@Test
	void alchemyCountsThreeBottles() {
		var s = Upgrades.alchemy(20, 100_000, prices(Map.of("ENCHANTED_SUGAR_CANE", 50_000.0, "ENCHANTED_BLAZE_ROD", 300_000.0)));
		assertEquals("ENCHANTED_SUGAR_CANE", s.item());
		assertEquals(3, s.amount()); // 45,000 XP each
		assertEquals(150_000, s.cost());
	}

	@Test
	void carpentrySellsWhatItMade() {
		Map<String, Prices.Bazaar> bz = Map.of("PART", new Prices.Bazaar(1_100, 1_000, 7_000_000, 7_000_000, 1, 1),
				"MADE", new Prices.Bazaar(11_000, 10_000, 700_000, 700_000, 1, 1), "RARE", new Prices.Bazaar(99_000, 90_000, 7, 7, 1, 1));
		var recipes = List.of(List.of(way("MADE", 1, Map.of("PART", 10))), List.of(way("RARE", 1, Map.of("PART", 10))));
		var s = Upgrades.carpentry(5, 3_000, recipes, id -> 100, bz::get, 0.01);
		assertEquals("MADE", s.item()); // RARE makes more, but nobody buys that many
		assertEquals(100, s.amount()); // 30 XP each
		assertEquals((11_000 - 9_900) * 100, s.cost(), 0.01);
	}

	@Test
	void readsPriceAlerts() {
		assertEquals(new PriceAlerts.Parsed("Aspect of the End", false, 1_500_000), PriceAlerts.parse("Aspect of the End below 1.5m"));
		assertEquals(new PriceAlerts.Parsed("", true, 5_000), PriceAlerts.parse("above 5,000"));
		assertEquals(new PriceAlerts.Parsed("Hyperion", true, 9e8), PriceAlerts.parse("Hyperion > 900M"));
		assertNull(PriceAlerts.parse("Hyperion"));
		assertNull(PriceAlerts.parse("Hyperion below cheap"));
	}

	@Test
	void anAlertGoesOffOnceUntilThePriceComesBack() {
		var a = new PriceAlert("X", "X", false, 100);
		assertFalse(PriceAlerts.update(a, 120));
		assertTrue(PriceAlerts.update(a, 99));
		assertFalse(PriceAlerts.update(a, 95));
		assertFalse(PriceAlerts.update(a, 101)); // hovering around the price
		assertFalse(PriceAlerts.update(a, 99));
		assertFalse(PriceAlerts.update(a, 104));
		assertTrue(PriceAlerts.update(a, 100));
		assertFalse(PriceAlerts.update(a, Double.NaN));
	}

	@Test
	void theDataFilesLoad() {
		assertTrue(CraftBook.all().size() > 2500);
		assertTrue(AccessoryBook.all().size() > 400);
		assertEquals(Map.of("ENCHANTED_SUGAR", 160), CraftBook.of("ENCHANTED_SUGAR_CANE").getFirst().parts());
		assertTrue(CraftBook.of("DIAMOND_BLOCK").getFirst().vanilla());
		assertEquals(AccessoryBook.get("CAT_TALISMAN").family(), AccessoryBook.get("CHEETAH_TALISMAN").family());
	}
}
