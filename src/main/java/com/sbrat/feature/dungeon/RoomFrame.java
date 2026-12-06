package com.sbrat.feature.dungeon;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Where a dungeon room is and which way it faces. Rooms sit on a 32-block grid starting at -200 and are
 * 31×31 blocks. Puzzle rooms have one door; in "room coordinates" that door is always on the z = 0 side,
 * centred on x = 15, so turning the room until its door points there gives every puzzle the same layout
 * no matter how Hypixel rotated it.
 */
public record RoomFrame(int cornerX, int cornerZ, Direction door) {
	public static final int GRID = 32;
	public static final int ORIGIN = -200;
	public static final int SIZE = 31;

	/** The grid corner (smallest x / z) of the room containing this block coordinate. */
	public static int corner(int coord) {
		return ORIGIN + Math.floorDiv(coord - ORIGIN, GRID) * GRID;
	}

	/** Whether two blocks are in the same 32 × 32 room cell (height doesn't matter). */
	public static boolean sameRoom(BlockPos a, BlockPos b) {
		return corner(a.getX()) == corner(b.getX()) && corner(a.getZ()) == corner(b.getZ());
	}

	/** Room coordinates -> world block. */
	public BlockPos actual(int rx, int y, int rz) {
		return switch (door) {
			case SOUTH -> new BlockPos(cornerX + 30 - rx, y, cornerZ + 30 - rz);
			case WEST -> new BlockPos(cornerX + rz, y, cornerZ + 30 - rx);
			case EAST -> new BlockPos(cornerX + 30 - rz, y, cornerZ + rx);
			default -> new BlockPos(cornerX + rx, y, cornerZ + rz);
		};
	}

	/** World block -> room coordinates. */
	public BlockPos relative(BlockPos p) {
		int ax = p.getX() - cornerX, az = p.getZ() - cornerZ;
		return switch (door) {
			case SOUTH -> new BlockPos(30 - ax, p.getY(), 30 - az);
			case WEST -> new BlockPos(30 - az, p.getY(), ax);
			case EAST -> new BlockPos(az, p.getY(), 30 - ax);
			default -> new BlockPos(ax, p.getY(), az);
		};
	}

	public boolean contains(BlockPos p) {
		int ax = p.getX() - cornerX, az = p.getZ() - cornerZ;
		return ax >= 0 && ax < SIZE && az >= 0 && az < SIZE;
	}

	/**
	 * The room you're standing in, facing by its single door, or null if it doesn't have exactly one open
	 * door (not a puzzle room, or the door is still shut).
	 */
	public static RoomFrame at(ClientLevel level, BlockPos player) {
		int cx = corner(player.getX()), cz = corner(player.getZ());
		RoomFrame found = null;
		for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
			RoomFrame f = new RoomFrame(cx, cz, d);
			boolean open = true;
			for (int y = 70; y <= 71 && open; y++) {
				open = level.getBlockState(f.actual(15, y, 0)).isAir() && level.getBlockState(f.actual(15, y, -1)).isAir();
			}
			if (open) {
				if (found != null) return null; // two or more doors: not a puzzle room
				found = f;
			}
		}
		return found;
	}
}
