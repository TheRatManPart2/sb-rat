package com.sbrat.feature.crimson;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Kuudra: where each supply / fuel cell is (from the supply Giants), ballista build spots, a danger title when
 * the floor under you turns colored, and safe spots / pearl spots (positions from Skyblocker, LGPL-3.0 — see
 * THIRD_PARTY_NOTICES.md).
 */
public final class Kuudra {
	private static final Map<String, Integer> DANGER = Map.of("green_terracotta", 0x55AA55, "lime_terracotta", 0x55FF55,
			"yellow_terracotta", 0xFFFF55, "orange_terracotta", 0xFFAA00, "pink_terracotta", 0xFF77CC, "red_terracotta", 0xFF5555);
	private static List<BlockPos> safeSpots, pearlSpots;
	private static List<Vec3> supplies = List.of();
	private static List<BlockPos> builds = List.of();
	private static int lastDanger;

	private Kuudra() {}

	public static boolean inKuudra() {
		return Locraw.mode().equalsIgnoreCase("kuudra");
	}

	/** Where a supply Giant's supply crate lands: 4.5 blocks out along its facing (+115°), at y 75. Public for the self-test. */
	public static Vec3 supplySpot(double gx, double gz, float yaw) {
		double a = Math.toRadians(yaw + 115);
		return new Vec3(gx + 4.5 * Math.cos(a), 75, gz + 4.5 * Math.sin(a));
	}

	/** Danger color for the block under you, or 0. Public for the self-test. */
	public static int dangerColor(String blockPath) {
		return DANGER.getOrDefault(blockPath, 0);
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.tickCount % 5 != 0 || !inKuudra()) {
			supplies = List.of();
			builds = List.of();
			return;
		}
		SkyToolsConfig.Crimson c = SkyToolsConfig.get().crimson;
		if (c.kuudraDanger) {
			int color = 0;
			for (int i = 1; i <= 5 && color == 0; i++) {
				color = dangerColor(BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(mc.player.blockPosition().below(i)).getBlock()).getPath());
			}
			if (color != 0 && color != lastDanger) {
				int rgb = color;
				Notify.title(Component.literal("DANGER").withStyle(s -> s.withColor(rgb).withBold(true)), null, 10);
			}
			lastDanger = color;
		}
		if (c.kuudraWaypoints) {
			List<Vec3> s = new ArrayList<>();
			for (Giant g : mc.level.getEntitiesOfClass(Giant.class, mc.player.getBoundingBox().inflate(200), g -> g.getY() < 67)) {
				s.add(supplySpot(g.getX(), g.getZ(), g.getYRot()));
			}
			supplies = s;
			List<BlockPos> b = new ArrayList<>();
			for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(100), ArmorStand::hasCustomName)) {
				if (Text.strip(a.getCustomName()).contains("SNEAK + PUNCH")) b.add(a.blockPosition());
			}
			builds = b;
		}
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || !inKuudra() || !SkyToolsConfig.get().crimson.kuudraWaypoints) return;
		for (Vec3 s : supplies) {
			Waypoints.solid(new AABB(s.x - 0.5, s.y, s.z - 0.5, s.x + 0.5, s.y + 1, s.z + 0.5), 0xFFFFFF, true);
			Waypoints.text(mc, "Supply", s.add(0, 1.5, 0), 0xFFFFFF);
		}
		for (BlockPos b : builds) Waypoints.outline(new AABB(b), 0xFFAA00, true);
		for (BlockPos p : safeSpots()) Waypoints.drawDot(Vec3.atCenterOf(p), 0xFF55FF);
		for (BlockPos p : pearlSpots()) Waypoints.drawDot(Vec3.atCenterOf(p), 0x39757D);
	}

	static List<BlockPos> safeSpots() {
		if (safeSpots == null) safeSpots = load("/assets/sbrat/data/kuudra_safe_spots.json");
		return safeSpots;
	}

	static List<BlockPos> pearlSpots() {
		if (pearlSpots == null) pearlSpots = load("/assets/sbrat/data/kuudra_pearl_spots.json");
		return pearlSpots;
	}

	private static List<BlockPos> load(String path) {
		List<BlockPos> out = new ArrayList<>();
		try (InputStream in = Kuudra.class.getResourceAsStream(path)) {
			if (in != null) {
				JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				for (JsonElement e : root.getAsJsonArray("waypoints")) {
					JsonObject o = e.getAsJsonObject();
					out.add(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
				}
			}
		} catch (Exception ex) {
			SkyTools.LOGGER.error("Could not read {}", path, ex);
		}
		return List.copyOf(out);
	}

	/** For the self-test. */
	public static int[] spotCounts() {
		return new int[]{safeSpots().size(), pearlSpots().size()};
	}
}
