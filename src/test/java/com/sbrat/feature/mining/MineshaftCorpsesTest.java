package com.sbrat.feature.mining;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MineshaftCorpsesTest {
	@Test
	void corpseTypesFromHelmets() {
		assertEquals("Lapis", MineshaftCorpses.typeOf("LAPIS_ARMOR_HELMET"));
		assertEquals("Umber", MineshaftCorpses.typeOf("ARMOR_OF_YOG_HELMET"));
		assertEquals("Tungsten", MineshaftCorpses.typeOf("MINERAL_HELMET"));
		assertEquals("Vanguard", MineshaftCorpses.typeOf("VANGUARD_HELMET"));
		assertEquals("", MineshaftCorpses.typeOf("DIAMOND_HELMET"));
	}

	@Test
	void lootLine() {
		assertTrue(MineshaftCorpses.LOOT.matcher("  LAPIS CORPSE LOOT! ").matches());
		assertFalse(MineshaftCorpses.LOOT.matcher("Steve: LAPIS CORPSE LOOT!").matches());
	}
}
