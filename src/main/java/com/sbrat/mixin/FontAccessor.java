package com.sbrat.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a font gets its letters from, so SB-Rat's screens can use their own font (see core.Ui). */
@Mixin(Font.class)
public interface FontAccessor {
	@Accessor("provider")
	Font.Provider sbrat$provider();
}
