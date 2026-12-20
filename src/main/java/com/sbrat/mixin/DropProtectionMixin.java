package com.sbrat.mixin;

import com.sbrat.compat.OnlyOnMinecraft;
import com.sbrat.feature.item.DropProtection;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Q on a valuable item in your hand does nothing unless you hold Alt. This is the 26.2 version;
 * {@link DropProtectionGameModeMixin} does it on 26.3, where dropping goes through the game mode.
 */
@OnlyOnMinecraft("<26.3-alpha")
@Mixin(LocalPlayer.class)
public abstract class DropProtectionMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true)
	private void sbrat$protectDrop(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
		if (DropProtection.blocks(((LocalPlayer) (Object) this).getMainHandItem())) cir.setReturnValue(false);
	}
}
