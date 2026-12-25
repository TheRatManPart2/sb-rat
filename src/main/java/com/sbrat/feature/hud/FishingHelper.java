package com.sbrat.feature.hud;

import com.sbrat.compat.Compat;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.fishing.FishTrail;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * Bobber timer, a "?" over your bobber while a fish swims to it and a "!" when it's time to reel in (water and
 * lava), and a title + sound when Hypixel's "!!!" bite marker appears.
 * You still reel in yourself; nothing is automated.
 */
public final class FishingHelper extends HudWidget {
	private static int hookId = -1;
	private static long castAt;
	/** Keeps the "!" up a little after its last sign, so it doesn't flicker. */
	private static final long BITE_SHOW_MS = 600;
	private static final FishTrail trail = new FishTrail();
	private static FishTrail.State shown = FishTrail.State.NONE;
	private static long biteUntil, titleUntil;

	public FishingHelper() {
		super("fishing", "Fishing timer", 4, 156);
	}

	public static void init() {
		HudManager.add(new FishingHelper());
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		FishingHook hook = mc.player.fishing;
		if (hook == null) {
			hookId = -1;
			resetBite();
			return;
		}
		long now = System.currentTimeMillis();
		if (hook.getId() != hookId) {
			hookId = hook.getId();
			castAt = now;
			resetBite();
		}
		SkyToolsConfig config = SkyToolsConfig.get();
		boolean marks = config.fishing.fishMarks;
		if ((!marks && !config.hud.biteAlert && !config.fishing.noBiteAlert) || !SkyblockState.inSkyblock()) {
			resetBite();
			return;
		}

		boolean marker = hypixelBiteMarker(mc, hook);
		FishTrail.State state = marks ? trail.state(now) : FishTrail.State.NONE;
		if (marker || state == FishTrail.State.BITING) biteUntil = now + BITE_SHOW_MS;
		if (now < biteUntil) state = FishTrail.State.BITING;

		boolean dinged = false;
		if (marks && state != shown && config.fishing.fishMarkSounds) {
			if (state == FishTrail.State.BITING) {
				Notify.ping();
				dinged = true;
			} else if (state == FishTrail.State.COMING) {
				Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 1.0f);
			}
		}
		boolean alreadyDinged = marks && config.fishing.fishMarkSounds && shown == FishTrail.State.BITING;
		shown = state;

		if (marker) {
			if (config.hud.biteAlert && now >= titleUntil) {
				Notify.title(Component.literal("!!!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), null, 15);
				if (!dinged && !alreadyDinged) Notify.ping();
			}
			titleUntil = now + BITE_SHOW_MS;
		}
	}

	/** A fish is biting right now. */
	public static boolean biting() {
		return shown == FishTrail.State.BITING;
	}

	/** A fish is swimming to your bobber (only known with the fish marks on). */
	public static boolean fishComing() {
		return shown == FishTrail.State.COMING;
	}

	private static void resetBite() {
		trail.reset();
		shown = FishTrail.State.NONE;
		biteUntil = 0;
		titleUntil = 0;
	}

	private static boolean hypixelBiteMarker(Minecraft mc, FishingHook hook) {
		AABB area = hook.getBoundingBox().inflate(1.5, 3, 1.5);
		for (Entity e : mc.level.getEntities((Entity) null, area, en -> en instanceof ArmorStand && en.hasCustomName())) {
			if (Text.strip(e.getCustomName()).trim().equals("!!!")) return true;
		}
		return false;
	}

	/** A wake (water), smoke or flame (lava) particle from the server (game thread, from ParticleMixin). */
	public static void onParticle(Compat.Particle p) {
		if (!SkyToolsConfig.get().fishing.fishMarks || !SkyblockState.inSkyblock()) return;
		Minecraft mc = Minecraft.getInstance();
		FishingHook hook = mc.player == null ? null : mc.player.fishing;
		if (hook == null || hook.getId() != hookId) return;
		// a fish's trail is sent as single particles with a direction, which always rises by 0.01
		if (p.count() != 0 || Math.abs(p.dy() - 0.01) > 0.001 || Math.abs(p.y() - hook.getY()) > 2) return;
		trail.add(p.x() - hook.getX(), p.z() - hook.getZ(), p.dx(), p.dz(), System.currentTimeMillis());
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (shown == FishTrail.State.NONE || !SkyToolsConfig.get().fishing.fishMarks) return;
		FishingHook hook = mc.player.fishing;
		if (hook == null || hook.getId() != hookId) return;
		AABB box = Waypoints.lerpedBox(hook);
		Vec3 at = new Vec3(box.getCenter().x, box.maxY, box.getCenter().z);
		boolean biting = shown == FishTrail.State.BITING;
		Waypoints.mark(mc, biting ? "!" : "?", at, biting ? 0xFF5555 : 0xFFFF55);
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.fishingTimer;
	}

	@Override
	public List<Component> lines() {
		if (hookId < 0) return List.of();
		double seconds = (System.currentTimeMillis() - castAt) / 1000.0;
		ChatFormatting color = seconds >= 20 ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
		return List.of(Component.literal(String.format(Locale.ROOT, "Bobber: %.1fs", seconds)).withStyle(color));
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(Component.literal("Bobber: 12.3s").withStyle(ChatFormatting.YELLOW));
	}
}
