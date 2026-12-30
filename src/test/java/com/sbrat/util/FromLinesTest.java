package com.sbrat.util;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class FromLinesTest {
	@Test
	void readsAListOnce() {
		AtomicInteger runs = new AtomicInteger();
		FromLines<String> first = new FromLines<>(lines -> {
			runs.incrementAndGet();
			return lines.isEmpty() ? null : lines.get(0);
		});
		List<String> a = List.of("Purse: 1"), b = List.of("Purse: 2");
		assertEquals("Purse: 1", first.of(a));
		assertEquals("Purse: 1", first.of(a));
		assertEquals(1, runs.get());
		assertEquals("Purse: 2", first.of(b));
		assertNull(first.of(List.of()));
		assertEquals(3, runs.get());
	}
}
