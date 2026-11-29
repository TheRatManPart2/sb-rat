package com.sbrat.mixin;

import com.sbrat.feature.hunting.Hunting;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The glow color of a huntable creature (each kind has its own). */
@Mixin(Entity.class)
public abstract class HuntingGlowColorMixin {
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void sbrat$huntingGlowColor(CallbackInfoReturnable<Integer> cir) {
		int color = Hunting.glowColor((Entity) (Object) this);
		if (color != -1) cir.setReturnValue(color);
	}
}
