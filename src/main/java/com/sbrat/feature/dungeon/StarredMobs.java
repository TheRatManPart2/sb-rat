package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Outlines starred dungeon mobs, through walls unless that's turned off. Hypixel marks them with a "✯" in the name tag floating over the mob
 * (an armor stand), so we find those tags and outline the mob standing under each one.
 */
public final class StarredMobs {

	private StarredMobs() {}

	/** True for a dungeon mob name tag that marks a starred mob. Public for the self-test. */
	public static boolean isStarredTag(String plainName) {
		return plainName.contains("✯") && !plainName.contains(" 0❤") && !plainName.endsWith(" 0");
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		SkyToolsConfig.Dungeons cfg = SkyToolsConfig.get().dungeons;
		if (!cfg.starredMobs || mc.level == null || mc.player == null || !SkyblockState.inDungeon()) return;
		AABB area = mc.player.getBoundingBox().inflate(48, 24, 48);
		List<ArmorStand> tags = mc.level.getEntitiesOfClass(ArmorStand.class, area,
				a -> a.hasCustomName() && isStarredTag(Text.strip(a.getCustomName())));
		for (ArmorStand tag : tags) {
			LivingEntity body = mobUnder(mc, tag);
			if (body != null) Waypoints.outline(Waypoints.lerpedBox(body), SkyToolsConfig.get().look.starredMobs, cfg.starredMobsThroughWalls);
		}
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
