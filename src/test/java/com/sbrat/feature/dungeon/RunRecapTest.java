package com.sbrat.feature.dungeon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunRecapTest {
	@Test
	void aWonRun() {
		RunRecap r = new RunRecap();
		assertFalse(r.onLine("[BOSS] Necron: All this, for nothing..."));
		assertTrue(r.onLine("                 Team Score: 304 (S+)"));
		assertFalse(r.onLine("      ☠ Defeated Maxor, Storm, Goldor, and Necron in 06m 40s (NEW RECORD!)")); // ends only once
		assertFalse(r.onLine("  > EXTRA STATS <"));
		assertTrue(r.over() && r.won());
		assertEquals(304, r.score());
		assertEquals("S+", r.rank());
		assertEquals(400_000, r.time());
	}

	@Test
	void aLostRun() {
		RunRecap r = new RunRecap();
		assertTrue(r.onLine("> EXTRA STATS <"));
		assertTrue(r.over());
		assertFalse(r.won());
		assertEquals(-1, r.score());
	}

	@Test
	void chatDoesNotEndIt() {
		RunRecap r = new RunRecap();
		assertFalse(r.onLine("Party > [MVP+] Squeakers: Team Score: 300 (S+) lets go"));
		assertFalse(r.onLine("[MVP+] Squeakers: > EXTRA STATS <"));
		assertFalse(r.over());
		r.onLine("Team Score: 270 (S)");
		r.reset();
		assertFalse(r.over());
		assertEquals(-1, r.score());
	}
}
