package com.sbrat.feature.misc;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RemindersTest {
	@Test
	void oldCancelButtonsFindTheirOwnReminder() {
		List<String> texts = List.of("minions", "potion", "potion");
		assertEquals(1, Reminders.find(texts, 1, "minions"));
		assertEquals(3, Reminders.find(texts, 3, "potion"));
		assertEquals(1, Reminders.find(texts, 2, "minions")); // it moved up
		assertEquals(-1, Reminders.find(texts, 1, "gone"));
		assertEquals(2, Reminders.find(texts, 9, "potion"));
	}
}
