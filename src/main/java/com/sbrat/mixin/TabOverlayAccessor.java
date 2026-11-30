package com.sbrat.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Read-only access to the tab list: its footer (Booster Cookie time) and its entries (for the compact tab list). */
@Mixin(PlayerTabOverlay.class)
public interface TabOverlayAccessor {
	@Accessor("footer")
	Component sbrat$footer();

	@Invoker("getPlayerInfos")
	java.util.List<PlayerInfo> sbrat$playerInfos();
}
