package com.sbrat.mixin;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.chat.ChatStack;
import com.sbrat.feature.chat.SellTooltips;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * Longer chat history (vanilla keeps 100 messages) and chat stacking (the same message twice in a row becomes one
 * line with "(x2)"). See {@link ChatStack}.
 */
@Mixin(ChatComponent.class)
public abstract class ChatHistoryMixin {
	@Shadow @Final private List<GuiMessage> allMessages;
	@Shadow @Final private List<GuiMessage.Line> trimmedMessages;
	@Shadow private int chatScrollbarPos;

	@Shadow
	private void addMessage(Component content, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag) {}

	/** The newest message, its text, and how many times in a row it came. */
	@Unique private GuiMessage sbrat$last;
	@Unique private String sbrat$lastKey;
	@Unique private int sbrat$count;
	@Unique private boolean sbrat$readding;

	/** Both "keep at most 100" checks: the message list and the on-screen line list. */
	@ModifyConstant(method = {"addMessageToQueue", "addMessageToDisplayQueue"}, constant = @Constant(intValue = 100))
	private int sbrat$historySize(int vanilla) {
		return ChatStack.clampHistory(SkyToolsConfig.get().chat.chatHistory);
	}

	@Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
	private void sbrat$stack(Component content, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
		if (sbrat$readding) return;
		String key = ChatStack.key(content.getString());
		boolean stacks = SkyToolsConfig.get().chat.stackMessages && signature == null && key != null
				&& key.equals(sbrat$lastKey) && sbrat$last != null
				&& !allMessages.isEmpty() && allMessages.getFirst() == sbrat$last;
		if (!stacks) {
			sbrat$lastKey = key;
			sbrat$count = 1;
			return;
		}
		// Same as the newest message: take the old copy out and add this one with the count on the end.
		allMessages.removeFirst();
		int lines = sbrat$linesOf(sbrat$last);
		for (int i = 0; i < lines; i++) trimmedMessages.removeFirst();
		if (chatScrollbarPos > 0) chatScrollbarPos = Math.max(0, chatScrollbarPos - lines);
		int count = sbrat$count + 1;
		Component stacked = SellTooltips.stacked(
				content.copy().append(Component.literal(ChatStack.suffix(count)).withStyle(ChatFormatting.GRAY)), count);
		ci.cancel();
		sbrat$readding = true;
		try {
			addMessage(stacked, signature, source, tag);
		} finally {
			sbrat$readding = false;
		}
		sbrat$count = count;
		sbrat$lastKey = key;
	}

	@Inject(method = "addMessage", at = @At("RETURN"))
	private void sbrat$remember(Component content, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
		sbrat$last = allMessages.isEmpty() ? null : allMessages.getFirst();
	}

	/** How many of the newest on-screen lines belong to this message (0 if it's hidden or scrolled out). */
	@Unique
	private int sbrat$linesOf(GuiMessage message) {
		int n = 0;
		while (n < trimmedMessages.size() && trimmedMessages.get(n).parent() == message) n++;
		return n;
	}
}
