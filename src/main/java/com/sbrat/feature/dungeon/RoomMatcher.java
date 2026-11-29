package com.sbrat.feature.dungeon;

import com.sbrat.data.DungeonRoomData;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Recognises which dungeon room you're in. Rooms sit on a 32-block grid; a room is 1–4 grid segments. Every
 * known room has a sorted list of its notable blocks (position in room coordinates + block type), stored the
 * way Skyblocker stores them, so a candidate room is ruled out as soon as one block in the world isn't in its
 * list. Each candidate is tried in every way the room could be turned, until one room and one direction is left.
 * Pure logic (no world access) so the self-test can run it.
 */
public final class RoomMatcher {
	/** Which grid corner a room's own coordinates start from (the room's rotation). */
	public enum Dir { NW, NE, SW, SE }

	/** A 31×31 grid segment, by its north-west corner. */
	public record Seg(int x, int z) {}

	public enum State { MATCHING, DOUBLE_CHECKING, MATCHED, FAILED }

	/** The smallest segment corner on the dungeon grid, and how many segments wide the grid can be. */
	public static final int GRID_MIN = -200;
	public static final int GRID_SEGMENTS = 6;

	/** The block types room data records, with the ids Skyblocker's files use. */
	public static final Map<String, Integer> BLOCK_IDS = Map.ofEntries(
			Map.entry("minecraft:stone", 1), Map.entry("minecraft:diorite", 2), Map.entry("minecraft:polished_diorite", 3),
			Map.entry("minecraft:andesite", 4), Map.entry("minecraft:polished_andesite", 5), Map.entry("minecraft:grass_block", 6),
			Map.entry("minecraft:dirt", 7), Map.entry("minecraft:coarse_dirt", 8), Map.entry("minecraft:cobblestone", 9),
			Map.entry("minecraft:bedrock", 10), Map.entry("minecraft:oak_leaves", 11), Map.entry("minecraft:gray_wool", 12),
			Map.entry("minecraft:double_stone_slab", 13), Map.entry("minecraft:mossy_cobblestone", 14), Map.entry("minecraft:clay", 15),
			Map.entry("minecraft:stone_bricks", 16), Map.entry("minecraft:mossy_stone_bricks", 17), Map.entry("minecraft:chiseled_stone_bricks", 18),
			Map.entry("minecraft:gray_terracotta", 19), Map.entry("minecraft:cyan_terracotta", 20), Map.entry("minecraft:black_terracotta", 21));

	private RoomMatcher() {}

	/**
	 * The corner of the grid segment a block coordinate belongs to. Hypixel's grid starts at -200 with a
	 * one-block gap after every 31-block segment; like Skyblocker, the gap counts as part of the next segment.
	 */
	public static int segmentCorner(int coord) {
		int p = (int) (coord + 8.5); // truncates toward zero on purpose (matches the room data)
		return p - Math.floorMod(p, 32) - 8;
	}

	public static Seg segmentOf(int x, int z) {
		return new Seg(segmentCorner(x), segmentCorner(z));
	}

	public static boolean onGrid(Seg s) {
		int max = GRID_MIN + (GRID_SEGMENTS - 1) * 32;
		return s.x() >= GRID_MIN && s.x() <= max && s.z() >= GRID_MIN && s.z() <= max
				&& Math.floorMod(s.x() - GRID_MIN, 32) == 0 && Math.floorMod(s.z() - GRID_MIN, 32) == 0;
	}

	/** "1x1", "1x2", "1x3", "1x4", "2x2" or "l-shape", or null for a set of segments that isn't a room. */
	public static String shape(Set<Seg> segs) {
		Set<Integer> xs = new TreeSet<>(), zs = new TreeSet<>();
		for (Seg s : segs) {
			xs.add(s.x());
			zs.add(s.z());
		}
		int n = segs.size();
		boolean square = xs.size() == 2 && zs.size() == 2 && span(xs) == 32 && span(zs) == 32;
		return switch (n) {
			case 1 -> "1x1";
			case 2 -> line(xs, zs, n) ? "1x2" : null;
			case 3 -> square ? "l-shape" : line(xs, zs, n) ? "1x3" : null;
			case 4 -> square ? "2x2" : line(xs, zs, n) ? "1x4" : null;
			default -> null;
		};
	}

	/** Segments in one unbroken row or column. */
	private static boolean line(Set<Integer> xs, Set<Integer> zs, int n) {
		return xs.size() == 1 && zs.size() == n && span(zs) == (n - 1) * 32
				|| zs.size() == 1 && xs.size() == n && span(xs) == (n - 1) * 32;
	}

	private static int span(Set<Integer> values) {
		int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
		for (int v : values) {
			min = Math.min(min, v);
			max = Math.max(max, v);
		}
		return max - min;
	}

	/** The room files to try for a shape: a single segment can also be a puzzle, trap or miniboss room. */
	public static List<String> dataShapes(String shape) {
		return shape.equals("1x1") ? List.of("1x1", "puzzle", "trap", "miniboss") : List.of(shape);
	}

