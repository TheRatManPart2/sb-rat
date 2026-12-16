package com.sbrat.feature.dungeon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DungeonScoreTest {
	@Test
	void timeScoreFollowsHypixelSteps() {
		assertEquals(100, DungeonScore.timeScore(500, 600));
		assertEquals(95, DungeonScore.timeScore(660, 600));  // 10 % over
		assertEquals(90, DungeonScore.timeScore(720, 600));  // 20 % over
		assertEquals(85, DungeonScore.timeScore(840, 600));  // 40 % over
		assertTrue(DungeonScore.timeScore(6000, 600) >= 0);
	}

	@Test
	void perfectRunIsSPlus() {
		var in = new DungeonScore.Input("F7", 100, 100, 30, 5, 0, 0, 500, false, false);
		assertEquals(305, DungeonScore.score(in));
		assertEquals("S+", DungeonScore.rank(DungeonScore.score(in)));
	}

	@Test
	void penaltiesLowerTheScore() {
		var clean = new DungeonScore.Input("F7", 100, 100, 30, 5, 0, 0, 500, false, false);
		var messy = new DungeonScore.Input("F7", 100, 100, 30, 5, 2, 1, 500, false, false);
		assertEquals(DungeonScore.score(clean) - 14, DungeonScore.score(messy)); // 2 deaths x2 + a puzzle x10
	}

	@Test
	void bonusesAndPaul() {
		var base = new DungeonScore.Input("F6", 85, 100, 30, 0, 0, 0, 300, false, false);
		var bonus = new DungeonScore.Input("F6", 85, 100, 30, 9, 0, 0, 300, true, true);
		assertEquals(DungeonScore.score(base) + 5 + 2 + 10, DungeonScore.score(bonus)); // crypts cap at 5
	}

	@Test
	void secretsShowWithoutTrailingZero() {
		assertEquals("82", DungeonScore.pct(82.0));
		assertEquals("82.5", DungeonScore.pct(82.5));
	}
}
