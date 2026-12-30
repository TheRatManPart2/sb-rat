package com.sbrat.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TextTest {
	@Test
	void codesKeepsPlainAmpersands() {
		assertEquals("§aHi §lthere", Text.codes("&aHi &lthere"));
		assertEquals("Tom & Jerry", Text.codes("Tom & Jerry"));
		assertEquals("§6Q&§7 &", Text.codes("&6Q&&7 &"));
	}

	@Test
	void legacyCodesBefore() {
		assertEquals("", Text.legacyCodesBefore("plain text", 5));
		assertEquals("§9", Text.legacyCodesBefore("§6§lRARE DROP! §r§9Foul Flesh", 19));
		assertEquals("§9§l", Text.legacyCodesBefore("§6Hi §9§lthere", 14));
		assertEquals("", Text.legacyCodesBefore("§6Hi §rthere", 12));
		assertEquals("§6", Text.legacyCodesBefore("§6Hi", 2));
	}
}
