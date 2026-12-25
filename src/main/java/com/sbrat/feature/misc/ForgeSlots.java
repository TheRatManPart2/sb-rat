package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig.ForgeItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads your Forge slots from the tab list ("1) Refined Diamond: 3h 5m") or The Forge menu ("Time Remaining: ...")
 * and works out when each one is done. No Minecraft classes, so it can be tested on its own.
 */
public final class ForgeSlots {
	private static final Pattern TAB_LINE = Pattern.compile("^(\\d)\\) (.+?)(?:: ([^:]+))?$");
	private static final Pattern TIME = Pattern.compile("(\\d+)\\s*([dhms])");
	private static final Pattern MENU_TIME = Pattern.compile("^Time Remaining: (.+)$");
	/** How far a reading may be off (lag) and still be the same item. */
	private static final long SLACK_MS = 5_000;

	private ForgeSlots() {}

	/** A time as Hypixel shows it, and its smallest unit: "3h 5m" really means anything from 3h 5m 0s to 3h 5m 59s. */
	public record Left(long ms, long unitMs) {
		static final Left DONE = new Left(0, 0);
	}

	/** One slot as it shows right now. An empty or locked slot has no item. */
	public record Seen(int slot, String item, Left left) {}

	/** "1d 3h", "3h 5m", "42s", or "Ready!" / "Completed!"; null for anything else. */
	public static Left time(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT);
		if (t.startsWith("ready") || t.startsWith("completed") || t.startsWith("done")) return Left.DONE;
		Matcher m = TIME.matcher(t);
		long ms = 0, unit = 0;
		while (m.find()) {
			unit = switch (m.group(2)) {
				case "d" -> 86_400_000L;
				case "h" -> 3_600_000L;
				case "m" -> 60_000L;
				default -> 1_000L;
			};
			ms += Long.parseLong(m.group(1)) * unit;
		}
		return unit == 0 ? null : new Left(ms, unit);
	}

	/** The slots in the tab list's Forges widget; empty when it isn't shown. */
	public static List<Seen> fromTab(List<String> tab) {
		List<Seen> out = new ArrayList<>();
		boolean inside = false;
		for (String raw : tab) {
			String line = raw.trim();
			if (!inside) {
				inside = line.startsWith("Forges:");
				continue;
			}
			Matcher m = TAB_LINE.matcher(line);
			if (!m.matches()) break;
			int slot = Integer.parseInt(m.group(1));
			if (m.group(3) == null) {
				out.add(new Seen(slot, "", Left.DONE)); // EMPTY or LOCKED
				continue;
			}
			Left left = time(m.group(3));
			if (left != null) out.add(new Seen(slot, m.group(2).trim(), left));
		}
		return out;
	}

	/** A slot of The Forge menu that's forging something, or null. */
	public static Seen fromMenu(int slot, String name, List<String> lore) {
		for (String raw : lore) {
			Matcher m = MENU_TIME.matcher(raw.trim());
			if (!m.matches()) continue;
			Left left = time(m.group(1));
			return left == null ? null : new Seen(slot, name.trim(), left);
		}
		return null;
	}

	/**
	 * Updates what we know with what's on screen. Slots that aren't in {@code seen} stay as they are.
	 * Returns whether something worth saving changed.
	 */
	public static boolean update(List<ForgeItem> known, List<Seen> seen, long now) {
		boolean changed = false;
		for (Seen s : seen) {
			ForgeItem old = null;
			for (ForgeItem f : known) if (f.slot == s.slot()) old = f;
			if (s.item().isEmpty()) {
				changed |= known.removeIf(f -> f.slot == s.slot());
				continue;
			}
			long soonest = now + s.left().ms(), latest = soonest + s.left().unitMs();
			boolean ready = s.left().ms() == 0 && s.left().unitMs() == 0;
			if (old != null && old.item.equals(s.item())) {
				if (ready) {
					old.doneMs = Math.min(old.doneMs, now);
					continue;
				}
				// Same item still going: aim for the latest it can be done, which gets exact as the shown time ticks
				// down. So a "done" alert is never early.
				if (!old.told && old.doneMs >= soonest - SLACK_MS && old.doneMs <= latest + SLACK_MS) {
					old.doneMs = Math.min(old.doneMs, latest);
					continue;
				}
			}
			known.removeIf(f -> f.slot == s.slot());
			ForgeItem fresh = new ForgeItem(s.slot(), s.item(), latest);
			fresh.told = ready; // already done the first time we see it: you're looking at it, no alert needed
			known.add(fresh);
			changed = true;
		}
		return changed;
	}

	/** Items that just finished; each one is only returned once. */
	public static List<ForgeItem> takeDone(List<ForgeItem> known, long now) {
		List<ForgeItem> out = new ArrayList<>();
		for (ForgeItem f : known) {
			if (f.told || f.doneMs > now) continue;
			f.told = true;
			out.add(f);
		}
		return out;
	}
}
