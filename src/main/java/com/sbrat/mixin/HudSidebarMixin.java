package com.sbrat.mixin;

import com.sbrat.feature.hud.ScoreboardHud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips drawing Hypixel's (vanilla) sidebar while SB-Rat's own scoreboard is showing. Backs up the
 * Fabric HUD replacement in {@link ScoreboardHud}, so the two boards can never both appear. Never throws.
 */
@Mixin(Hud.class)
public abstract class HudSidebarMixin {
	/** With SB-Rat's scoreboard off, "Hide www.hypixel.net" still drops that line from the normal sidebar. */
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "displayScoreboardSidebar", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/scores/Scoreboard;listPlayerScores(Lnet/minecraft/world/scores/Objective;)Ljava/util/Collection;"))
	private java.util.Collection<net.minecraft.world.scores.PlayerScoreEntry> sbrat$noFooter(
			java.util.Collection<net.minecraft.world.scores.PlayerScoreEntry> entries, GuiGraphicsExtractor graphics, Objective objective) {
		try {
			return ScoreboardHud.withoutFooter(objective.getScoreboard(), entries);
		} catch (Throwable ignored) {
			return entries;
		}
	}

	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void sbrat$hideVanillaSidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
		try {
			if (ScoreboardHud.replacingVanilla()) ci.cancel();
		} catch (Throwable ignored) {
			// fall back to the vanilla sidebar
		}
	}
}
