package com.sbrat.mixin;

import net.minecraft.client.renderer.fog.environment.BlindnessFogEnvironment;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Trapper: hides the blindness fog on the Farming Islands. Only the look changes; the effect itself (and
 * everything the game does because of it, like no sprinting) stays.
 */
@Mixin(MobEffectFogEnvironment.class)
public abstract class BlindnessFogMixin {
	@Inject(method = "isApplicable", at = @At("RETURN"), cancellable = true)
	private void sbrat$noTrapperBlindness(FogType type, Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && (Object) this instanceof BlindnessFogEnvironment && com.sbrat.feature.farming.Trapper.hideBlindness()) {
			cir.setReturnValue(false);
		}
	}
}
