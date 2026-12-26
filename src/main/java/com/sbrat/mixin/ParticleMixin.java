package com.sbrat.mixin;

import com.sbrat.feature.events.Burrows;
import com.sbrat.compat.Compat;
import com.sbrat.feature.mining.WishingCompass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the Wishing Compass, Griffin burrow, Egglocator, pest locator, ender node and fishing helpers see the particles
 * the server sends, and hides a Hyperion's explosions if you turned that on.
 */
@Mixin(ClientPacketListener.class)
public abstract class ParticleMixin {
	@Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
	private void sbrat$particle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		// runs inside packet handling: an exception here would disconnect you, so a helper bug is only logged
		try {
			if (sbrat$onParticle(packet)) ci.cancel();
		} catch (RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.error("Particle helper failed", e);
		}
	}

	/** Tells the helpers about a particle. True if it should stay hidden. */
	@org.spongepowered.asm.mixin.Unique
	private static boolean sbrat$onParticle(ClientboundLevelParticlesPacket packet) {
		Compat.Particle p = Compat.particle(packet);
		ParticleType<?> type = p.type();
		WishingCompass.onParticle(type == ParticleTypes.HAPPY_VILLAGER, p.x(), p.y(), p.z());
		if (type == ParticleTypes.HAPPY_VILLAGER) com.sbrat.feature.events.HoppityEggs.onParticle(p.x(), p.y(), p.z(), p.count());
		if (type == ParticleTypes.ANGRY_VILLAGER) com.sbrat.feature.farming.PestLocator.onParticle(p.x(), p.y(), p.z(), p.count());
		int burrowKind = type == ParticleTypes.CRIT ? Burrows.MOB : type == ParticleTypes.ENCHANTED_HIT ? Burrows.START
				: type == ParticleTypes.ENCHANT ? Burrows.ENCHANT : type == ParticleTypes.DRIPPING_LAVA && p.count() == 2 ? Burrows.LAVA : -1;
		if (type == ParticleTypes.PORTAL || type == ParticleTypes.WITCH)
			com.sbrat.feature.misc.EnderNodes.onParticle(type == ParticleTypes.PORTAL, p.x(), p.y(), p.z());
		if (type == ParticleTypes.FISHING || type == ParticleTypes.SMOKE || type == ParticleTypes.FLAME) com.sbrat.feature.hud.FishingHelper.onParticle(p);
		if (burrowKind != -1) Burrows.onParticle(burrowKind, p.x(), p.y(), p.z());
		return (type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER)
				&& com.sbrat.feature.combat.HyperionParticles.hides(p.x(), p.y(), p.z());
	}
}
