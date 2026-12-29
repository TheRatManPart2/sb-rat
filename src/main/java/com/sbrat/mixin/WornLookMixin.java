package com.sbrat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The game draws player heads differently from helmets, and tells them apart by the item itself. Most SkyBlock helmets
 * are heads, so for a customised one it's asked about the item it should look like instead. Drawing only.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class WornLookMixin {
	@WrapOperation(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
	private Item sbrat$wornItem(ItemStack stack, Operation<Item> original) {
		return com.sbrat.feature.item.ItemCustomiser.wornItem(stack, original.call(stack));
	}
}
