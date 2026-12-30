package com.sbrat.mixin;

import com.sbrat.core.RichText;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reloading resource packs or changing a font option throws the old letters away, so text laid out with them must go too. */
@Mixin(FontManager.class)
public abstract class FontReloadMixin {
	@Inject(method = {"apply", "updateOptions"}, at = @At("HEAD"))
	private void sbrat$fontsChanged(CallbackInfo ci) {
		RichText.fontsChanged();
	}
}
