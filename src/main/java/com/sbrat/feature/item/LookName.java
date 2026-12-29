package com.sbrat.feature.item;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Custom item names as you type them: "&6Golden &lBlade", or "&#FF8800Golden Blade" for any color. */
public final class LookName {
	private LookName() {}

	/** The game's 16 text colors, in the order of their codes (0 to f). */
	public static final int[] COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
			0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
	private static final String STYLES = "klmno"; // obfuscated, bold, strikethrough, underlined, italic

	/** A piece of a name in one style. {@code color} is -1 for the item's own color; {@code styles} holds letters of "klmno". */
	public record Part(String text, int color, String styles) {}

	/** Splits a typed name at its codes. Like in the game, a color also ends bold, italic and so on. */
	public static List<Part> parse(String name) {
		List<Part> out = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		int color = -1;
		String styles = "";
		for (int i = 0; i < name.length(); i++) {
			char ch = name.charAt(i);
			char code = (ch == '&' || ch == '§') && i + 1 < name.length() ? Character.toLowerCase(name.charAt(i + 1)) : 0;
			int legacy = code == 0 ? -1 : "0123456789abcdef".indexOf(code), skip = 1;
			int hex = code == '#' && i + 8 <= name.length() ? LookColor.parse(name.substring(i + 2, i + 8)) : -1;
			if (legacy < 0 && hex < 0 && code != 'r' && (code == 0 || STYLES.indexOf(code) < 0)) {
				text.append(ch);
				continue;
			}
			if (!text.isEmpty()) out.add(new Part(text.toString(), color, styles));
			text.setLength(0);
			if (legacy >= 0 || hex >= 0 || code == 'r') {
				color = hex >= 0 ? hex : legacy >= 0 ? COLORS[legacy] : -1;
				styles = "";
				if (hex >= 0) skip = 7;
			} else if (styles.indexOf(code) < 0) {
				styles += code;
			}
			i += skip;
		}
		if (!text.isEmpty()) out.add(new Part(text.toString(), color, styles));
		return out;
	}

	/** The name with its colors and styles, not italic unless it says so. */
	public static Component component(String name) {
		MutableComponent out = Component.empty().withStyle(s -> s.withItalic(false));
		for (Part p : parse(name)) {
			out.append(Component.literal(p.text()).withStyle(s -> {
				Style st = s.withItalic(p.styles().contains("o"));
				if (p.color() >= 0) st = st.withColor(p.color());
				if (p.styles().contains("k")) st = st.withObfuscated(true);
				if (p.styles().contains("l")) st = st.withBold(true);
				if (p.styles().contains("m")) st = st.withStrikethrough(true);
				if (p.styles().contains("n")) st = st.withUnderlined(true);
				return st;
			}));
		}
		return out;
	}

	/** An item's name written with codes, so it can be edited. */
	public static String codes(Component name) {
		List<Part> parts = new ArrayList<>();
		name.visit((style, text) -> {
			String styles = (style.isObfuscated() ? "k" : "") + (style.isBold() ? "l" : "") + (style.isStrikethrough() ? "m" : "")
					+ (style.isUnderlined() ? "n" : "") + (style.isItalic() ? "o" : "");
			// Hypixel also writes names with § codes inside the text
			for (Part p : parse(text)) {
				parts.add(new Part(p.text(), p.color() >= 0 || style.getColor() == null ? p.color() : style.getColor().getValue(),
						p.color() >= 0 ? p.styles() : styles + p.styles()));
			}
			return Optional.empty();
		}, Style.EMPTY);
		return codes(parts);
	}

	/** The opposite of {@link #parse}. */
	public static String codes(List<Part> parts) {
		StringBuilder out = new StringBuilder();
		int color = -1;
		String styles = "";
		for (Part p : parts) {
			if (p.text().isEmpty()) continue;
			boolean fewer = styles.chars().anyMatch(c -> p.styles().indexOf(c) < 0);
			if (p.color() != color || fewer) {
				out.append(code(p.color()));
				styles = "";
			}
			for (char c : p.styles().toCharArray()) if (styles.indexOf(c) < 0) out.append('&').append(c);
			out.append(p.text());
			color = p.color();
			styles = p.styles();
		}
		return out.toString();
	}

	/** The code for a color: "&6", "&#FF8800", or "&r" for -1. */
	public static String code(int color) {
		if (color < 0) return "&r";
		for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == color) return "&" + "0123456789abcdef".charAt(i);
		return "&" + LookColor.hex(color);
	}
}
