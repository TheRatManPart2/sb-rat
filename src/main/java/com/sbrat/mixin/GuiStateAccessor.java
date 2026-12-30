package com.sbrat.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where everything drawn on screen this frame is collected, so lines that didn't change can be put in again as they are. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiStateAccessor {
	@Accessor("guiRenderState")
	GuiRenderState sbrat$state();
}
