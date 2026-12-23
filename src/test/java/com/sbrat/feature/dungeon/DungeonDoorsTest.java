package com.sbrat.feature.dungeon;

import com.sbrat.feature.dungeon.DungeonDoors.Door;
import com.sbrat.feature.dungeon.DungeonDoors.Kind;
import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DungeonDoorsTest {
	private static Seg seg(int col, int row) {
		return new Seg(-200 + col * 32, -200 + row * 32);
	}

	private static Set<Seg> link(Seg a, Seg b) {
		return Set.of(a, b);
	}

	@Test
	void onlyTheNextWitherDoorIsNext() {
		// Rooms in a row: 0 - 1 =first= 2 - 3 =second= 4
		Door first = new Door(Kind.WITHER, null, seg(1, 0), seg(2, 0));
		Door second = new Door(Kind.WITHER, null, seg(3, 0), seg(4, 0));
		Set<Set<Seg>> open = new HashSet<>(Set.of(link(seg(0, 0), seg(1, 0)), link(seg(2, 0), seg(3, 0))));
		Set<Seg> reached = new HashSet<>(Set.of(seg(0, 0)));

		DungeonDoors.expand(reached, (a, b) -> open.contains(link(a, b)));
		assertEquals(Set.of(seg(0, 0), seg(1, 0)), reached);
		assertTrue(DungeonDoors.isNext(first, reached));
		assertFalse(DungeonDoors.isNext(second, reached));

		// The first door opens: now the second one is next.
		open.add(link(seg(1, 0), seg(2, 0)));
		DungeonDoors.expand(reached, (a, b) -> open.contains(link(a, b)));
		assertTrue(DungeonDoors.isNext(second, reached));
	}

	@Test
	void staysOnTheGrid() {
		Set<Seg> reached = new HashSet<>(Set.of(seg(0, 0)));
		DungeonDoors.expand(reached, (a, b) -> true);
		assertEquals(36, reached.size());
	}
}
