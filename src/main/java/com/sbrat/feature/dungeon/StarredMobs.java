package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Set;

/**
 * Outlines the starred mobs in the dungeon room you're in, through walls unless that's turned off. Hypixel
 * marks them with a "✯" in the name tag floating over the mob (an armor stand), so we find those tags and
 * outline the mob standing under each one.
 */
public final class StarredMobs {

	/** The room you're in (all its grid segments), worked out again when you walk into another segment. */
	private static Set<Seg> room = Set.of();
	private static Seg roomSeg;
	private static ClientLevel roomLevel;
	/** When to look again because part of the room wasn't loaded yet (0: the whole room is known). */
	private static long retryAt;

	private StarredMobs() {}

	/** True for a dungeon mob name tag that marks a starred mob. Public for the self-test. */
	public static boolean isStarredTag(String plainName) {
		return plainName.contains("✯") && !plainName.contains(" 0❤") && !plainName.endsWith(" 0");
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		SkyToolsConfig.Dungeons cfg = SkyToolsConfig.get().dungeons;
		if (!cfg.starredMobs || mc.level == null || mc.player == null || !SkyblockState.inDungeon()) return;
		Set<Seg> here = currentRoom(mc);
		AABB area = mc.player.getBoundingBox().inflate(48, 24, 48);
		List<ArmorStand> tags = mc.level.getEntitiesOfClass(ArmorStand.class, area,
				a -> a.hasCustomName() && isStarredTag(Text.strip(a.getCustomName())));
		for (ArmorStand tag : tags) {
			LivingEntity body = mobUnder(mc, tag);
			if (body != null && inRoom(here, body.getBlockX(), body.getBlockZ())) Waypoints.outline(Waypoints.lerpedBox(body), SkyToolsConfig.get().look.starredMobs, cfg.starredMobsThroughWalls);
		}
	}

	/** The segments of the room you're in, or none when you're off the room grid (the boss fight). */
	private static Set<Seg> currentRoom(Minecraft mc) {
		Seg seg = RoomMatcher.segmentOf(mc.player.getBlockX(), mc.player.getBlockZ());
		if (!RoomMatcher.onGrid(seg)) return Set.of();
		long now = System.currentTimeMillis();
		if (mc.level == roomLevel && seg.equals(roomSeg) && (retryAt == 0 || now < retryAt)) return room;
		boolean sameRoom = mc.level == roomLevel && retryAt == 0 && room.contains(seg);
		roomLevel = mc.level;
		roomSeg = seg;
		if (sameRoom) return room;
		Set<Seg> segs = SecretWaypoints.segmentsAt(mc.level, seg);
		room = segs != null ? segs : Set.of(seg);
		retryAt = segs != null ? 0 : now + 500L;
		return room;
	}

	/** Whether a block is in the room made of these segments. No segments (the boss fight) means everywhere counts. */
	static boolean inRoom(Set<Seg> room, int x, int z) {
		return room.isEmpty() || room.contains(RoomMatcher.segmentOf(x, z));
	}

	/** The mob right below a name tag: closest living thing within a block sideways and 3.5 blocks down. */
	private static LivingEntity mobUnder(Minecraft mc, ArmorStand tag) {
		AABB below = new AABB(tag.getX() - 0.9, tag.getY() - 3.5, tag.getZ() - 0.9,
				tag.getX() + 0.9, tag.getY() + 0.4, tag.getZ() + 0.9);
		LivingEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, below,
				e -> !(e instanceof ArmorStand) && e != mc.player && e.isAlive())) {
			double dx = e.getX() - tag.getX(), dz = e.getZ() - tag.getZ();
			double d = dx * dx + dz * dz;
			if (d < bestD) {
				bestD = d;
				best = e;
			}
		}
		return best;
	}
}
