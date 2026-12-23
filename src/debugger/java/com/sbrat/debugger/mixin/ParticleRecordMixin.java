package com.sbrat.debugger.mixin;

import com.sbrat.compat.Compat;
import com.sbrat.debugger.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records the particles the server sends. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class ParticleRecordMixin {
	@Inject(method = "handleParticleEvent", at = @At("HEAD"))
	private void sbrdebugger$particle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		try {
			Recorder.particle(Compat.particle(packet));
		} catch (RuntimeException ignored) {
			// an exception here would disconnect you; losing one particle doesn't matter
		}
	}
}
