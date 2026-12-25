package com.sbrat.mixin;

import com.sbrat.util.ServerTicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hypixel pings once per server tick, which is how timers know how far the server really is. Read-only. */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class PingPacketMixin {
	@Inject(method = "handlePing", at = @At("RETURN"))
	private void sbrat$serverTick(ClientboundPingPacket packet, CallbackInfo ci) {
		if (Minecraft.getInstance().isSameThread()) ServerTicks.onPing(packet.getId());
	}
}
