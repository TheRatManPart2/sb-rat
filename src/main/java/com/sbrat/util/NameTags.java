package com.sbrat.util;

import com.google.common.collect.MapMaker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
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

	/** A name tag in the world and its plain text. */
	public record Tag(ArmorStand stand, Component name, String text) {}

	private static List<Tag> tags = List.of();
	private static final Map<ArmorStand, Tag> known = new IdentityHashMap<>();
	private static ClientLevel level;
	private static int readAt = -1;

	private NameTags() {}

	/**
	 * Every name tag that touches {@code box}. The world is only searched once a tick, however many features ask, and a
	 * tag's text is only read again when it changes.
	 */
	public static List<Tag> in(Minecraft mc, AABB box) {
		if (mc.level != level || readAt != ClientTicks.now()) read(mc);
		List<Tag> out = new ArrayList<>();
		for (Tag t : tags) if (!t.stand.isRemoved() && t.stand.getBoundingBox().intersects(box)) out.add(t);
		return out;
	}

	/** Every name tag in the world. */
	public static List<Tag> all(Minecraft mc) {
		if (mc.level != level || readAt != ClientTicks.now()) read(mc);
		return tags;
	}

	private static void read(Minecraft mc) {
		if (level != mc.level) known.clear();
		level = mc.level;
		readAt = ClientTicks.now();
		List<Tag> now = new ArrayList<>(tags.size() + 8);
		if (level != null) {
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof ArmorStand stand)) continue;
				Component name = stand.getCustomName();
				if (name == null) continue;
				Tag t = known.get(stand);
				if (t == null || t.name != name) known.put(stand, t = new Tag(stand, name, Text.strip(name)));
				now.add(t);
			}
		}
		tags = now;
		if (known.size() > now.size() * 2 + 64) { // mostly tags that are gone
			known.clear();
			for (Tag t : now) known.put(t.stand, t);
		}
	}

	/** What a feature reads from a tag's text, only worked out when the text changes. */
	public static final class Reader<T> {
		private final Map<String, Optional<T>> known = new MapMaker().weakKeys().makeMap();
		private final Function<String, T> read;

		/** @param read gives null for a tag that isn't interesting */
		public Reader(Function<String, T> read) {
			this.read = read;
		}

		public T of(Tag tag) {
			return known.computeIfAbsent(tag.text, text -> Optional.ofNullable(read.apply(text))).orElse(null);
		}
	}

	/** Lets go of the last world's tags. */
	public static void forget() {
		tags = List.of();
		known.clear();
		level = null;
		readAt = -1;
	}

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
