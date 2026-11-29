package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Experimentation Table helpers. They remember what the table shows you and highlight what to click next
 * (and show remembered items again once they're hidden). You still do every click yourself.
 */
public final class Experiments {
	/** The instructions / timer item at the bottom of every experiment. */
	static final int INSTRUCTIONS = 49;
	private static final String REMEMBER = "Remember the pattern!";

	private Experiments() {}

	static boolean onBoard(int slot) {
		return slot >= 9 && slot <= 44;
	}

	/**
	 * Chronomatron: colors light up (glint) one after another, then you repeat them. Each round replays the
	 * whole chain plus one new color; SB-Rat keeps the chain and highlights the color to click next.
	 */
	public static final class Chronomatron extends ContainerSolver {
		enum Phase { REMEMBER, WAIT, SHOW, END }

		private Phase phase = Phase.REMEMBER;
		private final List<String> chain = new ArrayList<>();
		/** How many colors of the chain have been replayed so far this round. */
		private int replayed;
		/** The slot lit up right now (-1 = none). */
		private int lit = -1;
		/** Index in the chain of the next color to click. */
		private int next;

		public Chronomatron() {
			super("Chronomatron", "^Chronomatron \\(\\w+\\)$");
		}

		@Override public boolean enabled() { return SkyToolsConfig.get().solvers.chronomatron; }

		@Override
		public void reset() {
			phase = Phase.REMEMBER;
			chain.clear();
			replayed = 0;
			lit = -1;
			next = 0;
		}

		public List<String> chain() { return chain; }

		public String phase() { return phase.name(); }

		@Override
		public void slotChanged(int slot, Cell cell) {
			if (slot == INSTRUCTIONS) {
				String n = cell.name();
				if (phase == Phase.WAIT && n.startsWith("Timer: ")) {
					phase = Phase.SHOW;
					next = 0;
				} else if (phase == Phase.END && !n.startsWith("Timer: ") && !n.isEmpty()) {
					if (n.equals(REMEMBER)) {
						replayed = 0;
						next = 0;
						lit = -1;
						phase = Phase.REMEMBER;
					} else {
						reset();
					}
				}
				return;
			}
			if (!onBoard(slot) || phase != Phase.REMEMBER) return;
			if (lit < 0) {
				if (!cell.foil()) return;
				String c = color(cell);
				if (c.isEmpty()) return;
				if (chain.size() <= replayed) {
					chain.add(c);           // the new color at the end of this round's chain
					phase = Phase.WAIT;
				} else {
					replayed++;
				}
				lit = slot;
			} else if (slot == lit && !cell.foil()) {
				lit = -1;
			}
		}

		@Override
		public void clicked(int slot, int button, Board board) {
			if (phase != Phase.SHOW || next >= chain.size()) return;
			if (color(board.get(slot)).equals(chain.get(next)) && ++next >= chain.size()) phase = Phase.END;
		}

		@Override
		public void draw(Board board, Overlay out) {
			if (phase != Phase.SHOW || next >= chain.size()) return;
			String now = chain.get(next);
			String after = next + 1 < chain.size() ? chain.get(next + 1) : "";
			int first = -1;
			for (int i = 9; i <= 44; i++) {
				String c = color(board.get(i));
				if (c.equals(now)) {
					out.mark(i, 0xA055FF55);
					if (first < 0) first = i;
				} else if (!after.isEmpty() && c.equals(after)) {
					out.tint(i, 0x50FFFF55);
				}
			}
			if (first >= 0) out.label(first, (next + 1) + "/" + chain.size(), 0xFFFFFFFF);
		}
	}

	/**
	 * Ultrasequencer: numbered items are shown, then hidden. SB-Rat remembers where each number was,
	 * shows the numbers again on the hidden slots and highlights the next one to click.
	 */
	public static final class Ultrasequencer extends ContainerSolver {
		private final Map<Integer, Cell> numbers = new HashMap<>();
		private boolean showing;
		private int next = 1;

		public Ultrasequencer() {
			super("Ultrasequencer", "^Ultrasequencer \\(\\w+\\)$");
		}

		@Override public boolean enabled() { return SkyToolsConfig.get().solvers.ultrasequencer; }

		@Override
		public void reset() {
			numbers.clear();
			showing = false;
			next = 1;
		}

		public int next() { return next; }

		public boolean showing() { return showing; }

		static int number(Cell cell) {
			if (cell == null || cell.isEmpty()) return -1;
			String n = cell.name().trim();
			if (!n.matches("\\d{1,2}")) return -1;
			return Integer.parseInt(n);
		}

		@Override
		public void tick(Board board) {
			String instr = board.name(INSTRUCTIONS);
			if (instr.equals(REMEMBER)) {
				if (showing) {           // a new, longer round starts
					numbers.clear();
					showing = false;
				}
				for (int i = 9; i <= 44; i++) {
					Cell c = board.get(i);
					if (number(c) > 0) numbers.put(i, c.keep());
				}
			} else if (instr.startsWith("Timer: ") && !showing && !numbers.isEmpty()) {
				showing = true;
				next = 1;
			}
		}

		@Override
		public void clicked(int slot, int button, Board board) {
			if (showing && number(numbers.get(slot)) == next) next++;
		}

		@Override
		public void draw(Board board, Overlay out) {
			if (!showing) return;
			for (Map.Entry<Integer, Cell> e : numbers.entrySet()) {
				int n = number(e.getValue());
				if (number(board.get(e.getKey())) != n) out.reveal(e.getKey(), e.getValue().stack());
				if (n == next) out.mark(e.getKey(), 0x8055FF55);
				else if (n == next + 1) out.tint(e.getKey(), 0x40FFFF55);
			}
		}
	}

	/**
	 * Superpairs: every card you flip is remembered and drawn again once it's turned back over. Pairs you've
	 * already seen both halves of are outlined yellow; with one card up, its partner is outlined green.
	 */
	public static final class Superpairs extends ContainerSolver {
		private final Map<Integer, Cell> seen = new HashMap<>();
		private final Set<Integer> tiles = new HashSet<>();
		private int lastClicked = -1;

		public Superpairs() {
			super("Superpairs", "^Superpairs \\(\\w+\\)$");
		}

		@Override public boolean enabled() { return SkyToolsConfig.get().solvers.superpairs; }

		@Override
		public void reset() {
			seen.clear();
			tiles.clear();
			lastClicked = -1;
		}

		public Map<Integer, Cell> seen() { return seen; }

		/** A face-down card (a stained glass block, not a pane). */
		static boolean faceDown(Cell c) {
			String p = path(c);
			return p.endsWith("_stained_glass") || p.equals("glass");
		}

		@Override
		public void tick(Board board) {
			int end = Math.min(board.size(), 54);
			for (int i = 0; i < end; i++) {
				Cell c = board.get(i);
				if (faceDown(c)) {
					tiles.add(i);
				} else if (tiles.contains(i) && !c.isEmpty() && !isPane(c, "black")) {
					seen.put(i, c.keep());
				}
			}
		}

		@Override
		public void clicked(int slot, int button, Board board) {
			lastClicked = slot;
		}

		@Override
		public void draw(Board board, Overlay out) {
			// One card face up, waiting for its partner?
			Cell up = null;
			if (lastClicked >= 0 && !faceDown(board.get(lastClicked)) && seen.containsKey(lastClicked)) {
				for (int i : tiles) {
					if (board.name(i).equals("Click a second button!")) {
						up = seen.get(lastClicked);
						break;
					}
				}
			}
			for (Map.Entry<Integer, Cell> e : seen.entrySet()) {
				int slot = e.getKey();
				if (!faceDown(board.get(slot))) continue; // face up (or already matched): nothing to remind
				out.reveal(slot, e.getValue().stack());
				if (up != null && slot != lastClicked && e.getValue().same(up)) {
					out.mark(slot, 0x9055FF55);
				} else if (hasPartner(slot, e.getValue())) {
					out.mark(slot, 0x50FFFF55);
				}
			}
		}

		private boolean hasPartner(int slot, Cell cell) {
			for (Map.Entry<Integer, Cell> o : seen.entrySet()) {
				if (o.getKey() != slot && o.getValue().same(cell)) return true;
			}
			return false;
		}
	}
}
