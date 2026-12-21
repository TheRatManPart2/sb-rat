package com.sbrat.feature.farming;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.ParticlePath;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Garden pest locator: left-click with a vacuum (not sneaking) and it draws a curved trail of angry-villager
 * particles toward the nearest pest. SB-Rat follows the curve to its end (see {@link ParticlePath}) and marks
 * where the pest should be, with a beam and a line. The mark goes once you get there or after 20 seconds.
 */
public final class PestLocator {
	private static final long CAPTURE_MS = 5000, SHOW_MS = 20_000;

	private static final ParticlePath trail = new ParticlePath(3);
	private static long usedAt;
	private static Vec3 guess;
	private static boolean attackWasDown;

	private PestLocator() {}

	static boolean on() {
		return SkyToolsConfig.get().farming.pestLocator && Garden.inGarden();
	}

	/** A vacuum's SkyBlock id (SKYMART_VACUUM, INFINI_VACUUM_HOOVERIUS...). Public for the self-test. */
	public static boolean isVacuum(String id) {
		return id.contains("VACUUM");
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || !on()) {
			guess = null;
			usedAt = 0;
			attackWasDown = false;
			return;
		}
		boolean down = mc.options.keyAttack.isDown();
		if (down && !attackWasDown && mc.gui.screen() == null && !mc.player.isShiftKeyDown()
				&& isVacuum(SkyblockItems.skyblockId(mc.player.getMainHandItem()))) {
			trail.reset();
			guess = null;
			usedAt = System.currentTimeMillis();
		}
		attackWasDown = down;
		if (guess != null && (System.currentTimeMillis() - usedAt > SHOW_MS
				|| System.currentTimeMillis() - usedAt > 1000 && horizontal(mc.player.position(), guess) < 6)) {
			guess = null;
		}
	}

	private static double horizontal(Vec3 a, Vec3 b) {
		double dx = a.x - b.x, dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	/** An angry-villager particle from the server. Called on the game thread. */
	public static void onParticle(double x, double y, double z, int count) {
		if (count != 1 || usedAt == 0 || System.currentTimeMillis() - usedAt > CAPTURE_MS || !on()) return;
		Minecraft mc = Minecraft.getInstance();
		// the trail starts at you: ignore stray particles far away before it has begun
		if (trail.isEmpty() && (mc.player == null || mc.player.position().distanceTo(new Vec3(x, y, z)) > 5)) return;
		if (!trail.add(x, y, z)) return;
		double[] g = trail.guess();
		if (g != null) guess = new Vec3(g[0], g[1], g[2]);
	}

	public static void render(Minecraft mc) {
		if (guess == null || mc.player == null || !on()) return;
		Waypoints.solid(new AABB(guess.subtract(0.5, 0.5, 0.5), guess.add(0.5, 0.5, 0.5)), 0xFF5555, true);
		Waypoints.beam(net.minecraft.core.BlockPos.containing(guess), 0xFF5555);
		Waypoints.text(mc, "Pest guess", guess.add(0, 1.2, 0), 0xFF5555);
		Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)), guess, 0xFF5555, 2f);
	}
}
