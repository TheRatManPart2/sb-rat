package com.sbrat.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the potion effects list next to inventories on SkyBlock (Settings › Items › Hide potion effects). */
@Mixin(EffectsInInventory.class)
public abstract class InventoryEffectsMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void sbrat$hideEffects(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
		if (hide()) ci.cancel();
	}

	@Inject(method = "canSeeEffects", at = @At("HEAD"), cancellable = true)
	private void sbrat$noEffects(CallbackInfoReturnable<Boolean> cir) {
		if (hide()) cir.setReturnValue(false);
	}

	private static boolean hide() {
		return com.sbrat.config.SkyToolsConfig.get().items.hideInventoryEffects && com.sbrat.util.SkyblockState.inSkyblock();
	}
}
