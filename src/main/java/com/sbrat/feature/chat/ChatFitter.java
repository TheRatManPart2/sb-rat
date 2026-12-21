package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The game side of {@link ChatFit}: fits a chat message to a width right before Minecraft wraps it into lines.
 * It's called every time chat lays its lines out again (a new message, and every change of chat width, chat scale,
 * GUI scale or window size), always from the message as it came, so changing sizes never leaves a line broken.
 * See {@link com.sbrat.mixin.ChatFitMixin}.
 */
public final class ChatFitter {
	private ChatFitter() {}

	/** {@code content} fitted to {@code maxWidth}, or {@code content} itself if it already fits, the setting is off, or anything goes wrong. */
	public static FormattedText fit(FormattedText content, int maxWidth, Font font) {
		if (content == null || font == null || maxWidth <= 0) return content;
		try {
			if (!SkyToolsConfig.get().chat.fitToWidth) return content;
			return fitted(content, maxWidth, font);
		} catch (RuntimeException e) {
			return content;
		}
	}

	private static FormattedText fitted(FormattedText content, int maxWidth, Font font) {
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
					part = ChatFit.activeCodes(String.join("\n", Arrays.copyOfRange(parts, 0, i))) + part;
				}
				if (!part.isEmpty()) lines.getLast().add(new ChatFit.Seg<>(part, style));
			}
			return Optional.empty();
		}, Style.EMPTY);
		boolean changed = false;
		for (int i = 0; i < lines.size(); i++) {
			List<ChatFit.Seg<Style>> line = lines.get(i);
			List<ChatFit.Seg<Style>> fit = ChatFit.fitLine(line, maxWidth, l -> font.width(join(l)), Style::isStrikethrough);
			if (fit != line) {
				lines.set(i, fit);
				changed = true;
			}
		}
		if (!changed) return content;
		MutableComponent out = Component.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) out.append(Component.literal("\n"));
			out.append(join(lines.get(i)));
		}
		return out;
	}

	private static MutableComponent join(List<ChatFit.Seg<Style>> line) {
		MutableComponent c = Component.empty();
		for (ChatFit.Seg<Style> s : line) c.append(Component.literal(s.text()).setStyle(s.style()));
		return c;
	}
}
