package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/**
 * Chivalrous Carnival (Hub): Zombie Shootout zombies glow by how many points they're worth, with a timer over
 * each, and the lit lamp is boxed with its countdown; in Catch a Fish the yellow fish glow.
 */
public final class Carnival {
	/** Skin hash of the yellow fish in Catch a Fish. */
	public static final String YELLOW_FISH = "360f4f99c78adddeab276ebdf6ab9a0fcffabd49f0b543e1981ac7bd3d55b18a";
	public static final String SHOOTOUT_START = "[NPC] Carnival Cowboy: Good luck, pal!";

	private static long shootoutSince;
	private static BlockPos lamp;
	private static long lampAt;
	private static final Int2LongOpenHashMap seenAt = new Int2LongOpenHashMap();
	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();

	private Carnival() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			String p = plain.trim();
			if (p.equals(SHOOTOUT_START)) {
				shootoutSince = System.currentTimeMillis();
				seenAt.clear();
			} else if (p.equals("Zombie Shootout") && shootoutSince > 0 && System.currentTimeMillis() - shootoutSince > 5000) {
				shootoutSince = 0; // the end-of-game summary
				lamp = null;
			}
		});
	}

	static boolean inCarnival() {
		return SkyToolsConfig.get().misc.carnivalHelpers && SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("hub")
				&& SkyblockState.location().toLowerCase(Locale.ROOT).contains("carnival");
	}

	private static boolean inShootout() {
		return shootoutSince > 0 && System.currentTimeMillis() - shootoutSince < 120_000 && inCarnival();
	}

	/** Points, color and lifetime (ms) for a Shootout zombie wearing this armor piece, or null. Public for the self-test. */
	public static int[] zombieType(Item armor) {
		if (armor == Items.LEATHER_HELMET || armor == Items.LEATHER_CHESTPLATE) return new int[]{30, 0xA52A2A, 8000};
		if (armor == Items.IRON_HELMET || armor == Items.IRON_CHESTPLATE) return new int[]{50, 0xC0C0C0, 7000};
		if (armor == Items.GOLDEN_HELMET || armor == Items.GOLDEN_CHESTPLATE) return new int[]{80, 0xFFD700, 6000};
		if (armor == Items.DIAMOND_HELMET || armor == Items.DIAMOND_CHESTPLATE) return new int[]{120, 0x2CD6FA, 5000};
		return null;
	}

	private static int[] typeOf(Zombie z) {
		int[] t = zombieType(z.getItemBySlot(EquipmentSlot.HEAD).getItem());
		return t != null ? t : zombieType(z.getItemBySlot(EquipmentSlot.CHEST).getItem());
	}

	/** A lamp lighting up (or going out) in Zombie Shootout. Called on the game thread. */
	public static void onBlockUpdate(BlockPos pos, BlockState state) {
		if (shootoutSince == 0 || !state.is(Blocks.REDSTONE_LAMP) || !inShootout()) return;
		boolean lit = state.getValue(BlockStateProperties.LIT);
		if (lit) {
			lamp = pos.immutable();
			lampAt = System.currentTimeMillis();
		} else if (pos.equals(lamp)) {
			lamp = null;
		}
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.tickCount % 2 != 0) return;
		if (!inCarnival()) {
			if (!glow.isEmpty()) glow = new Int2IntOpenHashMap();
			return;
		}
		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		long now = System.currentTimeMillis();
		if (inShootout()) {
			for (Zombie z : mc.level.getEntitiesOfClass(Zombie.class, mc.player.getBoundingBox().inflate(50), Zombie::isAlive)) {
				int[] t = typeOf(z);
				if (t == null) continue;
				next.put(z.getId(), t[1]);
				seenAt.putIfAbsent(z.getId(), now);
			}
			seenAt.keySet().removeIf(id -> mc.level.getEntity(id) == null);
		}
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(32), s -> !s.hasCustomName())) {
			ItemStack head = s.getItemBySlot(EquipmentSlot.HEAD);
			if (head.is(Items.PLAYER_HEAD) && YELLOW_FISH.equals(SkyblockItems.headTexture(head))) next.put(s.getId(), 0xFFFF55);
		}
		glow = next;
	}

	public static int glowColor(Entity e) {
		Int2IntOpenHashMap g = glow;
		return g.isEmpty() ? -1 : g.getOrDefault(e.getId(), -1);
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || mc.level == null || !inShootout()) return;
		long now = System.currentTimeMillis();
		for (var e : seenAt.int2LongEntrySet()) {
			if (!(mc.level.getEntity(e.getIntKey()) instanceof Zombie z)) continue;
			int[] t = typeOf(z);
			if (t == null) continue;
			double left = Math.max(0, (t[2] - (now - e.getLongValue())) / 1000.0);
			Waypoints.text(mc, String.format(Locale.ROOT, "%.1fs", left), Waypoints.lerpedBox(z).getCenter().add(0, z.getBbHeight() / 2 + 0.6, 0),
					left > t[2] / 1500.0 ? 0x55FF55 : left > t[2] / 3000.0 ? 0xFFFF55 : 0xFF5555);
		}
		if (lamp != null) {
			double left = Math.max(0, (6000 - (now - lampAt)) / 1000.0);
			Waypoints.solid(new AABB(lamp), 0xFF5555, true);
			Waypoints.text(mc, String.format(Locale.ROOT, "Lamp %.1fs", left), Vec3.atCenterOf(lamp).add(0, 1, 0), 0xFF5555);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), Vec3.atCenterOf(lamp), 0xFF5555, 2f);
		}
	}
}
