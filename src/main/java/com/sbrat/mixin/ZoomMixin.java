package com.sbrat.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom: narrows the field of view while the zoom key is held. */
@Mixin(Camera.class)
public abstract class ZoomMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void sbrat$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(com.sbrat.feature.misc.Zoom.fov(cir.getReturnValueF()));
	}
}
