package com.sbrat.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudPlaceTest {
	private static HudPlace at(String mode, String area) {
		return HudPlace.detect(false, mode, area, false, false, false);
	}

	@Test
	void byIsland() {
		assertEquals(HudPlace.MINING, at("mining_3", "Dwarven Mines"));
		assertEquals(HudPlace.GARDEN, at("garden", "Garden"));
		assertEquals(HudPlace.KUUDRA, at("kuudra", ""));
		assertEquals(HudPlace.EVERYWHERE, at("hub", "Hub"));
		assertEquals(HudPlace.EVERYWHERE, at("dynamic", "Private Island"));
		assertEquals(HudPlace.CRIMSON, at("", "Crimson Isle")); // before /locraw answers
		assertNull(at("", "")); // just switched servers: not known yet
	}

	@Test
	void whatYouDoWinsOverWhereYouAre() {
		assertEquals(HudPlace.FISHING, HudPlace.detect(false, "crimson_isle", "Crimson Isle", true, true, false));
		assertEquals(HudPlace.COMBAT, HudPlace.detect(false, "crimson_isle", "Crimson Isle", false, true, false));
		assertEquals(HudPlace.COMBAT, HudPlace.detect(false, "hub", "Hub", false, false, true));
		assertEquals(HudPlace.GARDEN, HudPlace.detect(false, "garden", "Garden", false, true, true)); // a quest left open
		assertEquals(HudPlace.DUNGEONS, HudPlace.detect(true, "", "", true, true, true));
	}

	@Test
	void hiddenAtFirst() {
		assertTrue(HudPlace.DUNGEONS.hidesAtFirst("calendar"));
		assertTrue(HudPlace.GARDEN.hidesAtFirst("fishing_tracker"));
		assertFalse(HudPlace.FISHING.hidesAtFirst("fishing_tracker"));
		assertFalse(HudPlace.GARDEN.hidesAtFirst("calendar"));
		assertFalse(HudPlace.DUNGEONS.hidesAtFirst("dungeon_map"));
		assertFalse(HudPlace.EVERYWHERE.hidesAtFirst("slayer"));
	}
}
