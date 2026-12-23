package com.sbrat.debugger.mixin;

import com.sbrat.debugger.Recorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records the titles the server shows in the middle of the screen. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class TitleRecordMixin {
	@Inject(method = "setTitleText", at = @At("HEAD"))
	private void sbrdebugger$title(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		try {
			Recorder.title("title", packet.text());
		} catch (RuntimeException ignored) {
			// an exception here would disconnect you; losing one title doesn't matter
		}
	}

	@Inject(method = "setSubtitleText", at = @At("HEAD"))
	private void sbrdebugger$subtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return;
		try {
			Recorder.title("subtitle", packet.text());
		} catch (RuntimeException ignored) {
			// same as above
		}
	}
}
