package com.sbrat.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to where a container's GUI sits, so the search bar can go right above it. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int sbrat$left();

	@Accessor("topPos")
	int sbrat$top();

	@Accessor("imageWidth")
	int sbrat$imageWidth();

	@Accessor("imageHeight")
	int sbrat$imageHeight();

	@Accessor("hoveredSlot")
	net.minecraft.world.inventory.Slot sbrat$hoveredSlot();
}
