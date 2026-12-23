package com.sbrat.debugger.mixin;

import com.sbrat.debugger.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records the sounds the server plays. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class SoundRecordMixin {
	@Inject(method = "handleSoundEvent", at = @At("HEAD"))
	private void sbrdebugger$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		try {
			Recorder.sound(packet.getSound().value(), packet.getPitch(), packet.getVolume());
		} catch (RuntimeException ignored) {
			// an exception here would disconnect you; losing one sound doesn't matter
		}
	}

	@Inject(method = "handleSoundEntityEvent", at = @At("HEAD"))
	private void sbrdebugger$entitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return;
		try {
			Recorder.sound(packet.getSound().value(), packet.getPitch(), packet.getVolume());
		} catch (RuntimeException ignored) {
			// same as above
		}
	}
}
