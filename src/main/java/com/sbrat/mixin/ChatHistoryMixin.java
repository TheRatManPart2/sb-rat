package com.sbrat.mixin;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.chat.ChatFit;
import com.sbrat.feature.chat.ChatStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Longer chat history (vanilla keeps 100 messages) and chat stacking (the same message twice in a row becomes one
 * line with "(x2)"). See {@link ChatStack}. Also fits Hypixel's separators and centered lines to the chat width so
 * they don't wrap. See {@link ChatFit}.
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

	/** Fit each line of a new message to the chat width (see {@link ChatFit}). Never throws: on any error the message is kept as it came. */
	@ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
	private Component sbrat$fit(Component content) {
		if (content == null || !SkyToolsConfig.get().chat.fitToWidth) return content;
		try {
			ChatComponent self = (ChatComponent) (Object) this;
			int maxWidth = Mth.floor(self.getWidth() / self.getScale());
			return sbrat$fitted(content, maxWidth);
		} catch (RuntimeException e) {
			return content;
		}
	}

	@Unique
	private static Component sbrat$fitted(Component content, int maxWidth) {
		var font = Minecraft.getInstance().font;
		if (font == null) return content;
		// The message as lines of styled pieces. Legacy § codes don't reach past a newline once split, so the ones
		// still in effect are carried onto the next line's first piece.
		List<List<ChatFit.Seg<Style>>> lines = new ArrayList<>();
		lines.add(new ArrayList<>());
		content.visit((style, text) -> {
			String[] parts = text.split("\n", -1);
			for (int i = 0; i < parts.length; i++) {
				String part = parts[i];
				if (i > 0) {
					lines.add(new ArrayList<>());
					part = ChatFit.activeCodes(String.join("\n", java.util.Arrays.copyOfRange(parts, 0, i))) + part;
				}
				if (!part.isEmpty()) lines.getLast().add(new ChatFit.Seg<>(part, style));
			}
			return Optional.empty();
		}, Style.EMPTY);
		boolean changed = false;
		for (int i = 0; i < lines.size(); i++) {
			List<ChatFit.Seg<Style>> line = lines.get(i);
			List<ChatFit.Seg<Style>> fit = ChatFit.fitLine(line, maxWidth, l -> font.width(sbrat$join(l)), Style::isStrikethrough);
			if (fit != line) {
				lines.set(i, fit);
				changed = true;
			}
		}
		if (!changed) return content;
		MutableComponent out = Component.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) out.append(Component.literal("\n"));
			out.append(sbrat$join(lines.get(i)));
		}
		return out;
	}

	@Unique
	private static MutableComponent sbrat$join(List<ChatFit.Seg<Style>> line) {
		MutableComponent c = Component.empty();
		for (ChatFit.Seg<Style> s : line) c.append(Component.literal(s.text()).setStyle(s.style()));
		return c;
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
		Component stacked = content.copy().append(Component.literal(ChatStack.suffix(count)).withStyle(ChatFormatting.GRAY));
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
