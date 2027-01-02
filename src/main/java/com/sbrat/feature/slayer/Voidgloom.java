package com.sbrat.feature.slayer;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.ClientTicks;
import com.sbrat.util.NameTags;
import com.sbrat.util.SkyblockItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Voidgloom Seraph fight: lines to your own boss's beacons (Yang Glyphs) and to the heads (Nukekubi Fixations), the time
 * left to break a beacon, hits left on the shield and how long the lasers go on. Only runs while your own boss is alive.
 */
public final class Voidgloom {
	public static final String NAME = "Voidgloom Seraph";
	/** The skin of the heads the boss spawns. */
	public static final String HEAD_SKIN = "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3";
	/** "☠ Voidgloom Seraph IV 94 Hits": its name tag while the shield is up. */
	public static final Pattern SHIELD = Pattern.compile("Voidgloom Seraph(?: [IV]+)?\\s+(\\d{1,4}) Hits?\\b");
	/** It sits still for this long, lasers included. */
	private static final long LASER_MS = 8000;
	private static final int BEACON = 0xFF5555, HEAD = 0x55FFFF, LASER = 0xD070FF, HOLDING = 0xFFAA00, HITS = 0xFFFF55;

	private static ClientLevel level;
	private static BeaconTracker beacons = new BeaconTracker();
	private static List<Entity> flying = List.of();
	private static List<Entity> heads = List.of();
	/** Every head seen in this fight. */
	private static final Map<Integer, Head> seenHeads = new HashMap<>();
	/** Name tags can arrive a moment after a head: one nobody else was around for is looked at again this long. */
	private static final int HEAD_RECHECK_TICKS = 20;
	private static int hits;
	private static long laserSince;

	/** What the slayer box says about the fight, "" for nothing. */
	public record Status(String text, int color) {}

	/** Whether a head is after you: decided once another fighter is known, or never if none shows up in time. */
	static final class Head {
		private final int firstTick;
		private boolean decided, mine = true;

		Head(int tick) {
			firstTick = tick;
		}

		boolean mine(int tick, boolean othersAround, java.util.function.BooleanSupplier closestToMe) {
			if (!decided && othersAround) {
				mine = closestToMe.getAsBoolean();
				decided = true;
			} else if (tick - firstTick >= HEAD_RECHECK_TICKS) {
				decided = true;
			}
			return mine;
		}
	}

	private Voidgloom() {}

	static void reset() {
		if (level == null) return;
		level = null;
		beacons = new BeaconTracker();
		flying = List.of();
		heads = List.of();
		seenHeads.clear();
		hits = 0;
		laserSince = 0;
	}

