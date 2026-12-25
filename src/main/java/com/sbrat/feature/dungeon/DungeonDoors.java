package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Highlights the next locked door in a dungeon, the one you can walk up to: a wither door (coal blocks) in
 * black, the blood door (red terracotta) in red, green once your team has its key. Doors behind another
 * locked door aren't shown at all. An opened door's blocks disappear, so its highlight disappears with it.
 *
 * Dungeon rooms sit on a fixed 32-block grid starting at x/z -200; a door is the 3 × 3 × 4 gap between
 * two rooms (y 69–72), so only those spots need checking.
 */
public final class DungeonDoors {
	public enum Kind {
		WITHER("Wither Door", 0x111111, 0xBBBBBB),
		BLOOD("Blood Door", 0xFF2222, 0xFF5555);

		public final String label;
		public final int boxColor;
		public final int textColor;

		Kind(String label, int boxColor, int textColor) {
			this.label = label;
			this.boxColor = boxColor;
			this.textColor = textColor;
		}
	}

	/** A closed door between the grid segments {@code a} and {@code b}. */
	public record Door(Kind kind, AABB box, Seg a, Seg b) {}

	public static final int KEY_READY = 0x55FF55;
	private static final int GRID_START = -200, ROOM = 32, ROOMS = 6;
	/** "Bob has obtained Wither Key!", "A Blood Key was picked up!", "RIGHT CLICK on a WITHER door to open it..." */
	private static final Pattern KEY = Pattern.compile(
			"(?i)(?:has obtained (?:a |the )?(?:wither|blood) key|(?:wither|blood) key was picked up|right click on (?:the blood door|a wither door))");
	private static final Pattern WITHER_OPENED = Pattern.compile("^\\w{1,16} opened a WITHER door!$");
	private static final String BLOOD_OPENED = "The BLOOD DOOR has been opened!";

	/** The closed doors you can walk up to: the only ones that are shown. */
	private static List<Door> doors = List.of();
	/** Every grid segment your team can walk to (nothing locked in between). Only grows during a run. */
	private static final Set<Seg> reached = new HashSet<>();
	private static Level lastLevel;
	private static boolean witherKey, bloodKey;
	private static int tick;
	private static String lastFloor = "";

