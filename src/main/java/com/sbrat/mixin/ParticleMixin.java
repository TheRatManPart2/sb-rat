package com.sbrat.mixin;

import com.sbrat.feature.mining.WishingCompass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the Wishing Compass helper see the particle trail the server sends. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class ParticleMixin {
	@Inject(method = "handleParticleEvent", at = @At("HEAD"))
	private void sbrat$particle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		WishingCompass.onParticle(packet.getParticle().getType() == ParticleTypes.HAPPY_VILLAGER, packet.getX(), packet.getY(), packet.getZ());
	}
}
