package com.sbrat.feature.solver;

import com.sbrat.feature.solver.ChestRanking.Chest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChestRankingTest {
	private static Chest chest(String name, double value, double cost, boolean opened) {
		return new Chest(name, -1, value, cost, 0, opened);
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
		assertEquals("Obsidian", new ChestRanking(chests, 300_000).second.name());
		assertNull(new ChestRanking(chests, 600_000).second);
	}

	@Test
	void openedChestsAreNeverBest() {
		var r = new ChestRanking(List.of(chest("Bedrock", 9_000_000, 2_000_000, true), chest("Emerald", 700_000, 500_000, false),
				chest("Gold", 200_000, 100_000, false)), 0);
		assertEquals("Emerald", r.best.name());
		assertNull(r.second); // only two chests per run
		assertEquals("§8Bedrock (opened)", r.lines().get(2).text());
	}

	@Test
	void nothingIsBestWhenEverythingLosesMoney() {
		var r = new ChestRanking(List.of(chest("Gold", 10_000, 100_000, false), chest("Diamond", 20_000, 250_000, false)), 0);
		assertNull(r.best);
		assertNull(r.second);
		assertTrue(r.lines().get(0).text().contains("-90K"));
		assertNull(new ChestRanking(List.of(), 0).best);
	}
}
