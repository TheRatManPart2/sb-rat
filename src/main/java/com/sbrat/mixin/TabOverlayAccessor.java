package com.sbrat.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only access to the tab list footer (where Hypixel shows your Booster Cookie time). */
@Mixin(PlayerTabOverlay.class)
public interface TabOverlayAccessor {
	@Accessor("footer")
	Component sbrat$footer();
}
