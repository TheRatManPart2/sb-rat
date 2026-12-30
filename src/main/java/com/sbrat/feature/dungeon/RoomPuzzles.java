package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Dungeon room puzzles that need the room's layout: Ice Fill, Ice Path (silverfish), Boulder, and the
 * Teleport Maze. Each one draws the way to go; you still walk, hit and click yourself.
 */
public final class RoomPuzzles {
	private RoomPuzzles() {}

	private static SkyToolsConfig.Solvers cfg() {
		return SkyToolsConfig.get().solvers;
	}

	private static RoomFrame frame;
	private static long roomKey = Long.MIN_VALUE;

	/** The puzzle room you're in (facing worked out from its door), or null. */
	public static RoomFrame frame() {
		return frame;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) {
			clearAll();
			return;
		}
		BlockPos p = mc.player.blockPosition();
		long key = BlockPos.asLong(RoomFrame.corner(p.getX()), 0, RoomFrame.corner(p.getZ()));
		if (key != roomKey) {
			roomKey = key;
			clearAll();
		}
		if (mc.player.tickCount % 10 == 0) {
			RoomFrame f = RoomFrame.at(mc.level, p);
			if (f != null) frame = f;
		}
		if (cfg().teleportMaze) tickTeleport(mc);
		if (frame == null || mc.player.tickCount % 5 != 0) return;
		if (cfg().iceFill) tickIceFill(mc.level);
		if (cfg().icePath) tickIcePath(mc);
		if (cfg().boulder) tickBoulder(mc.level);
	}

	private static void clearAll() {
		frame = null;
		iceBoards = null;
		icePaths.clear();
		silverfishPath = List.of();
		silverfishSig = "";
		boulderPath = List.of();
		boulderButton = null;
		boulderSig = "";
		pads.clear();
		usedPads.clear();
		padsScanned = false;
		lastPos = null;
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) return;
		RoomFrame f = frame;
		if (f != null) {
			if (cfg().iceFill) {
				for (List<Vec3> path : icePaths.values()) drawPath(path, 0xFF5555);
			}
			if (cfg().icePath && silverfishPath.size() > 1) {
				List<Vec3> pts = new ArrayList<>();
				for (int[] c : silverfishPath) pts.add(Vec3.atCenterOf(f.actual(23 - c[1], 67, 24 - c[0])));
				drawPath(pts, 0xFF5555);
			}
			if (cfg().boulder && boulderPath.size() > 1) {
				drawPath(boulderPath, 0xFFAA00);
				if (boulderButton != null) Waypoints.solid(new AABB(boulderButton).deflate(0.2), 0xFF5555, true);
			}
		}
		if (cfg().teleportMaze) renderTeleport(mc);
	}

	private static void drawPath(List<Vec3> pts, int rgb) {
		for (int i = 0; i + 1 < pts.size(); i++) Waypoints.line(pts.get(i), pts.get(i + 1), rgb, 3f);
	}

	// ---------------------------------------------------------------- Ice Fill

	/** Each board's corner cell in room coordinates (x, y, z) and its size; rows go -z, columns go -x. */
	private static final int[][] ICE_BOARDS = {{16, 70, 9, 3}, {17, 71, 16, 5}, {18, 72, 25, 7}};
	private static boolean[][][] iceBoards;
	private static final Map<Integer, List<Vec3>> icePaths = new java.util.concurrent.ConcurrentHashMap<>();
	private static CompletableFuture<?> iceJob;

	private static void tickIceFill(ClientLevel level) {
		if (iceJob != null && !iceJob.isDone()) return;
		RoomFrame f = frame;
		boolean[][][] now = new boolean[3][][];
		for (int b = 0; b < 3; b++) {
			int[] o = ICE_BOARDS[b];
			int n = o[3];
			now[b] = new boolean[n][n];
			for (int r = 0; r < n; r++) {
				for (int c = 0; c < n; c++) {
					BlockPos pos = f.actual(o[0] - c, o[1], o[2] - r);
					if (level.getBlockState(pos.below()).isAir()) return; // not the Ice Fill room (or not this way round)
					now[b][r][c] = !level.getBlockState(pos).isAir();
				}
			}
		}
		if (iceBoards != null && Arrays.deepEquals(iceBoards, now)) return;
		iceBoards = now;
		iceJob = CompletableFuture.runAsync(() -> {
			for (int b = 0; b < 3; b++) {
				List<int[]> path = solveIceFill(now[b]);
				int[] o = ICE_BOARDS[b];
				List<Vec3> pts = new ArrayList<>();
				for (int[] cell : path) pts.add(Vec3.atCenterOf(f.actual(o[0] - cell[1], o[1], o[2] - cell[0])).subtract(0, 0.4, 0));
				icePaths.put(b, pts);
			}
		});
	}

	/**
	 * A path over every free square, from the middle of the last row to the middle of the first, never
	 * stepping on a square twice. {row, col} cells; empty if there's none. Public for the self-test.
	 */
	public static List<int[]> solveIceFill(boolean[][] blocked) {
		int n = blocked.length, m = blocked[0].length;
		int free = 0;
		for (boolean[] row : blocked) for (boolean b : row) if (!b) free++;
		int[] start = {n - 1, m / 2};
		if (blocked[start[0]][start[1]]) return List.of();
		boolean[][] seen = new boolean[n][m];
		List<int[]> path = new ArrayList<>();
		path.add(start);
		seen[start[0]][start[1]] = true;
		long[] budget = {3_000_000};
		return iceDfs(blocked, seen, path, free - 1, budget) ? path : List.of();
	}

	private static boolean iceDfs(boolean[][] blocked, boolean[][] seen, List<int[]> path, int left, long[] budget) {
		if (--budget[0] < 0) return false;
		int[] at = path.getLast();
		if (left == 0) return at[0] == 0 && at[1] == blocked[0].length / 2;
		for (int[] d : new int[][]{{-1, 0}, {0, -1}, {0, 1}, {1, 0}}) {
			int r = at[0] + d[0], c = at[1] + d[1];
			if (r < 0 || c < 0 || r >= blocked.length || c >= blocked[0].length || blocked[r][c] || seen[r][c]) continue;
			seen[r][c] = true;
			path.add(new int[]{r, c});
			if (iceDfs(blocked, seen, path, left - 1, budget)) return true;
			path.removeLast();
			seen[r][c] = false;
		}
		return false;
	}

	// ---------------------------------------------------------------- Ice Path (silverfish)

	private static List<int[]> silverfishPath = List.of();
	private static String silverfishSig = "";

	private static void tickIcePath(Minecraft mc) {
		RoomFrame f = frame;
		List<Silverfish> fish = mc.level.getEntitiesOfClass(Silverfish.class,
				new AABB(Vec3.atCenterOf(f.actual(15, 67, 16)), Vec3.atCenterOf(f.actual(15, 67, 16))).inflate(10, 4, 10), e -> true);
		if (fish.isEmpty()) {
			silverfishPath = List.of();
			return;
		}
		BlockPos rel = f.relative(fish.getFirst().blockPosition());
		int row = 24 - rel.getZ(), col = 23 - rel.getX();
		if (row < 0 || row >= 17 || col < 0 || col >= 17) return;
		boolean[][] board = new boolean[17][17];
		StringBuilder sig = new StringBuilder().append(row).append(',').append(col).append(':');
		for (int r = 0; r < 17; r++) {
			for (int c = 0; c < 17; c++) {
				board[r][c] = !mc.level.getBlockState(f.actual(23 - c, 67, 24 - r)).isAir();
				sig.append(board[r][c] ? '#' : '.');
			}
		}
		if (sig.toString().equals(silverfishSig)) return;
		silverfishSig = sig.toString();
		silverfishPath = solveIcePath(board, row, col);
	}

	/**
	 * Fewest hits to slide the silverfish from (row, col) to the exit (row 0, columns 7-9). It slides until
	 * it hits a block. {row, col} stops; empty if impossible. Public for the self-test.
	 */
	public static List<int[]> solveIcePath(boolean[][] blocked, int row, int col) {
		int n = blocked.length;
		Map<Integer, Integer> from = new HashMap<>();
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		int start = row * n + col;
		from.put(start, -1);
		queue.add(start);
		while (!queue.isEmpty()) {
			int cur = queue.poll();
			int r = cur / n, c = cur % n;
			if (r == 0 && c >= 7 && c <= 9) {
				List<int[]> path = new ArrayList<>();
				for (int at = cur; at != -1; at = from.get(at)) path.addFirst(new int[]{at / n, at % n});
				return path;
			}
			for (int[] d : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
				int nr = r, nc = c;
				while (nr + d[0] >= 0 && nr + d[0] < n && nc + d[1] >= 0 && nc + d[1] < n && !blocked[nr + d[0]][nc + d[1]]) {
					nr += d[0];
					nc += d[1];
				}
				int next = nr * n + nc;
				if (!from.containsKey(next)) {
					from.put(next, cur);
					queue.add(next);
				}
			}
		}
		return List.of();
	}

	// ---------------------------------------------------------------- Boulder

	private static final int BOULDER_Y = 65;
	private static List<Vec3> boulderPath = List.of();
	private static BlockPos boulderButton;
	private static String boulderSig = "";

	private static void tickBoulder(ClientLevel level) {
		RoomFrame f = frame;
		if (!isChest(level, f.actual(15, BOULDER_Y, 29))) return; // not the boulder room
		char[][] grid = new char[7][7];
		StringBuilder sig = new StringBuilder();
		for (int r = 0; r < 6; r++) {
			for (int c = 0; c < 7; c++) {
				var b = level.getBlockState(f.actual(24 - 3 * c, BOULDER_Y, 24 - 3 * r));
				grid[r][c] = b.is(Blocks.BIRCH_PLANKS) || b.is(Blocks.JUNGLE_PLANKS) ? 'B' : '.';
				sig.append(grid[r][c]);
			}
		}
		Arrays.fill(grid[6], '.');
		if (sig.toString().equals(boulderSig)) return;
		boulderSig = sig.toString();
		List<int[]> cells = solveBoulder(grid);
		List<Vec3> pts = new ArrayList<>();
		for (int[] c : cells) {
			int z = c[0] == 6 ? 6 : 24 - 3 * c[0];
			pts.add(Vec3.atCenterOf(f.actual(24 - 3 * c[1], BOULDER_Y, z)).add(0, -0.3, 0));
		}
		boulderPath = pts;
		boulderButton = null;
		for (int i = 0; i + 1 < pts.size() && boulderButton == null; i++) boulderButton = buttonBetween(level, pts.get(i), pts.get(i + 1));
	}

	private static boolean isChest(ClientLevel level, BlockPos p) {
		return level.getBlockState(p).is(Blocks.CHEST) || level.getBlockState(p).is(Blocks.TRAPPED_CHEST);
	}

	private static BlockPos buttonBetween(ClientLevel level, Vec3 a, Vec3 b) {
		int steps = (int) Math.ceil(a.distanceTo(b) * 2);
		for (int i = 0; i <= steps; i++) {
			Vec3 p = a.lerp(b, steps == 0 ? 0 : i / (double) steps).add(0, 1, 0);
			BlockPos bp = BlockPos.containing(p);
			if (level.getBlockState(bp).is(Blocks.STONE_BUTTON)) return bp;
		}
		return null;
	}

	/**
	 * The board is 7×7: rows 0-5 hold boulders ('B'), row 6 is where you start. Walking into a boulder pushes
	 * it one square if the square behind is free. Finds a way to row 0 (the chest side) with few pushes.
	 * Returns the {row, col} squares you walk through. Public for the self-test.
	 */
	public static List<int[]> solveBoulder(char[][] start) {
		record State(String grid, int r, int c) {}
		record Node(State s, int cost, int pushes, Node prev) {}
		PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(n -> n.cost() + n.s().r() + Math.abs(n.s().c() - 3)));
		Set<State> seen = new HashSet<>();
		for (int c = 0; c < 7; c++) open.add(new Node(new State(flatten(start), 6, c), 0, 0, null));
		int iterations = 0;
		while (!open.isEmpty() && iterations++ < 40_000) {
			Node n = open.poll();
			if (!seen.add(n.s())) continue;
			if (n.s().r() == 0) {
				List<int[]> path = new ArrayList<>();
				for (Node at = n; at != null; at = at.prev()) path.addFirst(new int[]{at.s().r(), at.s().c()});
				return path;
			}
			char[] g = n.s().grid().toCharArray();
			for (int[] d : new int[][]{{-1, 0}, {0, -1}, {0, 1}, {1, 0}}) {
				int r = n.s().r() + d[0], c = n.s().c() + d[1];
				if (r < 0 || c < 0 || r > 6 || c > 6) continue;
				char[] ng = g;
				int pushes = n.pushes();
				if (g[r * 7 + c] == 'B') {
					int br = r + d[0], bc = c + d[1];
					if (br < 0 || bc < 0 || br > 6 || bc > 6 || g[br * 7 + bc] != '.') continue;
					ng = g.clone();
					ng[r * 7 + c] = '.';
					ng[br * 7 + bc] = 'B';
					pushes++;
				}
				open.add(new Node(new State(new String(ng), r, c), n.cost() + 1 + (pushes - n.pushes()) * 2, pushes, n));
			}
		}
		return List.of();
	}

	private static String flatten(char[][] g) {
		StringBuilder sb = new StringBuilder();
		for (char[] row : g) sb.append(row);
		return sb.toString();
	}

	// ---------------------------------------------------------------- Teleport Maze

	private static final List<BlockPos> pads = new ArrayList<>();
	private static final Set<BlockPos> usedPads = new LinkedHashSet<>();
	private static boolean padsScanned;
	private static Vec3 lastPos;

	private static void tickTeleport(Minecraft mc) {
		BlockPos p = mc.player.blockPosition();
		int cx = RoomFrame.corner(p.getX()), cz = RoomFrame.corner(p.getZ());
		if (!padsScanned) {
			padsScanned = true;
			for (BlockPos q : BlockPos.betweenClosed(cx, 69, cz, cx + 30, 69, cz + 30)) {
				if (mc.level.getBlockState(q).is(Blocks.END_PORTAL_FRAME)) pads.add(q.immutable());
			}
			if (pads.size() < 20) pads.clear(); // not the teleport maze
		}
		Vec3 now = mc.player.position();
		if (!pads.isEmpty() && lastPos != null && now.distanceTo(lastPos) > 3) {
			// Teleported: the pad you stood on and the one you arrived at are both dead ends (unless one is the exit).
			BlockPos from = nearestPad(lastPos, 1.6);
			BlockPos to = nearestPad(now, 2.5);
			if (from != null) usedPads.add(from);
			if (to != null) usedPads.add(to);
		}
		lastPos = now;
	}

	private static BlockPos nearestPad(Vec3 at, double within) {
		BlockPos best = null;
		double bestD = within * within;
		for (BlockPos pad : pads) {
			double d = Vec3.atCenterOf(pad).add(0, 0.5, 0).distanceToSqr(at.x, 69.5, at.z);
			if (d <= bestD) {
				bestD = d;
				best = pad;
			}
		}
		return best;
	}

	/**
	 * The pad that must lead out: the start and end pads are the two nearest the room's centre; once every
	 * other pad but one has been used, that last one is it. Null until then. Public for the self-test.
	 */
	public static BlockPos finalPad(List<BlockPos> all, Set<BlockPos> used, Vec3 roomCenter) {
		if (all.size() < 3) return null;
		List<BlockPos> sorted = new ArrayList<>(all);
		sorted.sort(Comparator.comparingDouble(q -> Vec3.atCenterOf(q).distanceToSqr(roomCenter.x, q.getY() + 0.5, roomCenter.z)));
		Set<BlockPos> middle = Set.of(sorted.get(0), sorted.get(1));
		BlockPos left = null;
		for (BlockPos q : all) {
			if (middle.contains(q) || used.contains(q)) continue;
			if (left != null) return null;
			left = q;
		}
		return left;
	}

	private static final com.sbrat.util.PerTick<BlockPos> EXIT_PAD = new com.sbrat.util.PerTick<>(() -> {
		BlockPos p = Minecraft.getInstance().player.blockPosition();
		return finalPad(pads, usedPads, new Vec3(RoomFrame.corner(p.getX()) + 15.5, 69, RoomFrame.corner(p.getZ()) + 15.5));
	});

	private static void renderTeleport(Minecraft mc) {
		if (pads.isEmpty()) return;
		for (BlockPos q : usedPads) Waypoints.outline(new AABB(q), 0xFF5555, true);
		BlockPos last = EXIT_PAD.get();
		if (last != null) {
			Waypoints.solid(new AABB(last), 0x55FF55, true);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)),
					Vec3.atCenterOf(last), 0x55FF55, 2f);
		}
	}

}
