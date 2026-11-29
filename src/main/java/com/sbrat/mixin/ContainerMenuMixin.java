package com.sbrat.mixin;

import com.sbrat.feature.solver.ContainerSolvers;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Tells the menu helpers (experiments, terminals) about every slot the server sets, so a quick
 * flash in Chronomatron is never missed between two ticks. Read-only: nothing is changed.
 */
@Mixin(AbstractContainerMenu.class)
public abstract class ContainerMenuMixin {
	@Inject(method = "setItem", at = @At("TAIL"))
	private void sbrat$onSetItem(int slot, int stateId, ItemStack stack, CallbackInfo ci) {
		ContainerSolvers.onSlotSet((AbstractContainerMenu) (Object) this, slot, stack);
	}

	@Inject(method = "initializeContents", at = @At("TAIL"))
	private void sbrat$onInitializeContents(int stateId, List<ItemStack> items, ItemStack carried, CallbackInfo ci) {
		for (int i = 0; i < items.size(); i++) {
			ContainerSolvers.onSlotSet((AbstractContainerMenu) (Object) this, i, items.get(i));
		}
	}
}
