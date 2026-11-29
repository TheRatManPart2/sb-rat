package com.sbrat.mixin;

import com.sbrat.core.Glow;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes huntable creatures and highlighted mobs glow (the vanilla outline effect, seen through walls). Client-side only. */
@Mixin(Minecraft.class)
public abstract class HuntingGlowMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void sbrat$huntingGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (Glow.color(entity) != -1) cir.setReturnValue(true);
	}
}
