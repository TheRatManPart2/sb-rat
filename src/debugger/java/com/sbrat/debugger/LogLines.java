package com.sbrat.debugger;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Finds the parts of Minecraft's log that are about SB-Rat. */
public final class LogLines {
	private static final Pattern START = Pattern.compile("^\\[[^]]*\\d{1,2}:\\d{2}:\\d{2}[^]]*].*");

	private LogLines() {}

	/** Log entries (with their stack traces) that mention SB-Rat, oldest first. Chat is left out: it's private. */
	public static List<String> about(String log) {
		List<String> out = new ArrayList<>();
		StringBuilder entry = new StringBuilder();
		for (String line : log.split("\\R")) {
			if (START.matcher(line).matches()) {
				keep(entry, out);
				entry.setLength(0);
			}
			if (!entry.isEmpty()) entry.append('\n');
			entry.append(line);
		}
		keep(entry, out);
		return out;
	}

	private static void keep(StringBuilder entry, List<String> out) {
		String e = entry.toString();
		if (e.contains("[CHAT]")) return;
		if (e.contains("SB-Rat") || e.contains("SBR-DEBUGGER") || e.contains("com.sbrat")) out.add(e);
	}
}
