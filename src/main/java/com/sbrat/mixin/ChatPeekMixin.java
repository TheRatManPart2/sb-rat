package com.sbrat.mixin;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Keybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat peek: while the peek key is held, chat shows like it does when open (full history, no fading). */
@Mixin(ChatComponent.class)
public abstract class ChatPeekMixin {
	@Inject(method = "isChatFocused", at = @At("HEAD"), cancellable = true)
	private void sbrat$peek(CallbackInfoReturnable<Boolean> cir) {
		if (Keybinds.chatPeek != null && Minecraft.getInstance().gui.screen() == null
				&& SkyToolsConfig.get().chat.chatPeek && Keybinds.chatPeek.isDown()) {
			cir.setReturnValue(true);
		}
	}
}
