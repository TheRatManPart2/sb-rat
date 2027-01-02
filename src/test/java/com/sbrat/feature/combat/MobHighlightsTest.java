package com.sbrat.feature.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobHighlightsTest {
	private static final String VOIDGLOOM = "Voidgloom Seraph";

	@Test
	void questMobsStayPlainOnAVoidgloomQuest() {
		// by the mob's own name, so a list entry like "Extremist" or "Voidling" can't bring them back
		assertTrue(MobHighlights.slayerFodder("[lv100] voidling extremist 8m❤", VOIDGLOOM));
		assertTrue(MobHighlights.slayerFodder("[lv85] voidling fanatic 750k❤", VOIDGLOOM));
		assertTrue(MobHighlights.slayerFodder("[lv50] enderman 9,000❤", VOIDGLOOM));
		assertTrue(MobHighlights.slayerFodder("[lv55] zealot 13,000❤", VOIDGLOOM));
		assertTrue(MobHighlights.slayerFodder("[lv100] zealot bruiser 65,000❤", VOIDGLOOM));
	}

	@Test
	void theyGlowOtherwise() {
		assertFalse(MobHighlights.slayerFodder("[lv100] voidling extremist 8m❤", ""));
		assertFalse(MobHighlights.slayerFodder("[lv55] zealot 13,000❤", "Revenant Horror"));
	}

	@Test
	void specialOnesAndOtherMobsAlwaysGlow() {
		assertFalse(MobHighlights.slayerFodder("[lv55] special zealot 2,000❤", VOIDGLOOM));
		assertFalse(MobHighlights.slayerFodder("voidling devotee 7.5m❤", VOIDGLOOM));
		assertFalse(MobHighlights.slayerFodder("[lv100] arachne's keeper", VOIDGLOOM));
	}
}