	/** Which ways a room of this shape and layout can be turned. */
	public static List<Dir> directions(String shape, Set<Seg> segs) {
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
		for (Seg s : segs) {
			minX = Math.min(minX, s.x());
			maxX = Math.max(maxX, s.x());
			minZ = Math.min(minZ, s.z());
			maxZ = Math.max(maxZ, s.z());
		}
		return switch (shape) {
			case "1x2", "1x3", "1x4" -> minX != maxX ? List.of(Dir.NW, Dir.SE) : List.of(Dir.NE, Dir.SW);
			case "l-shape" -> {
				if (!segs.contains(new Seg(minX, minZ))) yield List.of(Dir.SW);
				if (!segs.contains(new Seg(minX, maxZ))) yield List.of(Dir.SE);
				if (!segs.contains(new Seg(maxX, minZ))) yield List.of(Dir.NW);
				yield List.of(Dir.NE);
			}
			default -> List.of(Dir.values());
		};
	}

	/** Where room coordinate (0, 0) is in the world for a direction: {x, z}. */
	public static int[] corner(Dir d, Set<Seg> segs) {
		int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
		for (Seg s : segs) {
			minX = Math.min(minX, s.x());
			maxX = Math.max(maxX, s.x());
			minZ = Math.min(minZ, s.z());
			maxZ = Math.max(maxZ, s.z());
		}
		return switch (d) {
			case NW -> new int[]{minX, minZ};
			case NE -> new int[]{maxX + 30, minZ};
			case SW -> new int[]{minX, maxZ + 30};
			case SE -> new int[]{maxX + 30, maxZ + 30};
		};
	}

	/** World block -> room coordinates. */
	public static BlockPos toRoom(Dir d, int cx, int cz, BlockPos p) {
		int x = p.getX(), y = p.getY(), z = p.getZ();
		return switch (d) {
			case NW -> new BlockPos(x - cx, y, z - cz);
			case NE -> new BlockPos(z - cz, y, cx - x);
			case SW -> new BlockPos(cz - z, y, x - cx);
			case SE -> new BlockPos(cx - x, y, cz - z);
		};
	}

	/** Room coordinates -> world block. */
	public static BlockPos toWorld(Dir d, int cx, int cz, int x, int y, int z) {
		return switch (d) {
			case NW -> new BlockPos(x + cx, y, z + cz);
			case NE -> new BlockPos(cx - z, y, x + cz);
			case SW -> new BlockPos(z + cx, y, cz - x);
			case SE -> new BlockPos(cx - x, y, cz - z);
		};
	}

	/** A block in the room data's form: room x, y, z and block id packed into one int. */
	public static int encode(BlockPos room, int id) {
		return room.getX() << 24 | room.getY() << 16 | room.getZ() << 8 | id;
	}

	/** Doorways differ from run to run (wither, blood, normal), so their blocks are never checked. */
	public static boolean notInDoorway(BlockPos p) {
		if (p.getY() < 66 || p.getY() > 73) return true;
		int x = Math.floorMod(p.getX() - 8, 32), z = Math.floorMod(p.getZ() - 8, 32);
		return (x < 13 || x > 17 || z > 2 && z < 28) && (z < 13 || z > 17 || x > 2 && x < 28);
	}

	/** One room being recognised: the rooms and directions it could still be. */
	public static final class Match {
		private record Candidates(Dir dir, int cx, int cz, List<DungeonRoomData.Room> rooms) {}

		public final Set<Seg> segs;
		private final List<Candidates> candidates = new ArrayList<>();
		private State state = State.MATCHING;
		private int doubleChecked;
		private DungeonRoomData.Room room;
		private Dir dir;
		private int cx, cz;

		public Match(Set<Seg> segs, String shape, List<DungeonRoomData.Room> rooms) {
			this.segs = Set.copyOf(segs);
			for (Dir d : directions(shape, segs)) {
				int[] c = corner(d, segs);
				candidates.add(new Candidates(d, c[0], c[1], List.copyOf(rooms)));
			}
			if (rooms.isEmpty()) state = State.FAILED;
		}

		public State state() { return state; }
		public DungeonRoomData.Room room() { return room; }
		public Dir dir() { return dir; }
		public int cornerX() { return cx; }
		public int cornerZ() { return cz; }

		/** How many room + direction pairs are still possible. */
		public int remaining() {
			int n = 0;
			for (Candidates c : candidates) n += c.rooms().size();
			return n;
		}

		/** Rules out every candidate that doesn't have this block (world position, block id) and returns the new state. */
		public State check(BlockPos pos, int id) {
			if (id == 0 || state == State.MATCHED || state == State.FAILED) return state;
			for (int i = 0; i < candidates.size(); i++) {
				Candidates c = candidates.get(i);
				if (c.rooms().isEmpty()) continue;
				int block = encode(toRoom(c.dir(), c.cx(), c.cz(), pos), id);
				List<DungeonRoomData.Room> keep = new ArrayList<>(c.rooms().size());
				for (DungeonRoomData.Room r : c.rooms()) {
					if (Arrays.binarySearch(r.blocks(), block) >= 0) keep.add(r);
				}
				if (keep.size() != c.rooms().size()) candidates.set(i, new Candidates(c.dir(), c.cx(), c.cz(), keep));
			}
			int left = remaining();
			if (left == 0) {
				state = State.FAILED;
				room = null;
			} else if (left == 1) {
				if (state == State.MATCHING) {
					for (Candidates c : candidates) {
						if (c.rooms().size() == 1) {
							room = c.rooms().getFirst();
							dir = c.dir();
							cx = c.cx();
							cz = c.cz();
						}
					}
					state = State.DOUBLE_CHECKING;
				} else if (state == State.DOUBLE_CHECKING && ++doubleChecked >= 10) {
					state = State.MATCHED;
					candidates.clear();
				}
			}
			return state;
		}
	}
}
