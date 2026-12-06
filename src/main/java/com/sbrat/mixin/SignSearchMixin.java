package com.sbrat.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Right before a sign screen sends what you typed, lets the search abbreviations swap a short name on Hypixel's
 * Auction House / Bazaar search sign for the item's full name ("aotv" -> "Aspect of the Void"). Nothing else changes.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignSearchMixin {
	@Shadow
	@Final
	private String[] messages;

	@Inject(method = "removed", at = @At("HEAD"))
	private void sbrat$expandSearch(CallbackInfo ci) {
		com.sbrat.feature.misc.SearchAbbreviations.beforeSignSent(this.messages);
	}
}
