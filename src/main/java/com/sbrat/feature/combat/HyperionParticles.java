package com.sbrat.feature.combat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

import java.util.Set;

/**
 * Hides the big explosion clouds of a Hyperion's Wither Impact (and the Implosion scroll alone), yours and other
 * players'. The server only says "explosion particles here", so an explosion counts as a Hyperion's when someone
 * holding a wither blade is right by it. Every other explosion still shows.
 */
public final class HyperionParticles {
	private static final Set<String> BLADES = Set.of("HYPERION", "ASTRAEA", "SCYLLA", "VALKYRIE", "NECRON_BLADE");
	/** The blast is at the player, but others are still sliding to where they teleported (10 blocks) when it arrives. */
	private static final double RANGE = 12;
	/** How long your own blast counts after you right-clicked, for when you swap to another item right away. */
	private static final long CAST_MS = 1000;

	private static long lastCast;

	private HyperionParticles() {}

	public static void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (player == Minecraft.getInstance().player && isBlade(SkyblockItems.skyblockId(player.getItemInHand(hand)))) {
				lastCast = System.currentTimeMillis();
			}
			return InteractionResult.PASS;
		});
	}

	/** Whether this SkyBlock item can cast Implosion. Public for the self-test. */
	public static boolean isBlade(String id) {
		return BLADES.contains(id);
	}

	/** Whether a player this far (squared) from an explosion caused it. Public for the self-test. */
	public static boolean causedBy(double distanceSqr, String heldId, long msSinceCast) {
		return distanceSqr <= RANGE * RANGE && (isBlade(heldId) || msSinceCast >= 0 && msSinceCast < CAST_MS);
	}

	/** Should the explosion particles at this spot stay hidden? Called on the game thread from the particle packet. */
	public static boolean hides(double x, double y, double z) {
		Minecraft mc = Minecraft.getInstance();
		if (!SkyToolsConfig.get().misc.hideHyperionParticles || !SkyblockState.inSkyblock() || mc.level == null) return false;
		long sinceCast = System.currentTimeMillis() - lastCast;
		for (Player p : mc.level.players()) {
			if (causedBy(p.distanceToSqr(x, y, z), SkyblockItems.skyblockId(p.getMainHandItem()), p == mc.player ? sinceCast : -1)) return true;
		}
		return false;
	}
}
