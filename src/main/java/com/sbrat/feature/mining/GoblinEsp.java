package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.Locale;

/**
 * Goblin ESP: outlines every goblin in the Dwarven Mines and Crystal Hollows through walls. Hypixel names
 * mobs with an armor stand tag over them ("[Lv25] Goblin 2,000❤"), so we find goblin tags and outline the
 * mob standing under each one. Golden and Diamond Goblins get their own colors.
 */
public final class GoblinEsp {
	public static final int GOLDEN = 0xFFD700;
	public static final int DIAMOND = 0x55FFFF;

	private GoblinEsp() {}

	/**
	 * The outline color for a mob name tag: Golden / Diamond Goblin colors, {@code normal} for any other goblin
	 * (Goblin, Weakling, Knifethrower, Fireslinger…), or -1 if the tag isn't a living goblin. Public for the self-test.
	 */
	public static int colorFor(String plainName, int normal) {
		if (!plainName.contains("❤") || plainName.contains(" 0❤")) return -1;
		String n = plainName.toLowerCase(Locale.ROOT);
		if (n.contains("golden goblin")) return GOLDEN;
		if (n.contains("diamond goblin")) return DIAMOND;
		if (n.contains("goblin") || n.contains("weakling") || n.contains("knifethrower") || n.contains("fireslinger")) return normal;
		return -1;
	}

	private static boolean inMines() {
		String mode = Locraw.mode();
		return mode.equalsIgnoreCase("mining_3") || mode.equalsIgnoreCase("crystal_hollows");
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		SkyToolsConfig cfg = SkyToolsConfig.get();
		if (!cfg.mining.goblinEsp || mc.level == null || mc.player == null || !SkyblockState.inSkyblock() || !inMines()) return;
		AABB area = mc.player.getBoundingBox().inflate(cfg.misc.espRange(), 32, cfg.misc.espRange());
		for (ArmorStand tag : mc.level.getEntitiesOfClass(ArmorStand.class, area, ArmorStand::hasCustomName)) {
			int color = colorFor(Text.strip(tag.getCustomName()), cfg.look.goblins);
			if (color == -1) continue;
			LivingEntity body = mobUnder(mc, tag);
			if (body != null) Waypoints.outline(Waypoints.lerpedBox(body), color, true);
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
