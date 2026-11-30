package com.sbrat.mixin;

import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Font picker: the default font is looked up (and cached) as the font you chose (Settings › General › Font). */
@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
public abstract class FontMixin {
	@ModifyVariable(method = "glyphs", at = @At("HEAD"), argsOnly = true)
	private FontDescription sbrat$font(FontDescription asked) {
		return com.sbrat.core.Fonts.map(asked);
	}
}
