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
		NetworkRelay.onSound(packet.getPitch());
	}

	@Inject(method = "handleSoundEntityEvent", at = @At("HEAD"))
	private void sbrat$entitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return;
		NetworkRelay.onSound(packet.getPitch());
	}
}
