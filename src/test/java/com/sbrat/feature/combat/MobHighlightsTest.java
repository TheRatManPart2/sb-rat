package com.sbrat.feature.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MobHighlightsTest {
	@Test
	void nothingOnTheListGlowsOnAVoidgloomQuest() {
		assertTrue(MobHighlights.quietForSlayer("Voidgloom Seraph", "combat_3"));
		assertTrue(MobHighlights.quietForSlayer("Voidgloom Seraph", "")); // just landed, island not known yet
	}

	@Test
	void theListWorksOtherwise() {
		assertFalse(MobHighlights.quietForSlayer("", "combat_3"));
		assertFalse(MobHighlights.quietForSlayer("Revenant Horror", "combat_3"));
		assertFalse(MobHighlights.quietForSlayer("Voidgloom Seraph", "hub")); // quest left open while you do something else
	}
}
