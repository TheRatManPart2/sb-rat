package com.sbrat.feature.crimson;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.Text;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.skeleton.WitherSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dojo (Crimson Isle) helpers, one per test — they only show things, you still do the test:
 * Force (timers over zombies, minus-point zombies glow red), Stamina (holes in the walls), Mastery (countdown on
 * each lime block, a line to the next), Swiftness (the newest lime block), Control (where to aim), Tenacity
 * (where each fireball lands). Discipline lives in {@link com.sbrat.feature.combat.MobHighlights}.
 */
public final class Dojo {
	public static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
	public static final Pattern TEST = Pattern.compile("^Test of (\\w+) OBJECTIVES$");
	private static final long ZOMBIE_LIFE = 10_100, BLOCK_LIFE = 6_550;

	private static boolean inArena;
	private static String test = "";
	private static ClientLevel lastLevel;

	private static final Int2LongOpenHashMap forceZombies = new Int2LongOpenHashMap(); // entity id -> expires at
	private static volatile IntOpenHashSet negative = new IntOpenHashSet();
	private static final List<BlockPos> mastery = new ArrayList<>();
	private static final Map<BlockPos, Long> masteryEnds = new HashMap<>();
	private static BlockPos swiftness;
	private static WitherSkeleton controlTarget;
	private static Vec3 controlLast, controlLead = Vec3.ZERO;
	private static final Map<Integer, Vec3> fireballs = new HashMap<>(); // armor stand id -> where it appeared
	private static BlockPos staminaCenter;
	private static final List<BlockPos> staminaHoles = new ArrayList<>();

