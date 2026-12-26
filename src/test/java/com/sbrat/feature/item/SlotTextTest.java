package com.sbrat.feature.item;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SlotTextTest {
	@Test
	void petLevelWithAndWithoutStar() {
		assertEquals("1", SlotText.petLevel("[Lvl 1] Rat"));
		assertEquals("100", SlotText.petLevel("⭐ [Lvl 100] Wolf"));
		assertEquals("200", SlotText.petLevel("⭐[Lvl 200] Golden Dragon ✦"));
		assertEquals("87", SlotText.petLevel("✯ [Lvl 87] Enderman"));
	}

	@Test
	void otherNamesHaveNoPetLevel() {
		assertEquals("", SlotText.petLevel("Wolf"));
		assertEquals("", SlotText.petLevel("⭐ Wolf"));
		assertEquals("", SlotText.petLevel("Pet [Lvl 5] Wolf"));
	}
}
