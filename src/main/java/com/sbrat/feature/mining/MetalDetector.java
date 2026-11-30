package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mines of Divan metal detector: stand still while the detector shows "TREASURE: 12.3m" and SB-Rat narrows
 * the buried chest down to the known chest spots (found from the Keeper statues), then marks it.
 */
public final class MetalDetector {
	public static final Pattern TREASURE = Pattern.compile("TREASURE: (\\d+\\.?\\d?)m");
	private static final Pattern KEEPER = Pattern.compile("^Keeper of (\\w+)$");
	/** Where the Mines of Divan centre is from each Keeper statue. */
	private static final Map<String, int[]> KEEPER_OFFSETS = Map.of(
			"Diamond", new int[]{33, 0, 3}, "Lapis", new int[]{-33, 0, -3},
			"Emerald", new int[]{-3, 0, 33}, "Gold", new int[]{3, 0, -33});
	/** Every spot a treasure chest can be, from the centre of the Mines of Divan. */
	static final int[][] CHESTS = {
			{-38, -22, 26}, {38, -22, -26}, {-40, -22, 18}, {-41, -20, 22}, {-5, -21, 16}, {40, -22, -30}, {-42, -20, -28},
			{-43, -22, -40}, {42, -19, -41}, {43, -21, -16}, {-1, -22, -20}, {6, -21, 28}, {7, -21, 11}, {7, -21, 22},
			{-12, -21, -44}, {12, -22, 31}, {12, -22, -22}, {12, -21, 7}, {12, -21, -43}, {-14, -21, 43}, {-14, -21, 22},
			{-17, -21, 20}, {-20, -22, 0}, {1, -21, 20}, {19, -22, 29}, {20, -22, 0}, {20, -21, -26}, {-23, -22, 40},
			{22, -21, -14}, {-24, -22, 12}, {23, -22, 26}, {23, -22, -39}, {24, -22, 27}, {25, -22, 17}, {29, -21, -44},
			{-31, -21, -12}, {-31, -21, -40}, {30, -21, -25}, {-32, -21, -40}, {-36, -20, 42}, {-37, -21, -14}, {-37, -21, -22}};

	private static BlockPos center;
	private static List<BlockPos> candidates = new ArrayList<>();
	private static boolean newTreasure = true;
	private static double lastDistance = -1;
	private static Vec3 lastPos;

	private MetalDetector() {}

	static boolean inDivan() {
		// location() is the exact spot from the sidebar ("Mines of Divan"); area() is the whole island.
		return SkyblockState.location().toLowerCase(Locale.ROOT).contains("mines of divan");
	}

	public static void init() {
		ChatBus.onActionBar((message, plain) -> {
			if (!SkyToolsConfig.get().mining.metalDetector || !inDivan()) return;
			Matcher m = TREASURE.matcher(plain);
			if (m.find()) onDistance(Double.parseDouble(m.group(1)));
		});
		ChatBus.onChat((message, plain) -> {
			if (inDivan() && plain.startsWith("You found") && !plain.contains(": ")) reset();
		});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> {
			center = null;
			reset();
		});
	}

	private static void reset() {
		newTreasure = true;
		candidates = new ArrayList<>();
	}

	private static void onDistance(double distance) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		if (center == null) findCenter(mc);
		Vec3 pos = mc.player.position();
		// Only trust readings taken standing still (the same distance from the same spot twice in a row).
		if (distance == lastDistance && pos.equals(lastPos)) {
			int before = candidates.size();
			candidates = narrow(newTreasure ? null : candidates, center, pos, distance);
			newTreasure = false;
			if (candidates.isEmpty()) {
				newTreasure = true;
			} else if (candidates.size() != before) {
				Notify.chat(Component.literal(candidates.size() == 1 ? "Metal detector: found the treasure!"
						: "Metal detector: " + candidates.size() + " possible spots. Move a few blocks and stand still again.").withStyle(ChatFormatting.AQUA));
			}
		}
		lastDistance = distance;
		lastPos = pos;
	}

	/**
	 * Chest spots that are {@code distance} away from {@code pos} (±0.25). With no earlier list, starts from every
	 * known spot around {@code center}. Public for the self-test.
	 */
	public static List<BlockPos> narrow(List<BlockPos> previous, BlockPos center, Vec3 pos, double distance) {
		List<BlockPos> from = previous;
		if (from == null) {
			from = new ArrayList<>();
			if (center == null) return from;
			for (int[] o : CHESTS) from.add(center.offset(o[0], o[1] + 1, o[2]));
		}
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos p : from) {
			if (Math.abs(pos.distanceTo(Vec3.atLowerCornerOf(p)) - distance) < 0.25) out.add(p);
		}
		return out;
	}

	/** The Mines of Divan centre from a Keeper statue's name tag. Public for the self-test. */
	public static BlockPos centerFrom(String keeperName, BlockPos statue) {
		Matcher k = KEEPER.matcher(keeperName);
		if (!k.matches() || !KEEPER_OFFSETS.containsKey(k.group(1))) return null;
		int[] o = KEEPER_OFFSETS.get(k.group(1));
		return statue.offset(o[0], o[1], o[2]);
	}

	private static void findCenter(Minecraft mc) {
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(256), ArmorStand::hasCustomName)) {
			BlockPos c = centerFrom(Text.strip(s.getCustomName()).trim(), s.blockPosition());
			if (c != null) {
				center = c;
				return;
			}
		}
	}

	public static void render(Minecraft mc) {
		if (!SkyToolsConfig.get().mining.metalDetector || candidates.isEmpty() || candidates.size() > 8 || !inDivan() || mc.player == null) return;
		for (BlockPos p : candidates) {
			BlockPos chest = p.below();
			if (candidates.size() == 1) {
				Waypoints.solid(new AABB(chest), 0xFFD700, true);
				Waypoints.text(mc, "Treasure", Vec3.atCenterOf(chest).add(0, 0.8, 0), 0xFFD700);
				Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), Vec3.atCenterOf(chest), 0xFFD700, 2f);
			} else {
				Waypoints.outline(new AABB(chest), 0xAAAAAA, true);
			}
		}
	}
}
