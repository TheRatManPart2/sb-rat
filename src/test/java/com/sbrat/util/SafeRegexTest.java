package com.sbrat.util;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import static org.junit.jupiter.api.Assertions.*;

class SafeRegexTest {
	@Test
	void normalPatternsWorkAndKeepGroups() {
		Pattern p = SafeRegex.compile("^Party > (\\w+): (.+)$");
		Matcher m = SafeRegex.matcher(p, "Party > Bob: hello there");
		assertTrue(SafeRegex.find(m));
		assertEquals("Bob", m.group(1));
		assertEquals("hello there", m.group(2));
		assertFalse(SafeRegex.find(p, "Guild > Bob: hi"));
	}

	@Test
	void catastrophicPatternGivesUpInsteadOfFreezing() {
		List<String> slow = new ArrayList<>();
		SafeRegex.onSlowPattern(slow::add);
		Pattern evil = SafeRegex.compile("(.*a){20}c");
		String crafted = "a".repeat(40); // would take far longer than any test timeout
		long start = System.nanoTime();
		assertFalse(SafeRegex.find(evil, crafted));
		assertTrue(System.nanoTime() - start < 2_000_000_000L, "should stop after its time budget");
		assertEquals(List.of("(.*a){20}c"), slow);
		assertFalse(SafeRegex.find(evil, crafted)); // reported only once
		assertEquals(1, slow.size());
		SafeRegex.onSlowPattern(null);
	}

	@Test
	void overlongPatternsAreRefused() {
		assertThrows(PatternSyntaxException.class, () -> SafeRegex.compile("a".repeat(SafeRegex.MAX_PATTERN_LENGTH + 1)));
	}
}
