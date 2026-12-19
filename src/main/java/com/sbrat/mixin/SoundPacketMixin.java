package com.sbrat.mixin;

import com.sbrat.feature.solver.NetworkRelay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the 9f™ Network Relay solver hear the pitch of the sounds the server plays. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class SoundPacketMixin {
	@Inject(method = "handleSoundEvent", at = @At("HEAD"))
	private void sbrat$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		sbrat$hear(packet.getPitch());
	}

	@Inject(method = "handleSoundEntityEvent", at = @At("HEAD"))
	private void sbrat$entitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return;
		sbrat$hear(packet.getPitch());
	}

	/** Inside packet handling an exception would disconnect you, so a solver bug is only logged. */
	@org.spongepowered.asm.mixin.Unique
	private static void sbrat$hear(float pitch) {
		try {
			NetworkRelay.onSound(pitch);
		} catch (RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.error("Network Relay sound helper failed", e);
		}
	}
}