	private Dojo() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			Minecraft mc = Minecraft.getInstance();
			if (!active() || mc.player == null || entity.distanceTo(mc.player) > 50) return;
			switch (test) {
				case "Force" -> { if (entity instanceof Zombie) forceZombies.put(entity.getId(), System.currentTimeMillis() + ZOMBIE_LIFE); }
				case "Control" -> { if (entity instanceof WitherSkeleton w && controlTarget == null) controlTarget = w; }
				case "Tenacity" -> { if (entity instanceof ArmorStand) fireballs.put(entity.getId(), entity.position()); }
				default -> { }
			}
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && active() && test.equals("Force") && forceZombies.containsKey(entity.getId())) {
				forceZombies.put(entity.getId(), System.currentTimeMillis() + ZOMBIE_LIFE); // a hit resets its timer
			}
			return InteractionResult.PASS;
		});
	}

	/** Tracks the arena and which test is running. Public for the self-test. */
	public static void onChat(String plain) {
		if (plain.equals(START)) {
			reset();
			inArena = true;
			return;
		}
		if (!inArena) return;
		if (plain.equals("CHALLENGE COMPLETED") || plain.equals("CHALLENGE FAILED")) {
			reset();
			return;
		}
		Matcher m = TEST.matcher(plain);
		if (m.matches() && test.isEmpty()) test = m.group(1);
	}

	/** The test running now ("Force", "Mastery"…), or "". */
	public static String test() {
		return test;
	}

	public static void reset() {
		inArena = false;
		test = "";
		forceZombies.clear();
		negative = new IntOpenHashSet();
		mastery.clear();
		masteryEnds.clear();
		swiftness = null;
		controlTarget = null;
		controlLast = null;
		controlLead = Vec3.ZERO;
		fireballs.clear();
		staminaCenter = null;
		staminaHoles.clear();
	}

	static boolean active() {
		return inArena && !test.isEmpty() && SkyToolsConfig.get().crimson.dojoHelpers && Locraw.mode().equalsIgnoreCase("crimson_isle");
	}

	/** Lime wool appearing / disappearing (Mastery and Swiftness). Called on the game thread. */
	public static void onBlockUpdate(BlockPos pos, BlockState state) {
		if (!active()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		BlockPos p = pos.immutable();
		boolean lime = state.is(Blocks.WOOL.lime());
		if (test.equals("Mastery")) {
			if (lime && !masteryEnds.containsKey(p)) {
				mastery.add(p);
				long travel = (long) (mc.player.position().distanceTo(Vec3.atCenterOf(p)) * 1000 / 60); // a full-draw arrow flies ~60 blocks/s
				masteryEnds.put(p, System.currentTimeMillis() + BLOCK_LIFE - ping(mc) - travel);
			} else if (state.isAir()) {
				mastery.remove(p);
				masteryEnds.remove(p);
			}
		} else if (test.equals("Swiftness") && lime) {
			swiftness = p;
		}
	}

	private static long ping(Minecraft mc) {
		if (mc.getConnection() == null || mc.player == null) return 0;
		PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? 0 : Math.max(0, info.getLatency());
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			reset();
		}
		if (!active() || mc.player == null || mc.level == null || mc.player.tickCount % 3 != 0) return;
		long now = System.currentTimeMillis();
		switch (test) {
			case "Force" -> {
				IntOpenHashSet neg = new IntOpenHashSet();
				forceZombies.keySet().removeIf(id -> mc.level.getEntity(id) == null);
				for (Zombie z : mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(40), Zombie::isAlive)) {
					if (isNegative(tagOf(mc, z))) neg.add(z.getId());
				}
				negative = neg;
			}
			case "Control" -> {
				if (controlTarget != null && controlTarget.isAlive()) {
					Vec3 pos = controlTarget.position();
					if (controlLast != null) {
						Vec3 moved = pos.subtract(controlLast).multiply(1, 0.1, 1);
						controlLead = moved.scale(1 + 3 / 20d + ping(mc) / 1000d);
					}
					controlLast = pos;
				}
			}
			case "Stamina" -> stamina(mc);
			default -> { }
		}
		masteryEnds.entrySet().removeIf(e -> now - e.getValue() > 5000);
		mastery.removeIf(p -> !masteryEnds.containsKey(p));
	}

	/** The points name over a Force zombie: its own name or the tag just above it. */
	private static String tagOf(Minecraft mc, Zombie z) {
		if (z.hasCustomName()) return Text.strip(z.getCustomName());
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, z.getBoundingBox().inflate(0.5, 1.5, 0.5), ArmorStand::hasCustomName)) {
			return Text.strip(s.getCustomName());
		}
		return "";
	}

	/** A Force zombie worth minus points ("-500"). Public for the self-test. */
	public static boolean isNegative(String name) {
		return name.matches(".*-\\s?[\\d,]+.*");
	}

	public static int glowColor(Entity e) {
		IntOpenHashSet n = negative;
		return !n.isEmpty() && n.contains(e.getId()) && active() ? 0xFF5555 : -1;
	}

	// ---------------------------------------------------------------- Stamina

	private static void stamina(Minecraft mc) {
		BlockPos me = mc.player.blockPosition();
		if (staminaCenter == null) {
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-10, -5, -10), me.offset(10, -1, 10))) {
				if (mc.level.getBlockState(p).is(Blocks.CHISELED_STONE_BRICKS)) {
					staminaCenter = p.immutable();
					break;
				}
			}
			return;
		}
		int baseY = staminaCenter.getY() + 1;
		Map<Integer, List<BlockPos>> byX = new HashMap<>(), byZ = new HashMap<>();
		for (int x = staminaCenter.getX() - 15; x < staminaCenter.getX() + 15; x++) {
			for (int z = staminaCenter.getZ() - 15; z < staminaCenter.getZ() + 15; z++) {
				BlockPos p = new BlockPos(x, baseY, z);
				if (mc.level.getBlockState(p).isAir()) continue;
				byX.computeIfAbsent(x, k -> new ArrayList<>()).add(p);
				byZ.computeIfAbsent(z, k -> new ArrayList<>()).add(p);
			}
		}
		List<BlockPos> holes = new ArrayList<>();
		for (Map<Integer, List<BlockPos>> lines : List.of(byX, byZ)) {
			for (List<BlockPos> line : lines.values()) {
				if (line.size() < 13) continue; // shorter runs are bits of other walls crossing
				holes.addAll(wallHoles(mc, line, lines == byX));
			}
		}
		staminaHoles.clear();
		staminaHoles.addAll(holes);
	}

	/** Air blocks inside one wall (a line of blocks five high). */
	private static List<BlockPos> wallHoles(Minecraft mc, List<BlockPos> line, boolean alongZ) {
		int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
		for (BlockPos p : line) {
			int v = alongZ ? p.getZ() : p.getX();
			min = Math.min(min, v);
			max = Math.max(max, v);
		}
		BlockPos first = line.getFirst();
		List<BlockPos> out = new ArrayList<>();
		for (int v = min; v <= max; v++) {
			for (int dy = 0; dy < 5; dy++) {
				BlockPos p = alongZ ? new BlockPos(first.getX(), first.getY() + dy, v) : new BlockPos(v, first.getY() + dy, first.getZ());
				if (mc.level.getBlockState(p).isAir()) out.add(p);
			}
		}
		return out;
	}

	// ---------------------------------------------------------------- render

	public static void render(Minecraft mc) {
		if (!active() || mc.player == null || mc.level == null) return;
		long now = System.currentTimeMillis();
		Vec3 eye = mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5));
		switch (test) {
			case "Force" -> {
				for (var e : forceZombies.int2LongEntrySet()) {
					Entity z = mc.level.getEntity(e.getIntKey());
					if (z == null) continue;
					double s = Math.max(0, (e.getLongValue() - now) / 1000.0);
					Waypoints.text(mc, String.format(Locale.ROOT, "%.1f", s), Waypoints.lerpedBox(z).getCenter().add(0, 1.4, 0),
							s > 1 ? 0x55FF55 : s > 0 ? 0xFFFF55 : 0xFF5555);
				}
			}
			case "Mastery" -> {
				for (int i = 0; i < mastery.size(); i++) {
					BlockPos p = mastery.get(i);
					double s = Math.max(0, (masteryEnds.getOrDefault(p, now) - now) / 1000.0);
					Waypoints.outline(new AABB(p), i == 0 ? 0x55FF55 : 0xAAAAAA, true);
					Waypoints.text(mc, String.format(Locale.ROOT, "%.2f", s), Vec3.atCenterOf(p).add(0, 1, 0), s > 2 ? 0x55FF55 : s > 1 ? 0xFFFF55 : 0xFF5555);
				}
				if (!mastery.isEmpty()) Waypoints.line(eye, Vec3.atCenterOf(mastery.getFirst()), 0xAAAAAA, 2f);
				if (mastery.size() >= 2) Waypoints.line(Vec3.atCenterOf(mastery.get(0)), Vec3.atCenterOf(mastery.get(1)), 0xAAAAAA, 2f);
			}
			case "Swiftness" -> {
				if (swiftness != null) Waypoints.solid(new AABB(swiftness), 0x55FF55, true);
			}
			case "Control" -> {
				if (controlTarget != null && controlTarget.isAlive()) {
					Vec3 aim = controlTarget.getEyePosition(Waypoints.partialTick()).add(controlLead);
					AABB box = new AABB(aim.add(-0.5, -0.5, -0.5), aim.add(0.5, 0.5, 0.5));
					Vec3 from = mc.player.getEyePosition(Waypoints.partialTick());
					boolean onIt = box.clip(from, from.add(mc.player.getViewVector(Waypoints.partialTick()).scale(30))).isPresent();
					Waypoints.outline(box, onIt ? 0x55FF55 : 0xAAAAAA, true);
				}
			}
			case "Tenacity" -> {
				fireballs.keySet().removeIf(id -> mc.level.getEntity(id) == null);
				for (Map.Entry<Integer, Vec3> f : fireballs.entrySet()) {
					Entity ball = mc.level.getEntity(f.getKey());
					if (ball == null) continue;
					Vec3 dir = ball.position().subtract(f.getValue());
					if (dir.length() < 0.02) continue;
					Vec3 end = f.getValue().add(dir.scale(100));
					Waypoints.line(f.getValue(), end, 0xFF5555, 2f);
					BlockHitResult hit = mc.level.clip(new ClipContext(f.getValue(), end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, ball));
					if (hit.getType() == HitResult.Type.BLOCK) Waypoints.solid(new AABB(hit.getBlockPos()), 0xFF5555, false);
				}
			}
			case "Stamina" -> {
				for (BlockPos p : staminaHoles) Waypoints.solid(new AABB(p), 0x55FF55, false);
			}
			default -> { }
		}
	}
}
