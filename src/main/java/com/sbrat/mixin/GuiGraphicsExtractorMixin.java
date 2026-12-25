package com.sbrat.mixin;

import com.sbrat.core.Ui;
import com.sbrat.feature.tooltip.TooltipScroll;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * Scrollable tooltips. Instead of moving the whole tooltip (which just slides it off the screen edge),
 * this feeds the tooltip only the window of lines that fit on screen, so the box stays put and the text
 * scrolls inside it. Scrolling the wheel over a too-tall tooltip slides the window.
 *
 * Wrapped so a failure can never crash rendering — on any error the full, unmodified list is used.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
	@ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
	private List<ClientTooltipComponent> sbrat$windowTooltip(List<ClientTooltipComponent> components) {
		try {
			if (!TooltipScroll.enabled() || components.size() < 2) return components;
			int screenHeight = ((GuiGraphicsExtractor) (Object) this).guiHeight();
			return TooltipScroll.window(components, Minecraft.getInstance().font, screenHeight);
		} catch (Throwable t) {
			return components;
		}
	}

	/** Tooltips in SB-Rat's letters, along with its box. */
	@ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
	private Font sbrat$tooltipFont(Font font) {
		try {
			return Ui.tooltipFont(font);
		} catch (Throwable t) {
			return font;
		}
	}

	/** SB-Rat's box is bigger than Minecraft's: keep all of it on screen (chat sits right at the bottom edge). */
	@ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
	private ClientTooltipPositioner sbrat$tooltipPlace(ClientTooltipPositioner positioner) {
		try {
			return Ui.tooltipPlace(positioner);
		} catch (Throwable t) {
			return positioner;
		}
	}

	/** Tooltips without a look of their own get SB-Rat's (Settings › General › Tile tooltips). */
	@ModifyVariable(method = "tooltip", at = @At("HEAD"), argsOnly = true)
	private Identifier sbrat$tooltipLook(Identifier style) {
		try {
			return style != null ? style : Ui.tooltipStyle();
		} catch (Throwable t) {
			return style;
		}
	}
}
