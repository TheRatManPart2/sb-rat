package com.sbrat.feature.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobHighlightsTest {
	private static final String VOIDGLOOM = "Voidgloom Seraph";

	@Test
	void questMobsStayPlainOnAVoidgloomQuest() {
		assertTrue(MobHighlights.slayerFodder("Voidling Extremist", "[lv100] voidling extremist 8m❤", VOIDGLOOM));
		assertTrue(MobHighlights.slayerFodder("Zealot", "[lv55] zealot 13,000❤", VOIDGLOOM));
	}

	@Test
	void theyGlowOtherwise() {
		assertFalse(MobHighlights.slayerFodder("Voidling Extremist", "[lv100] voidling extremist 8m❤", ""));
		assertFalse(MobHighlights.slayerFodder("Zealot", "[lv55] zealot 13,000❤", "Revenant Horror"));
	}

	@Test
	void specialOnesAndOtherNamesAlwaysGlow() {
		assertFalse(MobHighlights.slayerFodder("Special Zealot", "[lv55] special zealot 2,000❤", VOIDGLOOM));
		assertFalse(MobHighlights.slayerFodder("Zealot", "[lv55] special zealot 2,000❤", VOIDGLOOM));
		assertFalse(MobHighlights.slayerFodder("Arachne's Keeper", "[lv100] arachne's keeper", VOIDGLOOM));
	}
}
