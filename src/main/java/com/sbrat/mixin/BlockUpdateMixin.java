package com.sbrat.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the Dojo, Carnival, treasure chest and Voidgloom helpers see blocks the server changes (lime wool, lit lamps, dug sand, chests, beacons). Read-only. */
@Mixin(ClientLevel.class)
public abstract class BlockUpdateMixin {
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
	private void sbrat$blockUpdate(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
		// runs inside packet handling: an exception here would disconnect you, so a helper bug is only logged
		try {
			com.sbrat.feature.crimson.Dojo.onBlockUpdate(pos, state);
			com.sbrat.feature.events.Carnival.onBlockUpdate(pos, state);
			com.sbrat.feature.mining.TreasureChests.onBlockUpdate((ClientLevel) (Object) this, pos, state);
			com.sbrat.feature.slayer.Voidgloom.onBlockUpdate((ClientLevel) (Object) this, pos, state);
			if (pos.getY() == com.sbrat.feature.events.FruitDigging.Y) {
				com.sbrat.feature.events.FruitDigging.onBlockUpdate(pos, ((ClientLevel) (Object) this).getBlockState(pos), state);
			}
		} catch (RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.error("Block update helper failed", e);
		}
	}
}
