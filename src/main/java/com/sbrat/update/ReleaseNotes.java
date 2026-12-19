package com.sbrat.update;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns a GitHub release's Markdown notes into a few short plain-text lines to show in chat. The text comes
 * from the release, so everything that could style or click is stripped: Markdown, links (only their words are
 * kept), Minecraft § codes and control characters.
 */
public final class ReleaseNotes {
	private static final Pattern LINK = Pattern.compile("!?\\[([^\\]]*)]\\([^)]*\\)");
	private static final Pattern BULLET = Pattern.compile("^\\s*(?:[-*+]|\\d{1,3}[.)])\\s+(.*)$");

	private ReleaseNotes() {}

	/**
	 * Up to {@code maxLines} lines from {@code markdown}: its bullet points if it has any, else its first
	 * plain lines. Each is at most {@code maxLength} characters.
	 */
	public static List<String> summary(String markdown, int maxLines, int maxLength) {
		List<String> bullets = new ArrayList<>();
		List<String> plain = new ArrayList<>();
		if (markdown == null) return bullets;
		for (String raw : markdown.split("\\R", 400)) {
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("#") || line.startsWith("```") || line.startsWith("<!--")
					|| line.startsWith("|") || line.startsWith(">")) continue;
			var m = BULLET.matcher(line);
			if (m.matches()) {
				String text = clean(m.group(1), maxLength);
				if (!text.isEmpty() && bullets.size() < maxLines) bullets.add(text);
			} else if (plain.size() < maxLines) {
				String text = clean(line, maxLength);
				if (!text.isEmpty()) plain.add(text);
			}
		}
		return bullets.isEmpty() ? plain : bullets;
	}

	/** Plain text: no Markdown, links, § codes or control characters; cut to {@code maxLength}. */
	public static String clean(String s, int maxLength) {
		String out = LINK.matcher(s).replaceAll("$1");
		out = out.replace("**", "").replace("__", "").replace("`", "").replace("~~", "");
		StringBuilder b = new StringBuilder(out.length());
		for (int i = 0; i < out.length(); i++) {
			char c = out.charAt(i);
			if (c == '§') {
				i++; // skip the code letter too
				continue;
			}
			if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) continue;
			b.append(c);
		}
		String text = b.toString().replaceAll("\\s+", " ").strip();
		if (text.length() > maxLength) text = text.substring(0, Math.max(1, maxLength - 1)).strip() + "…";
		return text;
	}
}
