package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Floor 7 terminal helpers: highlights what to click. You click; nothing is automated. */
public final class Terminals {
	private Terminals() {}

	static boolean on() {
		return SkyToolsConfig.get().solvers.terminals;
	}

	/** "Click in order!": the next pane in green, the two after it fainter. */
	public static final class Order extends ContainerSolver {
		public Order() { super("Terminal: order", "^Click in order!$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			List<int[]> todo = new ArrayList<>(); // {count, slot}
			for (int i = 0; i < board.size(); i++) {
				Cell s = board.get(i);
				if (isPane(s, "red")) todo.add(new int[]{s.count(), i});
			}
			todo.sort((a, b) -> Integer.compare(a[0], b[0]));
			int[] alpha = {0xB0, 0x60, 0x30};
			for (int k = 0; k < Math.min(3, todo.size()); k++) {
				int slot = todo.get(k)[1];
				if (k == 0) out.mark(slot, (alpha[0] << 24) | 0x55FF55);
				else out.tint(slot, (alpha[k] << 24) | 0x55FF55);
			}
		}
	}

	/** "What starts with: 'X'?": every item starting with that letter you haven't clicked yet. */
	public static final class StartsWith extends ContainerSolver {
		/** Items that shine by themselves, so shining doesn't mean they're done. */
		private static final Set<String> SHINY = Set.of("nether_star", "enchanted_golden_apple", "experience_bottle",
				"enchanted_book", "written_book", "end_crystal");
		/** How long a click hides an item. If it isn't marked as done by then, the click didn't count. */
		private static final long CLICK_MS = 1500;

		private final Map<Integer, Long> clicked = new HashMap<>();
		private String letter = "";

		public StartsWith() { super("Terminal: starts with", "^What starts with: '([A-Z])'\\?$"); }

		@Override public boolean enabled() { return on(); }

		@Override public void reset() { clicked.clear(); }

		boolean wanted(Cell s) {
			boolean done = s.foil() && (!SHINY.contains(path(s)) || s.stack().isEnchanted());
			if (s.isEmpty() || done || path(s).endsWith("_stained_glass_pane")) return false;
			String n = s.name();
			return groups.length > 0 && n.toUpperCase(Locale.ROOT).startsWith(groups[0]);
		}

		@Override
		public void clicked(int slot, int button, Board board) {
			newLetter();
			if (wanted(board.get(slot))) clicked.put(slot, System.currentTimeMillis());
		}

		/** The next terminal can open right after this one: what you clicked there says nothing about it. */
		private void newLetter() {
			if (groups.length == 0 || letter.equals(groups[0])) return;
			letter = groups[0];
			clicked.clear();
		}

		/** Whether a click on this item still hides it. Shiny items may never show they're done, so theirs stays. */
		private boolean justClicked(int slot, Cell s) {
			Long at = clicked.get(slot);
			return at != null && (SHINY.contains(path(s)) || System.currentTimeMillis() - at < CLICK_MS);
		}

		@Override
		public void draw(Board board, Overlay out) {
			newLetter();
			for (int i = 0; i < board.size(); i++) {
				if (!justClicked(i, board.get(i)) && wanted(board.get(i))) out.mark(i, 0x9055FF55);
			}
		}
	}

	/** "Select all the X items!": every item of that color not yet selected. */
	public static final class SelectColor extends ContainerSolver {
		public SelectColor() { super("Terminal: select color", "^Select all the ([A-Z ]+) items!$"); }

		@Override public boolean enabled() { return on(); }

		/** "LIGHT BLUE" -> "light_blue"; Hypixel still says SILVER for light gray. Public for the self-test. */
		public static String target(String fromTitle) {
			String t = fromTitle.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
			return t.equals("silver") ? "light_gray" : t;
		}

		@Override
		public void draw(Board board, Overlay out) {
			if (groups.length == 0) return;
			String want = target(groups[0]);
			for (int i = 0; i < board.size(); i++) {
				Cell s = board.get(i);
				if (!s.isEmpty() && !s.foil() && color(s).equals(want) && !isPane(s, "black")) out.mark(i, 0x9055FF55);
			}
		}
	}

	/** "Correct all the panes!": the red panes still to click. */
	public static final class Panes extends ContainerSolver {
		public Panes() { super("Terminal: correct panes", "^Correct all the panes!$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < board.size(); i++) {
				if (isPane(board.get(i), "red")) out.mark(i, 0x9055FF55);
			}
		}
	}

	/**
	 * "Change all to same color!": each pane shows how many clicks it needs to reach the most common color —
	 * a plain number is left clicks, a minus number is right clicks.
	 */
	public static final class SameColor extends ContainerSolver {
		static final String[] CYCLE = {"red", "orange", "yellow", "green", "blue"};

		public SameColor() { super("Terminal: same color", "^Change all to same color!$"); }

		@Override public boolean enabled() { return on(); }

		static int indexOf(Cell s) {
			for (int i = 0; i < CYCLE.length; i++) if (isPane(s, CYCLE[i])) return i;
			return -1;
		}

		/** Slot -> clicks (positive = left click, negative = right click). Public for the self-test. */
		public static Map<Integer, Integer> clicks(Board board) {
			int[] count = new int[CYCLE.length];
			Map<Integer, Integer> colors = new HashMap<>();
			for (int i = 0; i < board.size(); i++) {
				int c = indexOf(board.get(i));
				if (c >= 0) {
					colors.put(i, c);
					count[c]++;
				}
			}
			int target = 0;
			for (int i = 1; i < count.length; i++) if (count[i] > count[target]) target = i;
			Map<Integer, Integer> out = new HashMap<>();
			for (Map.Entry<Integer, Integer> e : colors.entrySet()) {
				int fwd = Math.floorMod(target - e.getValue(), CYCLE.length);
				int back = Math.floorMod(e.getValue() - target, CYCLE.length);
				int n = fwd <= back ? fwd : -back;
				if (n != 0) out.put(e.getKey(), n);
			}
			return out;
		}

		@Override
		public void draw(Board board, Overlay out) {
			for (Map.Entry<Integer, Integer> e : clicks(board).entrySet()) {
				int n = e.getValue();
				out.tint(e.getKey(), n > 0 ? 0x5055FF55 : 0x50FFAA00);
				out.label(e.getKey(), String.valueOf(n), n > 0 ? 0xFFFFFFFF : 0xFFFFDD55);
			}
		}
	}

	/**
	 * "Click the button on time!" (Melody): marks the target column in the row that's playing and turns its
	 * button green at the moment the moving pane lines up with it.
	 */
	public static final class Melody extends ContainerSolver {
		public Melody() { super("Terminal: melody", "^Click the button on time!$"); }

		@Override public boolean enabled() { return on(); }

		@Override
		public void draw(Board board, Overlay out) {
			int rows = board.size() / 9;
			if (rows < 6) return;
			int target = -1;
			for (int col = 0; col < 9; col++) {
				Cell s = board.get(col);
				if (isPane(s, "magenta") || isPane(s, "purple")) { target = col; break; }
			}
			if (target < 0) return;
			for (int row = 1; row < rows - 1; row++) {
				int moving = -1, button = -1;
				for (int col = 0; col < 9; col++) {
					Cell s = board.get(row * 9 + col);
					if (isPane(s, "lime")) moving = col;
					if (path(s).equals("lime_terracotta")) button = row * 9 + col;
				}
				if (moving < 0 || button < 0) continue;
				out.tint(row * 9 + target, 0x40FFFFFF);
				if (moving == target) out.mark(button, 0xC055FF55);
				else out.tint(button, 0x40FF5555);
			}
		}
	}
}
