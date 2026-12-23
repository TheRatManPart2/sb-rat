package com.sbrat.feature.dungeon;

import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarredMobsTest {
	@Test
	void onlyTheRoomYoureInCounts() {
		Set<Seg> wide = Set.of(new Seg(-200, -200), new Seg(-168, -200)); // a 1x2 room
		assertTrue(StarredMobs.inRoom(wide, -185, -185));
		assertTrue(StarredMobs.inRoom(wide, -140, -185)); // its other half
		assertFalse(StarredMobs.inRoom(wide, -185, -160)); // the room to the south
		assertFalse(StarredMobs.inRoom(wide, -130, -185)); // the room to the east
	}

	@Test
	void everythingCountsOffTheGrid() {
		assertTrue(StarredMobs.inRoom(Set.of(), 50, 50));
	}
}
