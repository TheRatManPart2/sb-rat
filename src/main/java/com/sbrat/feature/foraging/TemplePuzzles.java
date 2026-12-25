package com.sbrat.feature.foraging;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The foraging temples' puzzles. You do all the clicking.
 * <ul>
 *   <li><b>Forest Temple</b> (Galatea): turn the glazed terracotta on the floor until it matches the wall. Each block
 *       that's wrong shows how often to click it.</li>
 *   <li><b>Desert Temple</b> (Torrhus Canyon): outside, the colored buttons are numbered from the rarest color in the
 *       glass floor to the most common. Inside, an arrow shows where each statue has to look.</li>
 * </ul>
 * Block positions, and how the wall maps to the floor, are from Skyblocker (LGPL-3.0, see THIRD_PARTY_NOTICES.md).
 */
public final class TemplePuzzles {
	/** Text over a block. */
	private record Hint(String text, Vec3 at, int color) {}

	/** Top left block of the pattern on the wall; it's 8 wide (towards -x) and 2 high. */
	private static final BlockPos WALL = new BlockPos(-633, 66, 85);
	/** The floor block for {@link #WALL}; the wall's lower row is one block towards -z. */
	private static final BlockPos FLOOR = new BlockPos(-633, 59, 76);
	private static final int WIDTH = 8;

	private static final BlockPos GLASS = new BlockPos(-612, 42, 227);
	/** The middle of the button wheel: air once the door has opened. */
	private static final BlockPos DOOR = new BlockPos(-612, 47, 233);
	private static final int MAX_GLASS = 1000;
	private static final Map<String, BlockPos> BUTTONS = Map.ofEntries(
			Map.entry("brown", new BlockPos(-611, 49, 232)), Map.entry("red", new BlockPos(-612, 49, 232)),
			Map.entry("orange", new BlockPos(-613, 49, 232)), Map.entry("yellow", new BlockPos(-614, 48, 232)),
			Map.entry("lime", new BlockPos(-614, 47, 232)), Map.entry("green", new BlockPos(-614, 46, 232)),
			Map.entry("cyan", new BlockPos(-613, 45, 232)), Map.entry("light_blue", new BlockPos(-612, 45, 232)),
			Map.entry("blue", new BlockPos(-611, 45, 232)), Map.entry("purple", new BlockPos(-610, 46, 232)),
			Map.entry("magenta", new BlockPos(-610, 47, 232)), Map.entry("pink", new BlockPos(-610, 48, 232)));

	/** Bird to snake to frog to fly, and the fly at the wall: {statue, two blocks the way it has to look}. */
	private static final Vec3[][] STATUES = {
			{center(-618, 46, 248), center(-616, 46, 248)}, {center(-607, 46, 249), center(-607, 46, 247)},
			{center(-606, 46, 240), center(-608, 46, 240)}, {center(-617, 46, 241), center(-617, 46, 239)}};

	private static List<Hint> hints = List.of();
	private static boolean statues;
	/** The world whose statues are done. */
	private static WeakReference<ClientLevel> statuesDone = new WeakReference<>(null);

	private TemplePuzzles() {}

