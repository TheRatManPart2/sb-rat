package com.sbrat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sbrat.feature.tooltip.TooltipScroll;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.joml.Vector2i;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Scrollable tooltips. In Minecraft 26.2 a tooltip is placed at the absolute (x, y) returned by the
 * positioner, so we wrap that call and nudge the Y by the current scroll amount — the whole tooltip
 * then shifts, revealing the lines that ran off the screen. Wrapped so a failure can never crash
 * rendering: on any error it returns the original position (no scrolling).
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
	@WrapOperation(
			method = "tooltip",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;positionTooltip(IIIIII)Lorg/joml/Vector2ic;"))
	private Vector2ic sbrat$scrollTooltip(ClientTooltipPositioner positioner, int guiWidth, int guiHeight,
										  int mouseX, int mouseY, int width, int height, Operation<Vector2ic> original) {
		Vector2ic pos = original.call(positioner, guiWidth, guiHeight, mouseX, mouseY, width, height);
		try {
			if (!TooltipScroll.enabled()) return pos;
			int offset = Math.round(TooltipScroll.computeOffset(height, guiHeight, width * 31 + height));
			return offset == 0 ? pos : new Vector2i(pos.x(), pos.y() + offset);
		} catch (Throwable t) {
			return pos;
		}
	}
}
