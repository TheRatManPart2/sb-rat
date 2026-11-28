package com.sbrat.mixin;

import com.sbrat.feature.tooltip.TooltipScroll;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Lets you scroll a tooltip that's taller than the screen (SkyOcean / Scrollable Tooltips style).
 * It translates the tooltip's pose by the current scroll amount around the one method that draws
 * the whole tooltip, so background and text move together. Everything is wrapped so a failure here
 * can never crash rendering — worst case the tooltip just doesn't scroll.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
	@Unique
	private boolean sbrat$pushedTooltip;

	@Inject(method = "tooltip", at = @At("HEAD"))
	private void sbrat$tooltipScrollBegin(Font font, List<ClientTooltipComponent> components, int x, int y,
										  ClientTooltipPositioner positioner, Identifier background, CallbackInfo ci) {
		sbrat$pushedTooltip = false;
		try {
			if (!TooltipScroll.enabled() || components.isEmpty()) return;
			GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
			int total = 0;
			for (ClientTooltipComponent c : components) total += c.getHeight(font);
			float offset = TooltipScroll.computeOffset(total, self.guiHeight(), components.size() * 31 + total);
			if (offset != 0f) {
				self.pose().pushMatrix();
				self.pose().translate(0f, offset);
				sbrat$pushedTooltip = true;
			}
		} catch (Throwable t) {
			sbrat$pushedTooltip = false;
		}
	}

	@Inject(method = "tooltip", at = @At("RETURN"))
	private void sbrat$tooltipScrollEnd(Font font, List<ClientTooltipComponent> components, int x, int y,
										ClientTooltipPositioner positioner, Identifier background, CallbackInfo ci) {
		if (!sbrat$pushedTooltip) return;
		sbrat$pushedTooltip = false;
		try {
			((GuiGraphicsExtractor) (Object) this).pose().popMatrix();
		} catch (Throwable ignored) {
			// pose stack already balanced elsewhere; nothing to do
		}
	}
}
