package com.sbrat.mixin;

import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Background mode: alt-tabbing out doesn't open the pause menu. Only the pause that happens while the window
 * isn't focused is skipped; Esc (which needs the window focused) still pauses as usual.
 */
@Mixin(Minecraft.class)
public abstract class BackgroundModeMixin {
	@Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
	private void sbrat$backgroundMode(boolean pauseOnly, CallbackInfo ci) {
		try {
			if (SkyToolsConfig.get().misc.backgroundMode && !((Minecraft) (Object) this).isWindowActive()) ci.cancel();
		} catch (RuntimeException e) {
			// never let a config hiccup break pausing
		}
	}
}
