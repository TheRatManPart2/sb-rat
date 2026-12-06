package com.sbrat.mixin;

import com.sbrat.feature.item.DropProtection;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inside inventories: Q on a valuable item, or clicking it out of the window, does nothing unless you hold Alt. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerDropMixin {
	// The exact signature: 26.3 also has a slotClicked(Slot, int, MouseButtonEvent, ContainerInput) that forwards to this one.
	@Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
			at = @At("HEAD"), cancellable = true)
	private void sbrat$protectThrow(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		if (com.sbrat.feature.item.ItemLock.blocksClick((AbstractContainerScreen<?>) (Object) this, slot, slotId, input == ContainerInput.THROW)) {
			ci.cancel();
			return;
		}
		if (input == ContainerInput.THROW && slot != null && slot.container instanceof Inventory && DropProtection.blocks(slot.getItem())) {
			ci.cancel();
		} else if (input == ContainerInput.PICKUP && slotId == -999
				&& DropProtection.blocks(((AbstractContainerScreen<?>) (Object) this).getMenu().getCarried())) {
			ci.cancel();
		}
	}
}
