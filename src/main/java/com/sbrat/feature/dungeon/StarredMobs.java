package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import com.sbrat.util.NameTags;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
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

	/** The starred mobs near you, looked up once a tick (their boxes still follow them every frame). */
	private static List<Entity> starred = List.of();
	private static ClientLevel foundIn;
	private static int foundAt;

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
		if (foundIn != mc.level || foundAt != mc.player.tickCount) {
			starred = find(mc);
			foundIn = mc.level;
			foundAt = mc.player.tickCount;
		}
		for (Entity body : starred) {
			if (!body.isRemoved() && inRoom(here, body.getBlockX(), body.getBlockZ())) {
				Waypoints.outline(Waypoints.lerpedBox(body), SkyToolsConfig.get().look.starredMobs, cfg.starredMobsThroughWalls);
			}
		}
	}

	private static List<Entity> find(Minecraft mc) {
		List<Entity> out = new ArrayList<>();
		AABB area = mc.player.getBoundingBox().inflate(48, 24, 48);
		List<ArmorStand> tags = mc.level.getEntitiesOfClass(ArmorStand.class, area,
				a -> a.hasCustomName() && isStarredTag(Text.strip(a.getCustomName())));
		for (ArmorStand tag : tags) {
			Entity body = NameTags.under(mc, tag);
			if (body != null) out.add(body);
		}
		return out;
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
}
