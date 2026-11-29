package com.sbrat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zoom: scrolling while zoomed changes the zoom, and the mouse slows down while zoomed. */
@Mixin(MouseHandler.class)
public abstract class ZoomMouseMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void sbrat$zoomScroll(long window, double x, double y, CallbackInfo ci) {
		if (com.sbrat.feature.misc.Zoom.scroll(y)) ci.cancel();
	}

	@ModifyExpressionValue(method = "turnPlayer", at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D", ordinal = 0))
	private double sbrat$zoomSensitivity(double sensitivity) {
		return com.sbrat.feature.misc.Zoom.sensitivity(sensitivity);
	}
}
