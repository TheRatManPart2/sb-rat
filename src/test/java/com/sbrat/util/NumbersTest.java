package com.sbrat.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NumbersTest {
	@Test
	void compactCoins() {
		assertEquals("950", Numbers.coins(950));
		assertEquals("12.3K", Numbers.coins(12_345));
		assertEquals("1.23M", Numbers.coins(1_234_567));
		assertEquals("1M", Numbers.coins(999_999));   // never "1000K"
		assertEquals("1K", Numbers.coins(999.96));
		assertEquals("-2.5B", Numbers.coins(-2.5e9));
		assertEquals("?", Numbers.coins(Double.NaN));
	}

	@Test
	void parsing() {
		assertEquals(1234.5, Numbers.parse("1,234.5"), 1e-9);
		assertEquals(1200, Numbers.parse("1.2k"), 1e-9);
		assertEquals(4e9, Numbers.parse("4B"), 1e-3);
		assertTrue(Double.isNaN(Numbers.parse("")));
		assertTrue(Double.isNaN(Numbers.parse("k")));
		assertTrue(Double.isNaN(Numbers.parse(null)));
	}

	@Test
	void romanAndLevels() {
		assertEquals(14, Numbers.roman("XIV"));
		assertEquals(7, Numbers.roman("VII"));
		assertEquals(-1, Numbers.roman("ABC"));
		assertEquals(12, Numbers.level("12"));
		assertEquals(4, Numbers.level("IV"));
		assertEquals(-1, Numbers.level(""));
	}

	@Test
	void durations() {
		assertEquals("45s", Numbers.duration(45_000));
		assertEquals("2m 05s", Numbers.duration(125_000));
		assertEquals("1h 01m", Numbers.duration(3_660_000));
		assertEquals("0s", Numbers.duration(-5));
	}
}
