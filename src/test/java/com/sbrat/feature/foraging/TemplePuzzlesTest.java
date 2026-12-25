package com.sbrat.feature.foraging;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TemplePuzzlesTest {
	private static final int SOUTH = 0, WEST = 1, NORTH = 2, EAST = 3;

	@Test
	void floorMatchesWall() {
		assertEquals(0, TemplePuzzles.turns(NORTH, WEST));
		assertEquals(0, TemplePuzzles.turns(EAST, SOUTH));
		assertEquals(0, TemplePuzzles.turns(SOUTH, EAST));
		assertEquals(0, TemplePuzzles.turns(WEST, NORTH));
	}

	@Test
	void shortestWayToTurn() {
		// The wall says north, so the floor has to point west.
		assertEquals(1, TemplePuzzles.turns(NORTH, SOUTH));
		assertEquals(2, TemplePuzzles.turns(NORTH, EAST));
		assertEquals(-1, TemplePuzzles.turns(NORTH, NORTH));
	}

	@Test
	void rarestColorFirst() {
		assertEquals(List.of("cyan", "yellow", "red", "brown", "orange"),
				TemplePuzzles.order(Map.of("orange", 30, "cyan", 4, "red", 12, "yellow", 8, "brown", 20)));
		assertEquals("light_blue", TemplePuzzles.glassColor("light_blue_stained_glass"));
		assertEquals("", TemplePuzzles.glassColor("sandstone"));
	}
}