	private DungeonDoors() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (SkyblockState.inDungeon()) handleChat(plain);
		});
	}

	/** Key picked up -> its door goes green; door opened -> key used up. Public for the self-test. */
	public static void handleChat(String plain) {
		if (WITHER_OPENED.matcher(plain).matches()) {
			witherKey = false;
		} else if (plain.equals(BLOOD_OPENED)) {
			bloodKey = false;
		} else if (!plain.contains(": ")) { // never from player chat
			Matcher m = KEY.matcher(plain);
			if (m.find()) {
				if (m.group(0).toLowerCase(java.util.Locale.ROOT).contains("blood")) bloodKey = true;
				else witherKey = true;
			}
		}
	}

	public static void tick(Minecraft mc) {
		if (!SkyblockState.inDungeon() || mc.level == null) {
			if (!doors.isEmpty() || !reached.isEmpty() || witherKey || bloodKey) reset();
			lastLevel = null;
			return;
		}
		if (mc.level != lastLevel || !SkyblockState.dungeonFloor().equals(lastFloor)) {
			reset();
			lastLevel = mc.level;
			lastFloor = SkyblockState.dungeonFloor();
		}
		if (++tick % 10 == 0) {
			updateReached(mc);
			doors = next(scan(mc.level), reached);
		}
	}

	/** Wherever you're standing is reachable, and so is every room connected to it without a locked door. */
	private static void updateReached(Minecraft mc) {
		// Ghosts can fly, so where they are doesn't say what's been opened.
		if (mc.player != null && !mc.player.getAbilities().mayfly) {
			Seg here = RoomMatcher.segmentOf(mc.player.getBlockX(), mc.player.getBlockZ());
			if (RoomMatcher.onGrid(here)) reached.add(here);
		}
		expand(reached, (a, b) -> connected(mc.level, a, b));
	}

	/** Adds every segment that can be walked to from the ones already in {@code reached}. */
	static void expand(Set<Seg> reached, BiPredicate<Seg, Seg> connected) {
		ArrayDeque<Seg> queue = new ArrayDeque<>(reached);
		int[][] steps = {{ROOM, 0}, {-ROOM, 0}, {0, ROOM}, {0, -ROOM}};
		while (!queue.isEmpty()) {
			Seg s = queue.poll();
			for (int[] d : steps) {
				Seg next = new Seg(s.x() + d[0], s.z() + d[1]);
				if (!RoomMatcher.onGrid(next) || reached.contains(next) || !connected.test(s, next)) continue;
				reached.add(next);
				queue.add(next);
			}
		}
	}

	/** Whether two neighbouring segments have an open doorway between them or are parts of one bigger room. */
	private static boolean connected(Level level, Seg a, Seg b) {
		return openDoorway(level, a, b) || Boolean.TRUE.equals(SecretWaypoints.joined(level, a, b.x() - a.x(), b.z() - a.z()));
	}

	/** Whether both rooms' walls and the gap between them are open in the middle, where doors go. */
	private static boolean openDoorway(Level level, Seg a, Seg b) {
		boolean east = a.x() != b.x();
		int x0 = Math.min(a.x(), b.x()), z0 = Math.min(a.z(), b.z());
		for (int t = 30; t <= 32; t++) {
			for (int y = 70; y <= 71; y++) {
				BlockPos pos = east ? new BlockPos(x0 + t, y, z0 + 15) : new BlockPos(x0 + 15, y, z0 + t);
				if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) return false;
			}
		}
		return true;
	}

	/** The closed doors you can walk up to, without the ones behind another locked door. */
	static List<Door> next(List<Door> closed, Set<Seg> reached) {
		return closed.stream().filter(d -> reached.contains(d.a()) || reached.contains(d.b())).toList();
	}

	private static void reset() {
		doors = List.of();
		reached.clear();
		witherKey = false;
		bloodKey = false;
	}

	/** Every still-closed wither / blood door on the dungeon grid (in loaded chunks). */
	static List<Door> scan(Level level) {
		List<Door> found = new ArrayList<>();
		for (int i = 0; i < ROOMS; i++) {
			for (int j = 0; j < ROOMS; j++) {
				int x0 = GRID_START + ROOM * i, z0 = GRID_START + ROOM * j;
				Seg here = new Seg(x0, z0);
				check(level, found, here, new Seg(x0, z0 + ROOM), x0 + 15, z0 + 31, new AABB(x0 + 14, 69, z0 + 30, x0 + 17, 73, z0 + 33)); // door to the south
				check(level, found, here, new Seg(x0 + ROOM, z0), x0 + 31, z0 + 15, new AABB(x0 + 30, 69, z0 + 14, x0 + 33, 73, z0 + 17)); // door to the east
			}
		}
		return List.copyOf(found);
	}

	private static void check(Level level, List<Door> found, Seg a, Seg b, int cx, int cz, AABB box) {
		Kind kind = kindAt(level, new BlockPos(cx, 70, cz));
		if (kind != null && kind == kindAt(level, new BlockPos(cx, 71, cz))) found.add(new Door(kind, box, a, b));
	}

	/** Which door a block belongs to: coal block = wither door, red terracotta = blood door. */
	private static Kind kindAt(Level level, BlockPos pos) {
		if (!level.isLoaded(pos)) return null;
		return kindOf(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath());
	}

	/** Public for the self-test. */
	public static Kind kindOf(String blockId) {
		return switch (blockId) {
			case "coal_block" -> Kind.WITHER;
			case "red_terracotta" -> Kind.BLOOD;
			default -> null;
		};
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (!SkyToolsConfig.get().dungeons.doorHighlight || !SkyblockState.inDungeon()) return;
		for (Door d : doors) {
			boolean ready = d.kind() == Kind.WITHER ? witherKey : bloodKey;
			var look = com.sbrat.config.SkyToolsConfig.get().look;
			int custom = d.kind() == Kind.WITHER ? look.witherDoor : look.bloodDoor;
			int box = ready ? KEY_READY : custom;
			int text = ready ? KEY_READY : custom == d.kind().boxColor ? d.kind().textColor : custom;
			Waypoints.drawBox(mc, d.kind().label + (ready ? " · key ready" : ""), d.box(), box, text);
		}
	}

	/** Self-test hooks. */
	public static boolean witherKeyReady() { return witherKey; }
	public static boolean bloodKeyReady() { return bloodKey; }
	public static void resetForTest() { reset(); }
}
