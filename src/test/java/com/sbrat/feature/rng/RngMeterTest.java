package com.sbrat.feature.rng;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RngMeterTest {
	@Test
	void countsTheOneThatDropsIt() {
		assertEquals(3, RngMeter.until(1000, 2000, 500));
		assertEquals(4, RngMeter.until(999, 2000, 500));
		assertEquals(1, RngMeter.until(2000, 2000, 500)); // full: the next one is guaranteed
		assertEquals(-1, RngMeter.until(-1, 2000, 500));
		assertEquals(-1, RngMeter.until(0, 0, 500));
		assertEquals(-1, RngMeter.until(0, 2000, 0));
	}

	@Test
	void knowsWhichMeter() {
		assertEquals("zombie", RngMeter.keyOf("Revenant Horror RNG Meter"));
		assertEquals("blaze", RngMeter.keyOf("Inferno Demonlord"));
		assertEquals("F7", RngMeter.keyOf("Catacombs (F7) RNG Meter"));
		assertEquals("F5", RngMeter.keyOf("The Catacombs - Floor V"));
		assertEquals("M3", RngMeter.keyOf("Master Mode Catacombs - Floor III"));
		assertEquals("", RngMeter.keyOf("Crystal Nucleus RNG Meter"));
	}

	@Test
	void onlySRunsFillIt() {
		assertEquals(304, RngMeter.scoreGain(304, "S+"));
		assertEquals(196, RngMeter.scoreGain(280, "S"));
		assertEquals(0, RngMeter.scoreGain(250, "A"));
		var m = RngMeter.TEAM_SCORE.matcher("Team Score: 304 (S+)");
		assertTrue(m.find());
		assertEquals("S+", m.group(2));
		assertEquals(1300, RngMeter.afterRun(1000, 2000, 300));
		assertEquals(400, RngMeter.afterRun(2100, 2000, 300));
	}

	@Test
	void readsMenuItems() {
		var meter = RngMeter.read(List.of("Selected Drop", "Necron's Handle", "", "Progress: 4.5%", "12,345/274,119", "", "Stored Dungeon Score: 12,345"));
		assertEquals("Necron's Handle", meter.goal());
		assertEquals(274_119, meter.need());
		assertEquals(12_345, meter.stored());
		var drop = RngMeter.read(List.of("Slayer XP: 728,269/2.5M", "SELECTED"));
		assertTrue(drop.selected());
		assertEquals(2_500_000, drop.need());
		assertTrue(Double.isNaN(drop.stored()));
		assertEquals(5, RngMeter.read(List.of("5 Stored XP")).stored());
	}

	@Test
	void readsTheListAndThePick() {
		var list = RngMeter.parse("{\"slayer\":{\"Revenant Horror\":{\"WARDEN_HEART\":2500000}},\"catacombs\":{\"M7\":{\"NECRON_HANDLE\":231566}}}");
		assertEquals(2_500_000, list.get("zombie").get("WARDEN_HEART"));
		assertEquals(231_566, list.get("M7").get("NECRON_HANDLE"));
		var m = RngMeter.SET.matcher("You set your Revenant Horror RNG Meter to drop Warden Heart!");
		assertTrue(m.matches());
		assertEquals("Warden Heart", m.group(2));
	}
}
