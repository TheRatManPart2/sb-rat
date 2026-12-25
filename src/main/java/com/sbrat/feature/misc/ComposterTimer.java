package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig.Composter;
import com.sbrat.util.Numbers;

import java.util.List;
import java.util.Locale;

/**
 * Works out when your Garden composter runs out, from its tab list widget and your composter upgrades.
 * No Minecraft classes, so it can be tested on its own.
 */
public final class ComposterTimer {
	/** Without upgrades one compost takes 10 minutes, 4,000 organic matter and 2,000 fuel. */
	private static final double MATTER = 4000, FUEL = 2000;
	private static final long COMPOST_MS = 600_000;
	/** A refill has to clear the warning time by this much before the next warning, so it can't flicker. */
	private static final long MARGIN_MS = 15 * 60_000L;

	private ComposterTimer() {}

	/** What the widget shows. {@code nextMs}: until the next compost, or -1 when the composter has stopped. */
	public record Reading(double matter, double fuel, long nextMs) {}

	public enum Alert { NONE, LOW, EMPTY }

	/** The tab list's Composter widget, or null when it isn't shown (or not loaded yet). */
	public static Reading fromTab(List<String> tab) {
		int start = -1;
		for (int i = 0; i < tab.size() && start < 0; i++) if (tab.get(i).trim().startsWith("Composter:")) start = i;
		if (start < 0) return null;
		double matter = Double.NaN, fuel = Double.NaN;
		String next = "";
		for (int i = start + 1; i < Math.min(tab.size(), start + 6); i++) {
			String l = tab.get(i).trim();
			if (l.startsWith("Organic Matter:")) matter = Numbers.parse(l.substring(15));
			else if (l.startsWith("Fuel:")) fuel = Numbers.parse(l.substring(5));
			else if (l.startsWith("Time Left:")) next = l.substring(10).trim();
		}
		if (Double.isNaN(matter) || Double.isNaN(fuel) || next.isEmpty()) return null;
		if (next.toLowerCase(Locale.ROOT).contains("inactive")) return new Reading(matter, fuel, -1);
		ForgeSlots.Left left = ForgeSlots.time(next);
		return left == null ? null : new Reading(matter, fuel, left.ms());
	}

	/** "Composter Speed XII" -> 12 for "Composter Speed", 0 without a level, -1 for another item. */
	public static int upgradeLevel(String itemName, String upgrade) {
		String n = itemName.trim();
		if (!n.startsWith(upgrade)) return -1;
		String rest = n.substring(upgrade.length()).trim();
		return rest.isEmpty() ? 0 : Numbers.level(rest);
	}

	/** Milliseconds until it stops, with your upgrade levels: the compost being made plus every one it can still pay for. */
	public static long runsFor(Reading r, int speed, int costReduction) {
		if (r.nextMs() < 0) return 0;
		double cost = 1 - costReduction / 100.0;
		double composts = Math.floor(Math.min(r.matter() / (MATTER * cost), r.fuel() / (FUEL * cost)));
		return r.nextMs() + (long) (composts * COMPOST_MS / (1 + speed * 0.2));
	}

	/** Which one runs out first. */
	public static String shortOf(Reading r) {
		return r.matter() / MATTER <= r.fuel() / FUEL ? "organic matter" : "fuel";
	}

	/** Updates what we know from the widget. Returns whether something worth saving changed. */
	public static boolean update(Composter c, Reading r, long now) {
		boolean wasRunning = c.running;
		long before = c.emptyMs;
		c.shortOf = shortOf(r);
		c.running = r.nextMs() >= 0;
		if (!c.running) {
			// Someone who has never used the composter has nothing to be told about.
			if (c.used) c.emptyMs = c.emptyMs > 0 ? Math.min(c.emptyMs, now) : now;
		} else {
			c.used = true;
			c.emptyMs = c.speed >= 0 && c.costReduction >= 0 ? now + runsFor(r, c.speed, c.costReduction) : 0;
		}
		return wasRunning != c.running || Math.abs(c.emptyMs - before) > 60_000;
	}

	/** What to warn about now, if anything. Each warning comes once per refill. */
	public static Alert takeAlert(Composter c, long now, long warnMs) {
		if (c.emptyMs <= 0) {
			if (c.running) c.toldEmpty = false; // running, but we can't say for how long
			return Alert.NONE;
		}
		long left = c.emptyMs - now;
		if (left > warnMs + MARGIN_MS) c.toldLow = false;
		if (left > MARGIN_MS) c.toldEmpty = false;
		if (left <= 0) {
			if (c.toldEmpty) return Alert.NONE;
			c.toldEmpty = c.toldLow = true;
			return Alert.EMPTY;
		}
		if (left > warnMs || c.toldLow) return Alert.NONE;
		c.toldLow = true;
		return Alert.LOW;
	}
}
