package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Highlights the locked doors in a dungeon: wither doors (coal blocks) in black, the blood door (red
 * terracotta) in red — and either one in green once your team has its key. An opened door's blocks
 * disappear, so its highlight disappears with it.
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

	public record Door(Kind kind, AABB box) {}

	public static final int KEY_READY = 0x55FF55;
	private static final int GRID_START = -200, ROOM = 32, ROOMS = 6;
	/** "Bob has obtained Wither Key!", "A Blood Key was picked up!", "RIGHT CLICK on a WITHER door to open it..." */
	private static final Pattern KEY = Pattern.compile(
			"(?i)(?:has obtained (?:a |the )?(?:wither|blood) key|(?:wither|blood) key was picked up|right click on (?:the blood door|a wither door))");
	private static final Pattern WITHER_OPENED = Pattern.compile("^\\w{1,16} opened a WITHER door!$");
	private static final String BLOOD_OPENED = "The BLOOD DOOR has been opened!";

	private static List<Door> doors = List.of();
	private static boolean witherKey, bloodKey;
	private static int tick;
	private static String lastFloor = "";

	private DungeonDoors() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (SkyblockState.inDungeon()) handleChat(plain);
		});
	}

	/** Key picked up -> door goes green; door opened -> key used up. Public for the self-test. */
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
			if (!doors.isEmpty() || witherKey || bloodKey) reset();
			return;
		}
		if (!SkyblockState.dungeonFloor().equals(lastFloor)) {
			reset();
			lastFloor = SkyblockState.dungeonFloor();
		}
		if (++tick % 10 == 0) doors = scan(mc.level);
	}

	private static void reset() {
		doors = List.of();
		witherKey = false;
		bloodKey = false;
	}

	/** Every still-closed wither / blood door on the dungeon grid (in loaded chunks). */
	static List<Door> scan(Level level) {
		List<Door> found = new ArrayList<>();
		for (int i = 0; i < ROOMS; i++) {
			for (int j = 0; j < ROOMS; j++) {
				int x0 = GRID_START + ROOM * i, z0 = GRID_START + ROOM * j;
				check(level, found, x0 + 15, z0 + 31, new AABB(x0 + 14, 69, z0 + 30, x0 + 17, 73, z0 + 33)); // door to the south
				check(level, found, x0 + 31, z0 + 15, new AABB(x0 + 30, 69, z0 + 14, x0 + 33, 73, z0 + 17)); // door to the east
			}
		}
		return List.copyOf(found);
	}

	private static void check(Level level, List<Door> found, int cx, int cz, AABB box) {
		Kind kind = kindAt(level, new BlockPos(cx, 70, cz));
		if (kind != null && kind == kindAt(level, new BlockPos(cx, 71, cz))) found.add(new Door(kind, box));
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
