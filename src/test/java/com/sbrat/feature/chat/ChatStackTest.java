package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatStackTest {
	@Test
	void key() {
		assertEquals("You don't have enough mana!", ChatStack.key("  You don't have enough mana! "));
		assertNull(ChatStack.key(""));
		assertNull(ChatStack.key("   "));
		assertNull(ChatStack.key(null));
	}

	@Test
	void suffix() {
		assertEquals("", ChatStack.suffix(1));
		assertEquals(" (x2)", ChatStack.suffix(2));
		assertEquals(" (x37)", ChatStack.suffix(37));
	}

	@Test
	void clampHistory() {
		assertEquals(100, ChatStack.clampHistory(0));
		assertEquals(1000, ChatStack.clampHistory(1000));
		assertEquals(5000, ChatStack.clampHistory(99999));
	}
}
