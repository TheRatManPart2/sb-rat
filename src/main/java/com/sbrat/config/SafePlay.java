package com.sbrat.config;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * "Play it safe": one switch that turns off every mob, boss, pest and ore outline that shows through walls, and the
 * no-blindness option. Hypixel doesn't approve mods and bans ones that give a significant advantage, and these are
 * the settings closest to that line. The settings it turned off are remembered and come back when it's turned off.
 */
public final class SafePlay {
	/** @param since the {@link #VERSION} it was added in */
	private record Risky(String key, Predicate<SkyToolsConfig> on, BiConsumer<SkyToolsConfig, Boolean> set, int since) {
		Risky(String key, Predicate<SkyToolsConfig> on, BiConsumer<SkyToolsConfig, Boolean> set) {
			this(key, on, set, 0);
		}
	}

	/** Raise this when adding a setting below, and give the setting the new number. */
	private static final int VERSION = 1;

	/** Keys are saved in the settings file: don't rename them. */
	private static final List<Risky> RISKY = List.of(
			new Risky("goblinEsp", c -> c.mining.goblinEsp, (c, v) -> c.mining.goblinEsp = v),
			new Risky("commissionMobGlow", c -> c.mining.commissionMobGlow, (c, v) -> c.mining.commissionMobGlow = v),
			new Risky("corpseGlow", c -> c.mining.corpseGlow, (c, v) -> c.mining.corpseGlow = v),
			new Risky("titaniumGlow", c -> c.mining.titaniumGlow, (c, v) -> c.mining.titaniumGlow = v),
			new Risky("enderNodeEsp", c -> c.end.enderNodeEsp, (c, v) -> c.end.enderNodeEsp = v),
			new Risky("starredMobsThroughWalls", c -> c.dungeons.starredMobsThroughWalls, (c, v) -> c.dungeons.starredMobsThroughWalls = v),
			new Risky("minibossEsp", c -> c.slayer.minibossEsp, (c, v) -> c.slayer.minibossEsp = v),
			new Risky("highlightBoss", c -> c.slayer.highlightBoss, (c, v) -> c.slayer.highlightBoss = v),
			new Risky("beaconLine", c -> c.slayer.beaconLine, (c, v) -> c.slayer.beaconLine = v, 1),
			new Risky("headLine", c -> c.slayer.headLine, (c, v) -> c.slayer.headLine = v, 1),
			new Risky("rareGlow", c -> c.fishing.rareGlow, (c, v) -> c.fishing.rareGlow = v),
			new Risky("pestHighlight", c -> c.farming.pestHighlight, (c, v) -> c.farming.pestHighlight = v),
			new Risky("trapperGlow", c -> c.farming.trapperGlow, (c, v) -> c.farming.trapperGlow = v),
			new Risky("trapperNoBlindness", c -> c.farming.trapperNoBlindness, (c, v) -> c.farming.trapperNoBlindness = v),
			new Risky("huntingGlow", c -> c.hunting.glow, (c, v) -> c.hunting.glow = v),
			new Risky("mobHighlights", c -> c.misc.mobHighlights, (c, v) -> c.misc.mobHighlights = v));

	private SafePlay() {}

	/** On, and nothing it covers has been turned back on by hand since. */
	public static boolean isOn(SkyToolsConfig c) {
		return c.misc.playItSafe && RISKY.stream().noneMatch(r -> r.on.test(c));
	}

	public static void set(SkyToolsConfig c, boolean on) {
		for (Risky r : RISKY) {
			if (on && r.on.test(c)) {
				turnOff(c, r);
			} else if (!on && c.misc.playItSafeTurnedOff.contains(r.key)) {
				r.set.accept(c, true);
			}
		}
		if (!on) c.misc.playItSafeTurnedOff.clear();
		c.misc.playItSafe = on;
		c.misc.playItSafeVersion = VERSION;
	}

	private static void turnOff(SkyToolsConfig c, Risky r) {
		if (!c.misc.playItSafeTurnedOff.contains(r.key)) c.misc.playItSafeTurnedOff.add(r.key);
		r.set.accept(c, false);
	}

	/** After loading: settings that are newer than the saved config start turned off if "Play it safe" is on. Public for the self-test. */
	public static void update(SkyToolsConfig c) {
		if (c.misc.playItSafe) for (Risky r : RISKY) if (r.since > c.misc.playItSafeVersion && r.on.test(c)) turnOff(c, r);
		c.misc.playItSafeVersion = VERSION;
	}
}
