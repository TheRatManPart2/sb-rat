package com.skytools.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads Hypixel's tab list "widgets". A widget starts with a header line such as
 * "Commissions:" or "Pet:" and continues with its lines until a blank line or the next header.
 */
public final class TabList {
	private TabList() {}

	/** Lines under the widget whose header starts with {@code name} (case-insensitive), header included. */
	public static List<String> widget(String name) {
		List<String> lines = SkyblockState.tabLines();
		String wanted = name.toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		boolean inside = false;
		for (String line : lines) {
			if (!inside) {
				if (isHeader(line) && line.toLowerCase(Locale.ROOT).startsWith(wanted)) {
					inside = true;
					out.add(line);
				}
				continue;
			}
			if (line.isBlank() || isHeader(line) || isColumnTitle(line)) break;
			out.add(line);
		}
		return out;
	}

	/** Value of a single "Key: value" line anywhere in the tab list, or empty. */
	public static String value(String key) {
		String prefix = key + ":";
		for (String line : SkyblockState.tabLines()) {
			if (line.startsWith(prefix)) return line.substring(prefix.length()).trim();
		}
		return "";
	}

	private static boolean isHeader(String line) {
		// Headers are un-indented and end with ':' or contain "Key: value" where value is a summary, e.g. "Pet:".
		return !line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && line.endsWith(":");
	}

	private static boolean isColumnTitle(String line) {
		return line.equals("Info") || line.equals("Players") || line.equals("Account Info")
				|| line.startsWith("Players (") || line.equals("Server Info");
	}
}
