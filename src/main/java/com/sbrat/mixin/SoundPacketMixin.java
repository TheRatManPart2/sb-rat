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

/** Lets the 9f™ Network Relay, Dance Room and Moonglade Beacon helpers hear the pitch of the sounds the server plays. Read-only. */
@Mixin(ClientPacketListener.class)
public abstract class SoundPacketMixin {
	@Inject(method = "handleSoundEvent", at = @At("HEAD"))
	private void sbrat$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return; // the handler runs again on the game thread
		sbrat$hear(packet.getPitch());
		sbrat$named(packet.getSound(), packet.getPitch(), packet.getVolume());
	}

	@Inject(method = "handleSoundEntityEvent", at = @At("HEAD"))
	private void sbrat$entitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (!Minecraft.getInstance().isSameThread()) return;
		sbrat$hear(packet.getPitch());
		sbrat$named(packet.getSound(), packet.getPitch(), packet.getVolume());
	}

	/** The Mirrorverse Dance Room and the Moonglade Beacon helper listen for sounds by name. */
	@org.spongepowered.asm.mixin.Unique
	private static void sbrat$named(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound, float pitch, float volume) {
		try {
			com.sbrat.feature.rift.Mirrorverse.onSound(sound.value().location().getPath(), pitch, volume);
		} catch (RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.error("Dance Room sound helper failed", e);
		}
		try {
			com.sbrat.feature.solver.BeaconTuner.onSound(sound.value().location().getPath(), pitch);
		} catch (RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.error("Moonglade Beacon sound helper failed", e);
		}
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
