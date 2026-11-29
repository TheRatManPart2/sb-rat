package com.sbrat.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws SB-Rat's screen overlays just before the screen's tooltips, so tooltips stay on top. */
@Mixin(Screen.class)
public abstract class ScreenOverlayMixin {
	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
	private void sbrat$overlays(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		com.sbrat.core.ScreenOverlays.draw((Screen) (Object) this, g, mouseX, mouseY, delta);
	}
}
