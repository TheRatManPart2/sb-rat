package com.sbrat.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.function.Predicate;

/**
 * Finds the mob a name tag belongs to. Hypixel names mobs with an invisible armor stand floating over them, so
 * highlights look for the tag first and then for the mob under it.
 */
public final class NameTags {
	/** How far under its tag a mob's position usually is, in blocks. */
	private static final double DROP = 1.5;
	/** The furthest a mob may be from that spot. */
	private static final double MAX_DISTANCE = 3;

	private NameTags() {}

	/** A living mob that isn't you or another name tag. */
	private static boolean isMob(Minecraft mc, Entity e) {
		return e instanceof LivingEntity && !(e instanceof ArmorStand) && e != mc.player && e.isAlive();
	}

	/** The mob right below a tag: the closest one sideways, within a block to the side and 3.5 blocks down. */
	public static Entity under(Minecraft mc, ArmorStand tag) {
		AABB below = new AABB(tag.getX() - 0.9, tag.getY() - 3.5, tag.getZ() - 0.9,
				tag.getX() + 0.9, tag.getY() + 0.4, tag.getZ() + 0.9);
		Entity best = null;
		double bestD = Double.MAX_VALUE;
		for (Entity e : mc.level.getEntities(tag, below, e -> isMob(mc, e))) {
			double dx = e.getX() - tag.getX(), dz = e.getZ() - tag.getZ();
			double d = dx * dx + dz * dz;
			if (d < bestD) {
				bestD = d;
				best = e;
			}
		}
		return best;
	}

	/**
	 * The mob closest to where a tag's owner should be (a little below the tag), looking {@code side} blocks around
	 * the tag and {@code height} blocks up and down. For tags that don't sit straight above the mob.
	 */
	public static Entity near(Minecraft mc, ArmorStand tag, double side, double height) {
		return closest(mc, tag, tag.getBoundingBox().inflate(side, height, side), DROP, MAX_DISTANCE, e -> isMob(mc, e));
	}

	/** The entity in {@code box} closest to the point {@code drop} blocks under the tag, or null. */
	public static Entity closest(Minecraft mc, ArmorStand tag, AABB box, double drop, double maxDistance, Predicate<Entity> which) {
		Entity best = null;
		double bestD = maxDistance * maxDistance;
		for (Entity e : mc.level.getEntities(tag, box, which)) {
			double d = e.distanceToSqr(tag.getX(), tag.getY() - drop, tag.getZ());
			if (d < bestD) {
				bestD = d;
				best = e;
			}
		}
		return best;
	}
}
