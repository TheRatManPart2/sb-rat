package com.sbrat.feature.profit;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProfitTest {
	private static final long T = 1_000_000;

	@Test
	void ratesIgnoreBreaks() {
		ProfitSession s = new ProfitSession();
		s.addCoins(1000, T);
		assertTrue(Double.isNaN(s.perHour(1000, T + 30_000)));
		s.addCoins(1000, T + 60_000);
		s.addCoins(1000, T + 60_000 + 3_600_000); // an hour away only counts as the idle limit
		assertEquals(60_000 + ProfitSession.IDLE_MS, s.activeMs(T + 60_000 + 3_600_000));
		assertEquals(60_000, s.perHour(3000, T + 60_000 + 3_600_000), 0.01);
	}

	@Test
	void totalsAndOrder() {
		ProfitSession s = new ProfitSession();
		s.addItem("CHEAP", 10, T);
		s.addItem("UNKNOWN", 1, T);
		s.addItem("DEAR", 2, T);
		s.addCoins(50, T);
		s.addCost(20, T);
		Map<String, Double> prices = Map.of("CHEAP", 1.0, "DEAR", 100.0);
		assertEquals(240, s.total(id -> prices.getOrDefault(id, Double.NaN)));
		assertEquals("DEAR", s.rows(id -> prices.getOrDefault(id, Double.NaN)).getFirst().id());
		assertEquals("UNKNOWN", s.rows(id -> prices.getOrDefault(id, Double.NaN)).getLast().id());
		s.clear();
		assertTrue(s.isEmpty());
	}

	@Test
	void countsPickupsOnly() {
		ItemGains g = new ItemGains();
		assertEquals(Map.of(), g.update(Map.of("A", 5), T));
		assertEquals(Map.of("A", 2), g.update(Map.of("A", 7), T + 200));
		// dropped 3 and picked them up again with one more
		assertEquals(Map.of(), g.update(Map.of("A", 4), T + 400));
		assertEquals(Map.of("A", 1), g.update(Map.of("A", 8), T + 2000));
		// after a menu the first look is only the starting point
		g.forget();
		assertEquals(Map.of(), g.update(Map.of("A", 64), T + 4000));
	}

	@Test
	void compactedItemsDontCountTwice() {
		ItemGains g = new ItemGains();
		g.update(Map.of("RAW_FISH", 159), T);
		assertEquals(Map.of(), g.update(Map.of("ENCHANTED_RAW_FISH", 1), T + 200));
		// and the fish that went into it aren't taken for dropped ones
		assertEquals(Map.of("RAW_FISH", 5), g.update(Map.of("ENCHANTED_RAW_FISH", 1, "RAW_FISH", 5), T + 400));
		assertEquals(Map.of("ENCHANTED_RAW_FISH", 1), g.update(Map.of("ENCHANTED_RAW_FISH", 2, "RAW_FISH", 5), T + 600));
	}

	@Test
	void readsSacks() {
		assertEquals(Map.of("Raw Salmon", 1234, "Enchanted Ender Pearl", 2),
				ProfitDrops.sackItems("Added items:\n  +1,234 Raw Salmon (Fishing Sack)\n  +2 Enchanted Ender Pearl (Combat Sack, Slayer Sack)\n\nThis message can be disabled in the settings."));
		assertEquals(Map.of(), ProfitDrops.sackItems("Removed items:\n  -11 Fish Bait (Bait Sack)"));
	}

	@Test
	void readsShards() {
		assertEquals(new ProfitDrops.Got("Hideonleaf", 2), ProfitDrops.shard("You caught x2 Hideonleaf Shards!"));
		assertEquals(new ProfitDrops.Got("Invisibug", 1), ProfitDrops.shard("You caught an Invisibug Shard!"));
		assertEquals(new ProfitDrops.Got("Water Snake", 3), ProfitDrops.shard("⛃ GOOD CATCH! You caught Water Snake Shard x3!"));
		assertEquals(new ProfitDrops.Got("Glacite Walker", 1), ProfitDrops.shard("LOOT SHARE You received a Glacite Walker Shard for assisting Steve!"));
		assertEquals(new ProfitDrops.Got("Parakeet", 2), ProfitDrops.shard("LOOT SHARE! You received 2x Parakeet Shard from Steve catching a Parakeet!"));
		assertNull(ProfitDrops.shard("You caught a Sea Walker."));
	}

	@Test
	void readsPests() {
		var m = ProfitDrops.PEST_KILL.matcher("You received 64x Enchanted Sugar for killing a Mosquito!");
		assertTrue(m.matches());
		assertEquals("Enchanted Sugar", m.group(2));
		var d = ProfitDrops.PEST_DROP.matcher("RARE DROP! Mutant Nether Wart (+1,344☘)");
		assertTrue(d.matches());
		assertEquals("Mutant Nether Wart", d.group(2));
		assertFalse(ProfitDrops.PEST_DROP.matcher("RARE DROP! Scythe Blade (+302% ✯ Magic Find)").matches());
	}

	@Test
	void knowsDrops() {
		assertTrue(ProfitDrops.slayer("zombie", "REVENANT_FLESH"));
		assertTrue(ProfitDrops.slayer("zombie", "ENCHANTMENT_SMITE_7"));
		assertTrue(ProfitDrops.slayer("wolf", "HOUND;4"));
		assertFalse(ProfitDrops.slayer("wolf", "REVENANT_FLESH"));
		assertFalse(ProfitDrops.slayer("", "REVENANT_FLESH"));
		assertTrue(ProfitDrops.fishing("RAW_FISH:1"));
		assertTrue(ProfitDrops.diana("ENCHANTMENT_ULTIMATE_CHIMERA_1"));
		assertEquals(16, ProfitDrops.fillet("LAVA_HORSE_SILVER"));
		assertEquals(16, ProfitDrops.fillet("OBFUSCATED_FISH_1_BRONZE"));
		assertEquals(0, ProfitDrops.fillet("RAW_FISH"));
	}

	@Test
	void namesForIds() {
		assertEquals("Smite 6", ProfitDrops.readable("ENCHANTMENT_SMITE_6"));
		assertEquals("Chimera 1", ProfitDrops.readable("ENCHANTMENT_ULTIMATE_CHIMERA_1"));
		assertEquals("Ghoul Pet", ProfitDrops.readable("GHOUL;4"));
		assertEquals("Snake Rune 1", ProfitDrops.readable("RUNE_SNAKE_1"));
		assertEquals("Loch Emperor Shard", ProfitDrops.readable("SHARD_LOCH_EMPEROR"));
	}
}
