package com.sbrat.feature.crimson;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Kuudra: where each supply / fuel cell is (from the supply Giants), where to drop supplies, ballista build spots,
 * a danger title when the floor under you turns colored, safe spots / pearl spots (positions from Skyblocker,
 * LGPL-3.0 — see THIRD_PARTY_NOTICES.md), and a HUD with the phase, supplies placed and phase time.
 */
public final class Kuudra {
	public enum Phase {
		NONE("Waiting"), SUPPLIES("Supplies"), BUILD("Build"), FUEL("Fuel & stun"), KILL("Kill"), LAIR("Lair"), DONE("Done");

		public final String label;

		Phase(String label) {
			this.label = label;
		}
	}

	public static final Pattern RECOVERED = Pattern.compile("^(?:\\[[^\\]]+\\] )?(\\w+) recovered one of Elle's supplies! \\((\\d)/6\\)$");
	private static Phase phase = Phase.NONE;
	private static long phaseAt;
	private static int placed;
	private static List<Vec3> dropOffs = List.of();
	private static boolean was;
	private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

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

	public static void init() {
		HudManager.add(new Hud());
		ChatBus.onChat((message, plain) -> {
			if (inKuudra()) onChat(plain.trim());
		});
	}

	/** Phase changes from Elle's lines, supplies placed from "… recovered one of Elle's supplies! (3/6)". Public for the self-test. */
	public static void onChat(String plain) {
		Matcher m = RECOVERED.matcher(plain);
		if (m.matches()) {
			placed = Integer.parseInt(m.group(2));
			return;
		}
		if (!plain.startsWith("[NPC] Elle: ") && (plain.contains(": ") || !plain.contains("KUUDRA DOWN!"))) return;
		if (plain.contains("All of the supplies fell into the lava")) setPhase(Phase.SUPPLIES);
		else if (plain.contains("build the Ballista")) setPhase(Phase.BUILD);
		else if (plain.contains("The Ballista is finally ready")) setPhase(Phase.FUEL);
		else if (plain.contains("SURELY THAT'S IT")) setPhase(Phase.KILL);
		else if (plain.contains("Is this Kuudra's real lair")) setPhase(Phase.LAIR);
		else if (plain.contains("KUUDRA DOWN!")) setPhase(Phase.DONE);
	}

	private static void setPhase(Phase p) {
		if (p == phase) return;
		phase = p;
		phaseAt = System.currentTimeMillis();
		if (p == Phase.SUPPLIES) placed = 0;
		if (p == Phase.BUILD) placed = 6;
	}

	public static Phase phase() {
		return phase;
	}

	public static int placed() {
		return placed;
	}

	/** Back to the start, for a new run. */
	public static void reset() {
		phase = Phase.NONE;
		phaseAt = System.currentTimeMillis();
		placed = 0;
		dropOffs = List.of();
	}

	public static void tick(Minecraft mc) {
		boolean in = mc.player != null && mc.level != null && inKuudra();
		if (in != was || mc.level != lastLevel) { // a requeue goes from one Kuudra straight to the next
			was = in;
			lastLevel = mc.level;
			reset();
		}
		if (!in || mc.player.tickCount % 5 != 0) {
			if (!in) {
				supplies = List.of();
				builds = List.of();
			}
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
			List<Vec3> d = new ArrayList<>();
			if (phase == Phase.NONE || phase == Phase.SUPPLIES) {
				for (ArmorStand a : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(200), ArmorStand::hasCustomName)) {
					if (isDropOff(Text.strip(a.getCustomName()))) d.add(a.position());
				}
			}
			dropOffs = d;
		}
	}

	/** The name tag over a supply pile that still needs its chest. Public for the self-test. */
	public static boolean isDropOff(String name) {
		return name.contains("BRING SUPPLY CHEST HERE");
	}

	/** Pearl spots matter while supplies are being fetched (or when the phase isn't known yet). */
	static boolean showPearls() {
		return phase == Phase.NONE || phase == Phase.SUPPLIES;
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || !inKuudra() || !SkyToolsConfig.get().crimson.kuudraWaypoints) return;
		String crate = phase == Phase.FUEL ? "Fuel cell" : "Supply";
		for (Vec3 s : supplies) {
			Waypoints.solid(new AABB(s.x - 0.5, s.y, s.z - 0.5, s.x + 0.5, s.y + 1, s.z + 0.5), 0xFFFFFF, true);
			Waypoints.text(mc, crate, s.add(0, 1.5, 0), 0xFFFFFF);
		}
		for (Vec3 d : dropOffs) {
			Waypoints.outline(new AABB(d.x - 1, d.y - 0.5, d.z - 1, d.x + 1, d.y + 1.5, d.z + 1), 0x55FF55, true);
			Waypoints.text(mc, "Drop supply", d.add(0, 2.5, 0), 0x55FF55);
		}
		for (BlockPos b : builds) Waypoints.outline(new AABB(b), 0xFFAA00, true);
		for (BlockPos p : safeSpots()) Waypoints.drawDot(Vec3.atCenterOf(p), 0xFF55FF);
		if (!showPearls()) return;
		BlockPos nearest = null;
		double best = 12 * 12;
		for (BlockPos p : pearlSpots()) {
			Waypoints.drawDot(Vec3.atCenterOf(p), 0x39757D);
			double d = mc.player.distanceToSqr(Vec3.atCenterOf(p));
			if (d < best) {
				best = d;
				nearest = p;
			}
		}
		if (nearest != null) Waypoints.text(mc, "Pearl spot", Vec3.atCenterOf(nearest).add(0, 1, 0), 0x55FFFF);
	}

	/** Kuudra HUD: the phase, supplies placed and how long this phase has run. */
	public static final class Hud extends HudWidget {
		public Hud() {
			super("kuudra", "Kuudra", 4, 156);
		}

		@Override
		public boolean enabled() {
			return SkyToolsConfig.get().crimson.kuudraHud;
		}

		@Override
		public boolean visible() {
			return inKuudra();
		}

		@Override
		public List<Component> lines() {
			return build(phase, placed, phase == Phase.NONE ? -1 : System.currentTimeMillis() - phaseAt);
		}

		@Override
		public List<Component> exampleLines() {
			return build(Phase.SUPPLIES, 3, 42_000);
		}

		static List<Component> build(Phase p, int placed, long ms) {
			List<Component> out = new ArrayList<>();
			out.add(title("Kuudra", ChatFormatting.RED));
			String time = ms < 0 ? "" : " " + ms / 60_000 + ":" + String.format(java.util.Locale.ROOT, "%02d", ms / 1000 % 60);
			out.add(Component.literal("Phase: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(p.label + time).withStyle(ChatFormatting.WHITE)));
			if (p == Phase.NONE || p == Phase.SUPPLIES) {
				out.add(Component.literal("Supplies: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(placed + "/6").withStyle(placed >= 6 ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
			}
			return out;
		}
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
