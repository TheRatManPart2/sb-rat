package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Icon;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Elizabeth's Community Shop: a clock on the account or profile upgrades that have started (yellow while running, green
 * once they can be claimed) and a star on the maxed ones. Only what the menu says now counts, so it doesn't matter when
 * an upgrade was started.
 */
public final class CommunityShop extends ContainerSolver {
	public enum State { NONE, UPGRADING, READY, MAXED }

	/** Whole lines, for any item in the menu: other tabs have items with timers and tiers too. */
	private static final Pattern UPGRADING = Pattern.compile("(?i)^(currently upgrading|upgrade (in progress|underway))\\b.*$");
	private static final Pattern MAXED = Pattern.compile("(?i)^(maxed( out)?|max(imum)? (tier|level)( reached)?)[!.]*$");

	/** The account and profile upgrades, with or without a tier ("Minion Slots III"). */
	private static final Pattern UPGRADE = Pattern.compile("(?i)^(island size|minion slots?|guests? limit|co-?op slots?|coins? allowance"
			+ "|armor wardrobe slots?|equipment wardrobe slots?|loadout slots?|heart of the (mountain|forest)|ender chest pages?|accessory bag"
			+ "|sack of sacks|magic find|bazaar flipper|garden farming fortune)\\b.*$");
	/** Looser, for those upgrades only: any line that says it's running or counts down. "Duration: 4 days" is just how long it takes. */
	private static final Pattern RUNNING = Pattern.compile("(?i)\\b(upgrading|in progress|underway|time left|time remaining|remaining: \\d+ ?(d|h|m|s|days?|hours?|minutes?|seconds?)|\\d+ ?(d|h|m|s|days?|hours?|minutes?|seconds?) remaining|(ready|ends|finishes|completes|done) in)\\b");
	/** A countdown by itself: "3d 4h", "12m 5s", "4:03:02". */
	private static final Pattern COUNTDOWN = Pattern.compile("(?i)\\b(\\d+d \\d+h|\\d+h \\d+m|\\d+m \\d+s|\\d+:\\d\\d:\\d\\d)\\b");
	private static final Pattern CLAIM = Pattern.compile("(?i)^click (here )?to claim\\b|\\bready to (be )?claim(ed)?\\b");
	private static final Pattern OTHER = Pattern.compile("(?i)\\b(already|another|other)\\b");

	public CommunityShop() { super("Community Shop", "^Community Shop.*$"); }

	@Override public boolean enabled() { return SkyToolsConfig.get().items.upgradeMarkers; }

	@Override
	public void draw(Board board, Overlay out) {
		for (int i = 0; i < board.size(); i++) {
			switch (state(board.name(i), board.get(i).lore())) {
				case UPGRADING -> out.badge(i, Icon.CLOCK, YELLOW);
				case READY -> out.badge(i, Icon.CLOCK, GREEN);
				case MAXED -> out.badge(i, Icon.STAR, 0xFFFFAA00);
				case NONE -> { }
			}
		}
	}

	/** Where an upgrade is, from its name and lore. */
	public static State state(String name, List<String> lore) {
		boolean upgrade = UPGRADE.matcher(name.trim()).matches();
		for (String raw : lore) {
			String line = raw.trim();
			if (MAXED.matcher(line).matches()) return State.MAXED;
			if (UPGRADING.matcher(line).matches()) return State.UPGRADING;
			if (!upgrade || OTHER.matcher(line).find()) continue;
			if (CLAIM.matcher(line).find()) return State.READY;
			if (RUNNING.matcher(line).find()) return State.UPGRADING;
			if (COUNTDOWN.matcher(line).find() && !line.toLowerCase(java.util.Locale.ROOT).startsWith("duration")) return State.UPGRADING;
		}
		return State.NONE;
	}
}
