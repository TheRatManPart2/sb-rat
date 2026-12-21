package com.sbrat.feature.dungeon;

import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MapGridTest {
	/** A blank map with a filled square. */
	private static byte[] map(int x, int y, int size, byte color) {
		byte[] c = new byte[128 * 128];
		fill(c, x, y, size, color);
		return c;
	}

	private static void fill(byte[] c, int x, int y, int size, byte color) {
		for (int dy = 0; dy < size; dy++) for (int dx = 0; dx < size; dx++) c[x + dx + (y + dy) * 128] = color;
	}

	@Test
	void findsTheEntranceSquare() {
		// 6x6 floor: 16 px rooms, 4 px gaps, grid starting at pixel 5. Entrance in column 2, row 5.
		MapGrid.Layout l = MapGrid.find(map(5 + 2 * 20, 5 + 5 * 20, 16, MapGrid.GREEN));
		assertNotNull(l);
		assertEquals(16, l.roomSize());
		assertEquals(5, l.offsetX());
		assertEquals(5, l.offsetY());
		assertEquals(2, l.entranceCol());
		assertEquals(5, l.entranceRow());
		assertEquals(6, l.cols());
		assertEquals(6, l.rows());
	}

	@Test
	void ignoresATickMark() {
		byte[] c = map(30, 30, 16, (byte) 63);
		fill(c, 36, 36, 4, MapGrid.GREEN); // a green tick inside a brown room
		assertNull(MapGrid.find(c));
	}

	@Test
	void squaresLineUpWithGridSegments() {
		MapGrid.Layout l = MapGrid.find(map(5 + 2 * 20, 5 + 5 * 20, 16, MapGrid.GREEN));
		Seg entrance = new Seg(-200 + 2 * 32, -200 + 5 * 32);
		assertEquals(new Seg(-200, -200), l.seg(entrance, 0, 0));
		assertEquals(new Seg(-40, -72), l.seg(entrance, 5, 4));
		assertEquals(5, l.col(entrance, new Seg(-40, -72)));
		assertEquals(4, l.row(entrance, new Seg(-40, -72)));
	}

	@Test
	void entranceFromYourMarker() {
		MapGrid.Layout l = MapGrid.find(map(5 + 2 * 20, 5 + 5 * 20, 16, MapGrid.GREEN));
		// You're in the square at column 4, row 1 (pixels 85..100, 25..40), standing in segment (-72, -168).
		Seg e = l.entranceFrom(90, 30, new Seg(-72, -168));
		assertEquals(new Seg(-136, -40), e);
		// In the gap just right of that square it's still that square.
		assertEquals(e, l.entranceFrom(102, 30, new Seg(-72, -168)));
	}

	@Test
	void greenTickMeansAllFound() {
		byte[] c = map(5 + 2 * 20, 5 + 5 * 20, 16, MapGrid.GREEN);
		fill(c, 5, 5, 16, (byte) 63);
		MapGrid.Layout l = MapGrid.find(c);
		assertFalse(MapGrid.greenTick(c, l, 0, 0));
		fill(c, 12, 12, 3, MapGrid.GREEN);
		assertTrue(MapGrid.greenTick(c, l, 0, 0));
		assertFalse(MapGrid.greenTick(c, l, 2, 5)); // the entrance itself is green, not ticked
	}

	@Test
	void sweepVisitsEveryBlockOnce() {
		int total = 31 * 31 * 36 * 3;
		Set<Integer> seen = new HashSet<>();
		for (int k = 0; k < total; k++) assertTrue(seen.add(SecretWaypoints.sweepIndex(k, total)));
		assertEquals(total, seen.size());
	}
}
