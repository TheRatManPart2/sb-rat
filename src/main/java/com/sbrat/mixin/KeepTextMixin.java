package com.sbrat.mixin;

import com.sbrat.core.RichText;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link RichText} which laid-out text its lines turned into, so it can use that again next frame. */
@Mixin(GuiRenderState.class)
public abstract class KeepTextMixin {
	@Inject(method = "addText", at = @At("HEAD"))
	private void sbrat$keep(GuiTextRenderState text, CallbackInfo ci) {
		RichText.added(text);
	}
}
