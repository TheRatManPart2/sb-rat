package com.sbrat.mixin;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the floating damage numbers (name tags that are only numbers and symbols). */
@Mixin(ArmorStandRenderer.class)
public abstract class DamageSplashMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/decoration/ArmorStand;D)Z", at = @At("HEAD"), cancellable = true)
	private void sbrat$hideDamage(ArmorStand stand, double distance, CallbackInfoReturnable<Boolean> cir) {
		if (SkyToolsConfig.get().misc.hideDamageSplash && SkyblockState.inSkyblock() && stand.hasCustomName()
				&& com.sbrat.feature.combat.MobHighlights.isDamageSplash(stand.getCustomName().getString())) {
			cir.setReturnValue(false);
		}
	}
}
