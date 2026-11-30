package com.sbrat.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** On SkyBlock, draws SB-Rat's compact tab list instead of the vanilla one (Settings › HUD › Compact tab list). */
@Mixin(PlayerTabOverlay.class)
public abstract class CompactTabMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void sbrat$compactTab(GuiGraphicsExtractor g, int screenWidth, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
		if (com.sbrat.feature.hud.CompactTab.draw((PlayerTabOverlay) (Object) this, g, screenWidth)) ci.cancel();
	}
}
