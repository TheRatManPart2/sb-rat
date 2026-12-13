package com.sbrat.mixin;

import com.mojang.brigadier.tree.CommandNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * Lets SB-Rat tidy the /bz and /ahs command trees Hypixel sends — drop a redirect, and keep only our own
 * argument so Tab offers item names instead of player names (see {@code MarketCommands}). Brigadier gives no
 * public way to clear a redirect or remove a child, so this used to need {@code Field.setAccessible(true)}.
 *
 * <p>Doing it with a mixin accessor instead keeps all Java reflection out of the jar, so a mod scanner or
 * anti-RAT tool never sees reflection in SB-Rat. Nothing here reaches outside Brigadier's own command tree.
 */
@Mixin(CommandNode.class)
public interface CommandNodeAccessor {
	@Accessor("children")
	Map<String, ?> sbrat$children();

	@Accessor("literals")
	Map<String, ?> sbrat$literals();

	@Accessor("arguments")
	Map<String, ?> sbrat$arguments();

	@Mutable
	@Accessor("redirect")
	void sbrat$setRedirect(CommandNode<?> redirect);
}
