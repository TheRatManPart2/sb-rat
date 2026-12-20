package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

/**
 * Melody's Harp ("Harp - Amazing Grace" and the other songs). Notes (wool) fall down seven columns towards a row of
 * terracotta buttons. The button under the lowest note gets marked: green with a border once the note is right
 * above it (click now), yellow with how many rows to go otherwise. You still click every note yourself.
 */
public final class Harp extends ContainerSolver {
	public Harp() { super("Melody's Harp", "^Harp - .+$"); }

	@Override public boolean enabled() { return SkyToolsConfig.get().solvers.harp; }

	/** A note: any wool block. */
	static boolean isNote(Cell c) {
		return path(c).endsWith("_wool");
	}

	static boolean isButton(Cell c) {
		String p = path(c);
		return p.endsWith("_terracotta") || p.equals("quartz_block");
	}

	/**
	 * For each column, the button slot and how many rows the lowest note in it still has to fall (0 = it's right above
	 * the button, click now). Returns {buttonSlot, rowsToGo} pairs; columns with no note are left out. Public for the
	 * self-test.
	 */
	public static java.util.List<int[]> notes(Board board) {
		java.util.List<int[]> out = new java.util.ArrayList<>();
		int rows = board.size() / 9;
		for (int col = 0; col < 9; col++) {
			int button = -1;
			for (int row = rows - 1; row >= 0; row--) {
				if (isButton(board.get(row * 9 + col))) { button = row * 9 + col; break; }
			}
			if (button < 9) continue;
			for (int row = button / 9 - 1; row >= 0; row--) {
				if (isNote(board.get(row * 9 + col))) {
					out.add(new int[]{button, button / 9 - 1 - row});
					break;
				}
			}
		}
		out.sort(java.util.Comparator.comparingInt(a -> a[1]));
		return out;
	}

	@Override
	public void draw(Board board, Overlay out) {
		java.util.List<int[]> notes = notes(board);
		for (int i = notes.size() - 1; i >= 0; i--) {
			int[] n = notes.get(i);
			if (n[1] == 0) {
				out.mark(n[0], 0x9055FF55);
			} else {
				out.tint(n[0], i == 0 ? 0x60FFFF55 : 0x30FFFF55);
				out.label(n[0], String.valueOf(n[1]), YELLOW);
			}
		}
	}
}
