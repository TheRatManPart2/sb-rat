package com.sbrat.feature.dungeon;

import com.sbrat.feature.dungeon.RoomMatcher.Seg;

/**
 * Where the dungeon's rooms are on Hypixel's dungeon map. The map draws each 32-block grid segment as a
 * square of {@code roomSize} pixels (16 or 18, depending on how big the floor is) with a 4 pixel gap; the
 * entrance is the green one. Knowing which grid segment the entrance is in, every map square lines up with
 * one segment. Pure logic (map colours in, positions out) so it can be unit tested.
 */
public final class MapGrid {
	/** Map colour ids Hypixel uses: the entrance room (and the "all secrets found" tick) is green. */
	public static final byte GREEN = 30;
	public static final byte WHITE = 34;
	private static final int MAP = 128;

	/**
	 * The grid on one map: the top-left pixel of the entrance square, the square size, and the pixel offset of
	 * the first column and row (the entrance's position modulo one step).
	 */
	public record Layout(int entranceX, int entranceY, int roomSize) {
		public int step() { return roomSize + 4; }
		public int offsetX() { return Math.floorMod(entranceX, step()); }
		public int offsetY() { return Math.floorMod(entranceY, step()); }
		public int entranceCol() { return (entranceX - offsetX()) / step(); }
		public int entranceRow() { return (entranceY - offsetY()) / step(); }
		/** How many columns / rows fit on the map. */
		public int cols() { return (MAP - offsetX() + 4) / step(); }
		public int rows() { return (MAP - offsetY() + 4) / step(); }
		/** Top-left map pixel of a column / row. */
		public int x(int col) { return offsetX() + col * step(); }
		public int y(int row) { return offsetY() + row * step(); }
		/** The column / row a map pixel is in (a gap counts as the square to its left / above, split in the middle). */
		public int colAt(int px) { return Math.floorDiv(px + 2 - offsetX(), step()); }
		public int rowAt(int py) { return Math.floorDiv(py + 2 - offsetY(), step()); }

		/** The grid segment drawn at a column and row, given the entrance's segment. */
		public Seg seg(Seg entrance, int col, int row) {
			return new Seg(entrance.x() + (col - entranceCol()) * 32, entrance.z() + (row - entranceRow()) * 32);
		}

		/** The column / row of a grid segment, given the entrance's segment. */
		public int col(Seg entrance, Seg s) { return entranceCol() + Math.floorDiv(s.x() - entrance.x(), 32); }
		public int row(Seg entrance, Seg s) { return entranceRow() + Math.floorDiv(s.z() - entrance.z(), 32); }

		/**
		 * The entrance's segment worked out from where you are: your map marker's pixel and your own segment.
		 * Used when Mort (who stands in the entrance) isn't loaded.
		 */
		public Seg entranceFrom(int markerX, int markerY, Seg playerSeg) {
			int dc = entranceCol() - colAt(markerX), dr = entranceRow() - rowAt(markerY);
			return new Seg(playerSeg.x() + dc * 32, playerSeg.z() + dr * 32);
		}
	}

	private MapGrid() {}

	public static byte color(byte[] colors, int x, int y) {
		if (x < 0 || y < 0 || x >= MAP || y >= MAP || colors == null || colors.length < MAP * MAP) return -1;
		return colors[x + y * MAP];
	}

	/** Finds the green entrance square (at least 10 pixels each way, which a tick mark never is), or null. */
	public static Layout find(byte[] colors) {
		if (colors == null || colors.length < MAP * MAP) return null;
		for (int y = 0; y < MAP; y++) {
			for (int x = 0; x < MAP; x++) {
				if (color(colors, x, y) != GREEN || color(colors, x - 1, y) == GREEN || color(colors, x, y - 1) == GREEN) continue;
				int w = 0, h = 0;
				while (color(colors, x + w, y) == GREEN) w++;
				while (color(colors, x, y + h) == GREEN) h++;
				if (w >= 10 && w <= 30 && h >= 10) return new Layout(x, y, w);
			}
		}
		return null;
	}

	/**
	 * Whether Hypixel has put its green tick (every secret found) on a square: a green pixel near its middle
	 * while the square itself isn't green (the entrance is).
	 */
	public static boolean greenTick(byte[] colors, Layout l, int col, int row) {
		int x = l.x(col), y = l.y(row), half = l.roomSize() / 2;
		if (color(colors, x + 1, y + 1) == GREEN) return false;
		for (int dy = -3; dy <= 3; dy++) {
			for (int dx = -3; dx <= 3; dx++) {
				if (color(colors, x + half + dx, y + half + dy) == GREEN) return true;
			}
		}
		return false;
	}
}
