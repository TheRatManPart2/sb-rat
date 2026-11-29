package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fossil Excavator (Glacite Tunnels): from the tiles you've uncovered, works out where the fossil can still
 * be (every fossil, every way it can face, every position) and shows the chance on each covered tile. The
 * best tile to dig next is outlined. You still click every tile yourself.
 */
public final class FossilSolver extends ContainerSolver {
	static final int W = 9, H = 6;
	private static final Pattern PROGRESS = Pattern.compile("Fossil Excavation Progress: (\\d{1,3}(?:\\.\\d)?)%");

	/** A fossil: its shape ('#' = fossil), the ways it can be turned, and how many tiles it has. */
	record Fossil(String name, String[] shape, String[] turns) {
		int tiles() {
			int n = 0;
			for (String r : shape) for (char c : r.toCharArray()) if (c == '#') n++;
			return n;
		}
	}

	static final List<Fossil> FOSSILS = List.of(
			new Fossil("Claw", new String[]{".#....", "####..", ".##.#.", ".#.#.#", "..#.#."}, new String[]{"R0", "R180", "F90", "F180"}),
			new Fossil("Tusk", new String[]{"....#", ".#..#", "#...#", ".#.#.", "..#.."}, new String[]{"R0", "R90", "R180", "F270"}),
			new Fossil("Ugly", new String[]{"..##..", ".####.", "######", ".####."}, new String[]{"R0", "R90", "R180", "R270"}),
			new Fossil("Helix", new String[]{"#####", "#...#", "#.#.#", "#.###"}, new String[]{"R0", "R90", "R180", "F270"}),
			new Fossil("Webbed", new String[]{"...#...", "#..#..#", ".#.#.#.", "..###.."}, new String[]{"R0", "F0"}),
			new Fossil("Footprint", new String[]{"#.#.#", "#.#.#", ".###.", ".###.", "..#.."}, new String[]{"R0", "R90", "R180", "R270"}),
			new Fossil("Clubbed", new String[]{"......##", ".#....##", "#....#..", ".####..."}, new String[]{"R0", "R180", "F0", "F180"}),
			new Fossil("Spine", new String[]{"..##..", ".####.", "######"}, new String[]{"R0", "R90", "R180", "R270"}));

	/** Tile states read from the menu. */
	public static final char UNKNOWN = '?', EMPTY = '.', FOSSIL = '#';

	public FossilSolver() {
		super("Fossil Excavator", "^Fossil Excavator$");
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().mining.fossilSolver;
	}

	static boolean[][] grid(String[] shape) {
		boolean[][] g = new boolean[shape.length][shape[0].length()];
		for (int y = 0; y < shape.length; y++) for (int x = 0; x < shape[y].length(); x++) g[y][x] = shape[y].charAt(x) == '#';
		return g;
	}

	/** Turned clockwise a quarter: new[x][H-1-y]... as rows of the result. */
	static boolean[][] rotate(boolean[][] g) {
		int h = g.length, w = g[0].length;
		boolean[][] out = new boolean[w][h];
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out[x][h - 1 - y] = g[y][x];
		return out;
	}

	/** Upside down (rows reversed). */
	static boolean[][] flip(boolean[][] g) {
		boolean[][] out = new boolean[g.length][];
		for (int y = 0; y < g.length; y++) out[y] = g[g.length - 1 - y].clone();
		return out;
	}

	static boolean[][] turn(boolean[][] g, String how) {
		boolean[][] out = how.startsWith("F") ? flip(g) : g;
		for (int i = 0; i < Integer.parseInt(how.substring(1)) / 90; i++) out = rotate(out);
		return out;
	}

	/**
	 * Chance (0..1) that each tile hides fossil, given the board ('?' covered, '.' dug and empty, '#' dug fossil;
	 * index y*9+x) and the progress percent shown (NaN if unknown). Public for the self-test.
	 */
	public static double[] chances(char[] board, double progress) {
		int found = 0;
		for (char c : board) if (c == FOSSIL) found++;
		int[] hits = new int[W * H];
		int total = 0;
		for (Fossil f : FOSSILS) {
			// The progress number tells which fossil it is: each dug fossil tile is worth 100 / tiles percent.
			if (!Double.isNaN(progress) && found > 0 && Math.abs(progress - found * 100.0 / f.tiles()) > 0.6) continue;
			boolean[][] base = grid(f.shape());
			for (String how : f.turns()) {
				boolean[][] s = turn(base, how);
				int h = s.length, w = s[0].length;
				for (int oy = 0; oy + h <= H; oy++) {
					for (int ox = 0; ox + w <= W; ox++) {
						if (!fits(board, s, ox, oy)) continue;
						total++;
						for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
							int i = (oy + y) * W + ox + x;
							if (s[y][x] && board[i] == UNKNOWN) hits[i]++;
						}
					}
				}
			}
		}
		double[] out = new double[W * H];
		if (total == 0) return out;
		for (int i = 0; i < out.length; i++) out[i] = hits[i] / (double) total;
		return out;
	}

	private static boolean fits(char[] board, boolean[][] s, int ox, int oy) {
		for (int y = 0; y < H; y++) {
			for (int x = 0; x < W; x++) {
				int sy = y - oy, sx = x - ox;
				boolean covered = sy >= 0 && sx >= 0 && sy < s.length && sx < s[0].length && s[sy][sx];
				char c = board[y * W + x];
				if (c == FOSSIL && !covered) return false; // every dug fossil tile belongs to the fossil
				if (c == EMPTY && covered) return false;   // and the fossil isn't under a dug empty tile
			}
		}
		return true;
	}

	@Override
	public void draw(Board board, Overlay out) {
		if (board.size() < W * H) return;
		char[] tiles = new char[W * H];
		double progress = Double.NaN;
		for (int i = 0; i < W * H; i++) {
			Cell c = board.get(i);
			tiles[i] = c.path().equals("white_stained_glass_pane") ? FOSSIL : c.path().equals("brown_stained_glass_pane") ? UNKNOWN : EMPTY;
			if (tiles[i] == FOSSIL && Double.isNaN(progress)) {
				for (String l : c.lore()) {
					Matcher m = PROGRESS.matcher(l);
					if (m.find()) progress = Double.parseDouble(m.group(1));
				}
			}
		}
		double[] chance = chances(tiles, progress);
		int best = -1;
		for (int i = 0; i < chance.length; i++) {
			if (tiles[i] != UNKNOWN || chance[i] <= 0) continue;
			if (best < 0 || chance[i] > chance[best]) best = i;
			int pct = (int) Math.round(chance[i] * 100);
			out.label(i, String.valueOf(pct), pct >= 50 ? 0xFF55FF55 : pct >= 20 ? 0xFFFFFF55 : 0xFFAAAAAA);
		}
		if (best >= 0) out.mark(best, 0x9055FF55);
	}

	/** For the self-test: all shapes have the tile counts Hypixel shows (13, 8, 16, 14, 10, 13, 11, 12). */
	public static List<Integer> tileCounts() {
		List<Integer> out = new ArrayList<>();
		for (Fossil f : FOSSILS) out.add(f.tiles());
		return out;
	}
}
