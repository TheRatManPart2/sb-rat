package com.sbrat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sbrat.feature.chat.ChatFitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/**
 * Fit chat messages to the chat width right where Minecraft wraps a message into lines. Chat re-wraps every message
 * from its original text whenever the chat width, chat scale, GUI scale or window size changes, so fitting here
 * (instead of when the message arrives) keeps separators and centered lines whole at every size. See {@link ChatFitter}.
 */
@Mixin(GuiMessage.class)
public abstract class ChatFitMixin {
	@WrapOperation(method = "splitLines", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
	private List<FormattedCharSequence> sbrat$fit(FormattedText content, int width, Font font, Operation<List<FormattedCharSequence>> original) {
		return original.call(ChatFitter.fit(content, width, font), width, font);
	}
}
