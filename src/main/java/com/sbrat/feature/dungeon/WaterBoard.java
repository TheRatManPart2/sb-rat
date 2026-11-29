package com.sbrat.feature.dungeon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Water Board: which lever to flip and when. The board has four layouts and ten combinations of closed doors;
 * for each, the lever timings (seconds after the water lever) come from a table measured in-game by the
 * Skyblocker team (assets/sbrat/data/watertimes.json, LGPL-3.0 — see THIRD_PARTY_NOTICES.md). Each lever
 * shows CLICK, WAIT or a countdown, with a line to the next one. You flip every lever yourself.
 */
public final class WaterBoard {
	/** Where the water enters the board, in room coordinates. */
	static final BlockPos ENTRANCE = new BlockPos(15, 78, 26);

	/** The levers: the block they toggle, where the lever is, and where that block starts on each layout. */
	public enum Lever {
		COAL("coal_block", 20, 61, 10, new int[][]{{0, -2, 0}, {2, -1, 1}, null, {5, -1, 0}}),
		GOLD("gold_block", 20, 61, 15, new int[][]{{1, -1, 0}, {3, -2, 0}, {-4, -1, 1}, {1, 0, 0}}),
		QUARTZ("quartz_block", 20, 61, 20, new int[][]{{1, -4, 1}, {-1, 0, 0}, {1, 0, 0}, {-1, 0, 1}}),
		DIAMOND("diamond_block", 10, 61, 20, new int[][]{{0, -5, 1}, {-2, -1, 0}, {-1, 0, 1}, {-3, -4, 1}}),
		EMERALD("emerald_block", 10, 61, 15, new int[][]{{-1, -10, 1}, {1, 0, 1}, {-6, 0, 0}, {1, -4, 0}}),
		TERRACOTTA("terracotta", 10, 61, 10, new int[][]{{-1, -1, 1}, {0, -3, 1}, null, {-4, -5, 1}}),
		WATER("", 15, 60, 5, null);

		final String block;
		final BlockPos lever;
		final int[][] start;

		Lever(String block, int x, int y, int z, int[][] start) {
			this.block = block;
			this.lever = new BlockPos(x, y, z);
			this.start = start;
		}

		static Lever byBlock(String path) {
			for (Lever l : values()) if (!l.block.isEmpty() && l.block.equals(path)) return l;
			return null;
		}

		static Lever at(BlockPos rel) {
			for (Lever l : values()) if (l.lever.equals(rel)) return l;
			return null;
		}
	}

	private static JsonObject table;
	private static RoomFrame frame;
	private static EnumMap<Lever, List<Double>> solution;
	private static long waterStartedAt;
	private static boolean unsolvable;

	private WaterBoard() {}

