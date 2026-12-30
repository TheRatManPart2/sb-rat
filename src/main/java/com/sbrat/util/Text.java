package com.sbrat.util;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Helpers for chat components: stripping colours and editing text while keeping click/hover styles. */
public final class Text {

	private Text() {}

	/** Plain text with all § colour codes removed. */
	public static String strip(Component component) {
		return component == null ? "" : strip(component.getString());
	}

	/**
	 * Drops "§" and the character after it, the way Minecraft draws text: any character, not only real colour
	 * codes. Hypixel's sidebar hides junk like "§z" or "§v" inside its lines to keep them unique
	 * ("The Catac§vombs (F5)"), and those must go too.
	 */
	public static String strip(String text) {
		if (text == null) return "";
		if (text.indexOf('§') < 0) return text;
		StringBuilder sb = new StringBuilder(text.length());
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '§') i++;
			else sb.append(c);
		}
		return sb.toString();
	}

	/** Turns "&a", "&l"... into "§" colour codes. An "&" that isn't part of a code stays ("Tom & Jerry"). */
	public static String codes(String text) {
		return text.replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "§");
	}

	/** Raw text including any legacy § codes Hypixel embeds in the text itself. */
	public static String raw(Component component) {
		return component == null ? "" : component.getString();
	}

	public static MutableComponent literal(String text) {
		return Component.literal(text);
	}

	private record Segment(Style style, String text) {}

	private static List<Segment> segments(Component component) {
		List<Segment> out = new ArrayList<>();
		component.visit((style, text) -> {
			if (!text.isEmpty()) out.add(new Segment(style, text));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/**
	 * Removes every match of {@code regex} (matched against the raw text, § codes included)
	 * and returns the edited component with all other styling preserved.
	 * Returns the original component if nothing matched.
	 */
	public static Component removeMatches(Component component, Pattern regex) {
		String raw = raw(component);
		Matcher m = regex.matcher(raw);
		List<int[]> ranges = new ArrayList<>();
		while (m.find()) {
			if (m.end() > m.start()) ranges.add(new int[]{m.start(), m.end()});
		}
		if (ranges.isEmpty()) return component;
		return cut(component, ranges);
	}

	/** Rebuilds the component without the characters inside the given [start, end) ranges. */
	public static Component cut(Component component, List<int[]> ranges) {
		MutableComponent result = Component.empty();
		int pos = 0;
		for (Segment seg : segments(component)) {
			StringBuilder kept = new StringBuilder();
			for (int i = 0; i < seg.text().length(); i++, pos++) {
				if (!inside(pos, ranges)) kept.append(seg.text().charAt(i));
			}
			if (!kept.isEmpty()) result.append(Component.literal(kept.toString()).setStyle(seg.style()));
		}
		return result;
	}

	/**
	 * Rebuilds the component with {@code change} applied to the style of the characters in [start, end) of its
	 * raw text (§ codes included); everything else keeps its style.
	 */
	public static Component restyle(Component component, int start, int end, java.util.function.UnaryOperator<Style> change) {
		MutableComponent result = Component.empty();
		int pos = 0;
		for (Segment seg : segments(component)) {
			String t = seg.text();
			int a = Math.max(0, Math.min(t.length(), start - pos)), b = Math.max(0, Math.min(t.length(), end - pos));
			// Text that still carries old "§" colour codes keeps its look: a piece cut from the middle of the text
			// starts with the codes that were active where it was cut.
			if (a > 0) result.append(Component.literal(t.substring(0, a)).setStyle(seg.style()));
			if (b > a) result.append(Component.literal(legacyCodesBefore(t, a) + t.substring(a, b)).setStyle(change.apply(seg.style())));
			if (b < t.length()) result.append(Component.literal(legacyCodesBefore(t, Math.max(a, b)) + t.substring(Math.max(a, b))).setStyle(seg.style()));
			pos += t.length();
		}
		return result;
	}

	/**
	 * The "§" codes in effect at {@code end} of {@code text}: the last colour (or reset) and any formats after it,
	 * e.g. "§9§l" for "§6Hi §9§lthere" at the end. Empty if there are none. Public for the tests.
	 */
	public static String legacyCodesBefore(String text, int end) {
		if (text.indexOf('§') < 0) return "";
		StringBuilder codes = new StringBuilder();
		int stop = Math.min(end, text.length());
		for (int i = 0; i + 1 < stop; i++) {
			if (text.charAt(i) != '§') continue;
			char c = Character.toLowerCase(text.charAt(i + 1));
			if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == 'r') codes.setLength(0);
			if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'k' && c <= 'o')) codes.append('§').append(c);
			i++;
		}
		return codes.toString();
	}

	private static boolean inside(int pos, List<int[]> ranges) {
		for (int[] r : ranges) {
			if (pos >= r[0] && pos < r[1]) return true;
		}
		return false;
	}

	/** Collapses runs of spaces left behind after cutting pieces out of the action bar. */
	public static Component collapseSpaces(Component component) {
		return removeMatches(component, Pattern.compile("(?<= ) {3,}"));
	}
}