	/** @param boss your boss, null while it can't be seen */
	static void tick(Minecraft mc, Entity boss) {
		if (level != mc.level) {
			reset();
			level = mc.level;
		}
		int tick = ClientTicks.now();
		long now = System.currentTimeMillis();
		if (boss == null) {
			beacons.bossGone();
			hits = 0;
			laserSince = 0;
		} else {
			beacons.boss(tick, boss.position(), holdsBeacon(boss));
			hits = shieldHits(mc, boss);
			// it sits on an armor stand while it spins its lasers
			if (boss.getVehicle() == null) laserSince = 0;
			else if (laserSince == 0) laserSince = now;
		}

		Set<String> others = otherFighters(mc);
		List<Entity> foundHeads = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || e.isRemoved()) continue;
			ItemStack worn = stand.getItemBySlot(EquipmentSlot.HEAD);
			if (worn.isEmpty()) continue;
			if (worn.is(Items.BEACON)) {
				beacons.fly(tick, e.getId(), headOf(stand, e.position()));
			} else if (SkyblockItems.headTexture(worn).equals(HEAD_SKIN)
					&& seenHeads.computeIfAbsent(e.getId(), id -> new Head(tick)).mine(tick, !others.isEmpty(), () -> closestToMe(mc, e.position(), others))) {
				foundHeads.add(e);
			}
		}
		heads = foundHeads;

		for (BlockPos pos : beacons.blocks()) if (!mc.level.getBlockState(pos).is(Blocks.BEACON)) beacons.gone(pos);
		beacons.update(tick, others.isEmpty());
		List<Entity> inAir = new ArrayList<>();
		for (int id : beacons.inAir()) {
			Entity e = mc.level.getEntity(id);
			if (e != null) inAir.add(e);
		}
		flying = inAir;
		if (beacons.takeNew() && SkyToolsConfig.get().slayer.beaconAlert) {
			Notify.title(Component.literal("BEACON").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					Component.literal("Stand on it or next to it").withStyle(ChatFormatting.YELLOW), 25);
			Notify.ping();
		}
	}

	/**
	 * Whether an Enderman carries a beacon. Read from the data the server sent about it: Minecraft 26.2 and 26.3 name the
	 * Enderman class differently, and one jar runs on both. A carried block is the only block an Enderman's data has.
	 */
	private static boolean holdsBeacon(Entity boss) {
		List<SynchedEntityData.DataValue<?>> data = boss.getEntityData().getNonDefaultValues();
		if (data == null) return false;
		for (SynchedEntityData.DataValue<?> d : data) {
			if (d.value() instanceof Optional<?> o && o.orElse(null) instanceof BlockState held && held.is(Blocks.BEACON)) return true;
		}
		return false;
	}

	/** The server changed a block. Called while packets are handled, before the block is in the world. */
	public static void onBlockUpdate(ClientLevel in, BlockPos pos, BlockState state) {
		if (level == null || level != in || !state.is(Blocks.BEACON)) return;
		if (in.getBlockState(pos).is(Blocks.BEACON)) return; // it was there already
		beacons.land(ClientTicks.now(), pos.immutable(), System.currentTimeMillis());
	}

	/** Players near you, other than you, with a boss of their own. */
	private static Set<String> otherFighters(Minecraft mc) {
		String me = mc.player.getName().getString();
		Set<String> out = new HashSet<>();
		for (NameTags.Tag t : NameTags.all(mc)) {
			if (!t.text().startsWith("Spawned by: ")) continue;
			String who = t.text().substring(12).trim();
			if (!who.equals(me)) out.add(who);
		}
		return out;
	}

	/** Heads show up around the player they're after, so one is yours unless another fighter is closer to it. */
	private static boolean closestToMe(Minecraft mc, Vec3 head, Set<String> others) {
		if (others.isEmpty()) return true;
		List<Vec3> at = new ArrayList<>();
		for (var p : mc.level.players()) if (p != mc.player && others.contains(p.getName().getString())) at.add(p.position());
		return closest(head, mc.player.position(), at);
	}

	static boolean closest(Vec3 head, Vec3 me, Collection<Vec3> others) {
		double mine = head.distanceToSqr(me);
		return others.stream().noneMatch(o -> head.distanceToSqr(o) < mine);
	}

	/** Hits left on your boss's shield, 0 without one. */
	private static int shieldHits(Minecraft mc, Entity boss) {
		int best = 0;
		double bestD = Double.MAX_VALUE;
		for (NameTags.Tag t : NameTags.in(mc, boss.getBoundingBox().inflate(1.5, 3, 1.5))) {
			int n = shieldHits(t.text());
			double d = t.stand().distanceToSqr(boss); // someone else's boss can stand in yours
			if (n > 0 && d < bestD) {
				best = n;
				bestD = d;
			}
		}
		return best;
	}

	/** 94 from "☠ Voidgloom Seraph IV 94 Hits", 0 for any other tag. */
	static int shieldHits(String tag) {
		Matcher m = SHIELD.matcher(tag);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	/** The slayer box's line for right now. */
	static Status status() {
		long now = System.currentTimeMillis();
		long fuse = -1;
		for (BeaconTracker.Landed b : beacons.landed()) fuse = fuse < 0 ? b.left(now) : Math.min(fuse, b.left(now));
		long laser = laserSince == 0 ? -1 : Math.max(0, LASER_MS - (now - laserSince));
		return status(fuse, !flying.isEmpty(), beacons.holding(), laser, heads.size(), hits);
	}

	/**
	 * Everything going on, the most urgent first and in its color.
	 *
	 * @param fuse milliseconds left to break a landed beacon, -1 without one
	 * @param laser milliseconds the lasers go on for, -1 without them
	 */
	static Status status(long fuse, boolean thrown, boolean holding, long laser, int heads, int hits) {
		List<String> parts = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		if (fuse >= 0 || thrown || holding) {
			parts.add(fuse >= 0 ? "BEACON! " + secs(fuse) : thrown ? "BEACON thrown!" : "Beacon coming");
			colors.add(fuse >= 0 || thrown ? BEACON : HOLDING);
		}
		if (heads > 0) {
			parts.add(heads == 1 ? "1 head" : heads + " heads");
			colors.add(HEAD);
		}
		if (laser >= 0) {
			parts.add("Lasers " + secs(laser));
			colors.add(LASER);
		}
		if (hits > 0) {
			parts.add("Shield " + hits + (hits == 1 ? " hit" : " hits"));
			colors.add(HITS);
		}
		return new Status(String.join(", ", parts), colors.isEmpty() ? 0xFFFFFF : colors.get(0));
	}

	private static String secs(long ms) {
		return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
	}

	/** The middle of what an armor stand wears on its head, with its feet at {@code feet}. */
	private static Vec3 headOf(Entity stand, Vec3 feet) {
		return feet.add(0, stand instanceof ArmorStand a && a.isSmall() ? 0.85 : 1.7, 0);
	}

	static void render(Minecraft mc) {
		if (level == null || level != mc.level || mc.player == null) return;
		SkyToolsConfig.Slayer c = SkyToolsConfig.get().slayer;
		// like the boss outline: with that off ("Play it safe" turns it off), nothing is boxed through walls
		boolean walls = c.highlightBoss;
		float pt = Waypoints.partialTick();
		Vec3 eye = mc.player.getEyePosition(pt).add(mc.player.getViewVector(pt).scale(0.5));
		long now = System.currentTimeMillis();
		for (BeaconTracker.Landed b : beacons.landed()) {
			Vec3 at = Vec3.atCenterOf(b.pos());
			if (c.bossMechanics) {
				Waypoints.solid(new AABB(b.pos()), BEACON, walls);
				if (walls) Waypoints.text(mc, "BEACON " + secs(b.left(now)), at.add(0, 0.8, 0), BEACON);
			}
			if (c.beaconLine) Waypoints.line(eye, at, BEACON, 3f);
		}
		for (Entity e : flying) target(e, pt, eye, BEACON, c.bossMechanics, walls, c.beaconLine);
		for (Entity e : heads) target(e, pt, eye, HEAD, c.bossMechanics, walls, c.headLine);
	}

	private static void target(Entity stand, float pt, Vec3 eye, int color, boolean box, boolean walls, boolean line) {
		if (stand.isRemoved()) return;
		Vec3 at = headOf(stand, stand.getPosition(pt));
		if (box) Waypoints.outline(AABB.ofSize(at, 0.7, 0.7, 0.7), color, walls);
		if (line) Waypoints.line(eye, at, color, color == BEACON ? 3f : 2f);
	}
}
