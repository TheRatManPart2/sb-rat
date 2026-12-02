package com.sbrat.mixin;

import com.sbrat.feature.item.DropProtection;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Q on a valuable item in your hand does nothing unless you hold Alt. (26.3 drops through the game mode instead
 * of LocalPlayer.drop; src/mc26.2 has the 26.2 version.)
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class DropProtectionMixin {
	@Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
	private void sbrat$protectDrop(LocalPlayer player, boolean fullStack, CallbackInfo ci) {
		if (DropProtection.blocks(player.getMainHandItem())) ci.cancel();
	}
}
