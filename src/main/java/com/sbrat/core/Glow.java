package com.sbrat.core;

import net.minecraft.world.entity.Entity;

/** Which entities SB-Rat makes glow, and in what color (-1 = leave alone). Used by the glow mixins. */
public final class Glow {
	private Glow() {}

	public static int color(Entity e) {
		int c = com.sbrat.feature.hunting.Hunting.glowColor(e);
		if (c != -1) return c;
		c = com.sbrat.feature.crimson.Dojo.glowColor(e);
		if (c != -1) return c;
		c = com.sbrat.feature.events.Carnival.glowColor(e);
		if (c != -1) return c;
		c = com.sbrat.feature.farming.Trapper.glowColor(e);
		if (c != -1) return c;
		c = com.sbrat.feature.fishing.SeaCreatures.glowColor(e);
		if (c != -1) return c;
		return com.sbrat.feature.combat.MobHighlights.glowColor(e);
	}
}