	public static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			try {
				if (frame != null && solution != null) used(Lever.at(frame.relative(hit.getBlockPos())));
			} catch (RuntimeException e) {
				SkyTools.LOGGER.warn("Water board click", e);
			}
			return InteractionResult.PASS;
		});
	}

	static JsonObject table() {
		if (table == null) {
			try (InputStream in = WaterBoard.class.getResourceAsStream("/assets/sbrat/data/watertimes.json")) {
				table = in == null ? new JsonObject() : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			} catch (Exception e) {
				SkyTools.LOGGER.error("Could not read the water board table", e);
				table = new JsonObject();
			}
		}
		return table;
	}

	/** Lever timings for a layout (1-4) and closed doors ("024"), or null. Public for the self-test. */
	public static EnumMap<Lever, List<Double>> timings(int layout, String doors) {
		JsonElement v = table().get(String.valueOf(layout));
		if (v == null || !v.isJsonObject() || !v.getAsJsonObject().has(doors)) return null;
		EnumMap<Lever, List<Double>> out = new EnumMap<>(Lever.class);
		for (Lever l : Lever.values()) out.put(l, new ArrayList<>());
		for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().getAsJsonObject(doors).entrySet()) {
			try {
				Lever l = Lever.valueOf(e.getKey().toUpperCase(Locale.ROOT));
				for (JsonElement t : e.getValue().getAsJsonArray()) out.get(l).add(t.getAsDouble());
			} catch (IllegalArgumentException ignored) {
				// unknown lever name in the table
			}
		}
		return out;
	}

	/** The layout from the two toggle blocks at the water entrance (0 if unknown). Public for the self-test. */
	public static int layout(Set<Lever> atEntrance) {
		if (atEntrance.contains(Lever.GOLD) && atEntrance.contains(Lever.TERRACOTTA)) return 1;
		if (atEntrance.contains(Lever.EMERALD) && atEntrance.contains(Lever.QUARTZ)) return 2;
		if (atEntrance.contains(Lever.QUARTZ) && atEntrance.contains(Lever.DIAMOND)) return 3;
		if (atEntrance.contains(Lever.GOLD) && atEntrance.contains(Lever.QUARTZ)) return 4;
		return 0;
	}

	public static void tick(Minecraft mc) {
		RoomFrame f = RoomPuzzles.frame();
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon() || f == null || !SkyToolsConfig.get().solvers.waterBoard) {
			reset();
			return;
		}
		if (!f.equals(frame)) {
			reset();
			frame = f;
		}
		if (solution != null || unsolvable || mc.player.tickCount % 10 != 0) return;
		ClientLevel level = mc.level;
		if (!level.getBlockState(f.actual(15, 60, 5)).is(Blocks.LEVER)) return; // not the water board room
		Set<Lever> entrance = new HashSet<>();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 0; dy++) {
				for (int dz = 0; dz <= 1; dz++) {
					String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(f.actual(ENTRANCE.getX() + dx, ENTRANCE.getY() + dy, ENTRANCE.getZ() + dz)).getBlock()).getPath();
					Lever l = Lever.byBlock(path);
					if (l != null) entrance.add(l);
				}
			}
		}
		int layout = layout(entrance);
		if (layout == 0) return;
		StringBuilder doors = new StringBuilder();
		for (int i = 0; i < 5; i++) {
			if (!level.getBlockState(f.actual(15, 57, 19 - i)).isAir()) doors.append(i);
		}
		if (doors.length() != 3) {
			unsolvable = true; // already done, or not a normal board
			return;
		}
		for (int x = 6; x <= 24; x++) {
			for (int y = 58; y <= 81; y++) {
				if (level.getBlockState(f.actual(x, y, 26)).is(Blocks.WATER)) return; // wait until the water is gone
			}
		}
		EnumMap<Lever, List<Double>> s = timings(layout, doors.toString());
		if (s == null) {
			unsolvable = true;
			return;
		}
		// Levers already flipped have to be flipped back first.
		for (Lever l : Lever.values()) {
			if (l == Lever.WATER || l.start[layout - 1] == null) continue;
			int[] o = l.start[layout - 1];
			boolean moved = !BuiltInRegistries.BLOCK.getKey(level.getBlockState(
					f.actual(ENTRANCE.getX() + o[0], ENTRANCE.getY() + o[1], ENTRANCE.getZ() + o[2])).getBlock()).getPath().equals(l.block);
			if (!moved) continue;
			List<Double> times = s.get(l);
			if (!times.isEmpty() && times.getFirst() == 0.0) times.removeFirst();
			else times.addFirst(0.0);
		}
		solution = s;
		waterStartedAt = 0;
	}

	private static void used(Lever l) {
		if (l == null) return;
		List<Double> times = solution.get(l);
		if (waterStartedAt == 0 && l != Lever.WATER && (times.isEmpty() || times.getFirst() != 0.0)) {
			times.addFirst(0.0); // wrong lever before the water: flip it back
			return;
		}
		if (!times.isEmpty()) times.removeFirst();
		if (waterStartedAt == 0 && l == Lever.WATER) waterStartedAt = System.currentTimeMillis();
	}

	/** Every (lever, time) still to do, soonest first; the water lever goes after other levers at the same time. */
	static List<Map.Entry<Lever, Double>> queue(EnumMap<Lever, List<Double>> s) {
		List<Map.Entry<Lever, Double>> out = new ArrayList<>();
		for (Map.Entry<Lever, List<Double>> e : s.entrySet()) for (double t : e.getValue()) out.add(Map.entry(e.getKey(), t));
		out.sort(Comparator.<Map.Entry<Lever, Double>>comparingDouble(e -> e.getValue() + (e.getKey() == Lever.WATER ? 0.001 : 0))
				.thenComparingInt(e -> e.getKey().ordinal()));
		return out;
	}

	public static void render(Minecraft mc) {
		RoomFrame f = frame;
		EnumMap<Lever, List<Double>> s = solution;
		if (f == null || s == null || mc.player == null) return;
		List<Map.Entry<Lever, Double>> q = queue(s);
		Lever next = q.isEmpty() ? null : q.getFirst().getKey();
		if (next != null) {
			Vec3 at = Vec3.atCenterOf(f.actual(next.lever.getX(), next.lever.getY(), next.lever.getZ()));
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), at, 0x55FF55, 2.5f);
			if (q.size() > 1) {
				Lever after = q.get(1).getKey();
				Waypoints.line(at, Vec3.atCenterOf(f.actual(after.lever.getX(), after.lever.getY(), after.lever.getZ())), 0xFFFFFF, 1.5f);
			}
		}
		long now = System.currentTimeMillis();
		for (Map.Entry<Lever, List<Double>> e : s.entrySet()) {
			Lever l = e.getKey();
			Vec3 base = Vec3.atCenterOf(f.actual(l.lever.getX(), l.lever.getY(), l.lever.getZ()));
			List<Double> times = e.getValue();
			for (int i = 0; i < times.size(); i++) {
				double t = times.get(i);
				long left = waterStartedAt + (long) (t * 1000) - now;
				String text;
				int color;
				if (l == Lever.WATER && t == 0.0 && next != Lever.WATER) {
					text = "WAIT";
					color = 0xFF5555;
				} else if ((waterStartedAt == 0 && t == 0.0) || (waterStartedAt > 0 && left <= 0)) {
					text = "CLICK";
					color = 0x55FF55;
				} else {
					text = String.format(Locale.ROOT, "%.1f", waterStartedAt == 0 ? t : left / 1000.0);
					color = 0xFFFF55;
				}
				Waypoints.text(mc, text, base.add(0, 0.5 * (i + 1), 0), color);
			}
		}
	}

	public static void reset() {
		frame = null;
		solution = null;
		waterStartedAt = 0;
		unsolvable = false;
	}
}
