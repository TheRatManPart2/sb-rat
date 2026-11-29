package com.sbrat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Item customisation: when the game reads an item's name, model, dye, trim or glint, SB-Rat can answer with the
 * look you picked. Client-side only; the item itself (and what's sent to the server) never changes.
 */
@Mixin(DataComponentHolder.class)
public interface ItemLookMixin {
	@SuppressWarnings("unchecked")
	@ModifyReturnValue(method = "get", at = @At("RETURN"))
	private <T> T sbrat$look(T original, DataComponentType<? extends T> type) {
		return (T) com.sbrat.feature.item.ItemCustomiser.component((DataComponentHolder) this, type, original);
	}
}
