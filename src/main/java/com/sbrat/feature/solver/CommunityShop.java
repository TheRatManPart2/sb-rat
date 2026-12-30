package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Icon;

import java.util.List;
import java.util.regex.Pattern;

/** Elizabeth's Community Shop: a clock on the account or profile upgrade in progress and a star on the maxed ones. */
public final class CommunityShop extends ContainerSolver {
	public enum State { NONE, UPGRADING, MAXED }

	// Whole lines only: another upgrade's text may mention one that's in progress.
	private static final Pattern UPGRADING = Pattern.compile("(?i)^(currently upgrading|upgrade (in progress|underway))\\b.*$");
	private static final Pattern MAXED = Pattern.compile("(?i)^(maxed( out)?|max(imum)? (tier|level)( reached)?)[!.]*$");

	public CommunityShop() { super("Community Shop", "^Community Shop.*$"); }

	@Override public boolean enabled() { return SkyToolsConfig.get().items.upgradeMarkers; }

	@Override
	public void draw(Board board, Overlay out) {
		for (int i = 0; i < board.size(); i++) {
			switch (state(board.get(i).lore())) {
				case UPGRADING -> out.badge(i, Icon.CLOCK, YELLOW);
				case MAXED -> out.badge(i, Icon.STAR, 0xFFFFAA00);
				case NONE -> { }
			}
		}
	}

	/** Where an upgrade is, from its lore. */
	public static State state(List<String> lore) {
		for (String raw : lore) {
			String line = raw.trim();
			if (UPGRADING.matcher(line).matches()) return State.UPGRADING;
			if (MAXED.matcher(line).matches()) return State.MAXED;
		}
		return State.NONE;
	}
}