	private static Vec3 center(int x, int y, int z) {
		return new Vec3(x + 0.5, y + 0.5, z + 0.5);
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.startsWith("The statues click into place")) statuesDone = new WeakReference<>(Minecraft.getInstance().level);
		});
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) {
			hints = List.of();
			statues = false;
			return;
		}
		if (mc.player.tickCount % 5 != 0) return;
		SkyToolsConfig.Foraging c = SkyToolsConfig.get().foraging;
		Vec3 me = mc.player.position();
		boolean canyon = Locraw.mode().equals("foraging_3");
		if (c.forestTemple && Locraw.mode().equals("foraging_2") && near(me, FLOOR.west(WIDTH / 2), 25)) hints = forest(mc.level);
		else if (c.desertTemple && canyon && near(me, GLASS, 25)) hints = buttons(mc.level);
		else hints = List.of();
		statues = c.desertTemple && canyon && SkyblockState.location().contains("Desert Temple") && statuesDone.get() != mc.level;
	}

	private static boolean near(Vec3 me, BlockPos pos, double blocks) {
		return me.distanceToSqr(Vec3.atCenterOf(pos)) < blocks * blocks;
	}

	// ---------------------------------------------------------------- Forest Temple

	/**
	 * How to turn a floor block so it matches the wall: positive = right clicks (clockwise), negative = left clicks.
	 * Both are quarter turns clockwise from south, like {@link Direction#get2DDataValue()}.
	 */
	static int turns(int wall, int floor) {
		int clockwise = Math.floorMod(3 - wall - floor, 4);
		return clockwise == 3 ? -1 : clockwise;
	}

	/** Which way a glazed terracotta block points, or -1 for any other block. */
	private static int facing(ClientLevel level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (!path(s).endsWith("_glazed_terracotta") || !s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return -1;
		return s.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue();
	}

	private static List<Hint> forest(ClientLevel level) {
		List<Hint> out = new ArrayList<>();
		for (int column = 0; column < WIDTH; column++) {
			for (int row = 0; row < 2; row++) {
				BlockPos floorPos = FLOOR.offset(-column, 0, -row);
				int wall = facing(level, WALL.offset(-column, -row, 0)), floor = facing(level, floorPos);
				if (wall < 0 || floor < 0) continue;
				int n = turns(wall, floor);
				if (n != 0) out.add(new Hint(n > 0 ? "R" + n : "L" + -n, Vec3.atCenterOf(floorPos).add(0, 0.8, 0), n > 0 ? 0x55FF55 : 0xFFFF55));
			}
		}
		return out;
	}

	// ---------------------------------------------------------------- Desert Temple

	/** Colors from the least to the most common. */
	static List<String> order(Map<String, Integer> counts) {
		return counts.entrySet().stream()
				.sorted(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
				.map(Map.Entry::getKey).toList();
	}

	/** "light_blue" from "light_blue_stained_glass", or "" for any other block. */
	static String glassColor(String path) {
		String end = "_stained_glass";
		return path.endsWith(end) ? path.substring(0, path.length() - end.length()) : "";
	}

	private static String path(BlockState s) {
		return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
	}

	/** Every stained glass block connected to the middle of the floor, by color. */
	private static Map<String, Integer> countGlass(ClientLevel level) {
		Map<String, Integer> counts = new HashMap<>();
		ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(GLASS));
		Set<BlockPos> seen = new HashSet<>(todo);
		while (!todo.isEmpty() && seen.size() < MAX_GLASS) {
			BlockPos p = todo.poll();
			String color = glassColor(path(level.getBlockState(p)));
			if (!color.isEmpty()) counts.merge(color, 1, Integer::sum);
			else if (!p.equals(GLASS)) continue;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos next = p.relative(d);
				if (seen.add(next)) todo.add(next);
			}
		}
		return counts;
	}

	private static List<Hint> buttons(ClientLevel level) {
		if (level.getBlockState(DOOR).isAir()) return List.of();
		List<Hint> out = new ArrayList<>();
		for (String color : order(countGlass(level))) {
			BlockPos button = BUTTONS.get(color);
			if (button == null) continue;
			int n = out.size() + 1;
			out.add(new Hint(String.valueOf(n), Vec3.atCenterOf(button).add(0, 0, 0.2), n == 1 ? 0x55FF55 : 0xFFFFFF));
		}
		return out;
	}

	public static void render(Minecraft mc) {
		for (Hint h : hints) Waypoints.text(mc, h.text(), h.at(), h.color());
		if (!statues) return;
		for (Vec3[] s : STATUES) {
			Vec3 way = s[1].subtract(s[0]).normalize(), side = new Vec3(-way.z, 0, way.x);
			Vec3 neck = s[1].subtract(way.scale(0.5));
			Waypoints.line(s[0], s[1], 0x55FF55, 5);
			Waypoints.line(neck.add(side.scale(0.4)), s[1], 0x55FF55, 5);
			Waypoints.line(neck.subtract(side.scale(0.4)), s[1], 0x55FF55, 5);
		}
	}
}
