package com.sbrat.mixin;

import com.sbrat.feature.item.DropProtection;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Q on a valuable item in your hand does nothing unless you hold Alt. */
@Mixin(LocalPlayer.class)
public abstract class DropProtectionMixin {
	@Inject(method = "drop", at = @At("HEAD"), cancellable = true)
	private void sbrat$protectDrop(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
		if (DropProtection.blocks(((LocalPlayer) (Object) this).getMainHandItem())) cir.setReturnValue(false);
	}
}
