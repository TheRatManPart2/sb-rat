package com.sbrat.mixin;

import com.sbrat.core.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the box of a tooltip in SB-Rat's look (Settings › General › Tile tooltips) with smooth corners. */
@Mixin(TooltipRenderUtil.class)
public abstract class TooltipBoxMixin {
	@Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true)
	private static void sbrat$box(GuiGraphicsExtractor g, int x, int y, int w, int h, Identifier style, CallbackInfo ci) {
		try {
			if (Ui.tooltip(g, x, y, w, h, style)) ci.cancel();
		} catch (Throwable t) {
			// Minecraft's own box then
		}
	}
}
