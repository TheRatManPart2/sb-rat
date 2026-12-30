package com.sbrat.util;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PerTickTest {
	@Test
	void worksItOutOnceATick() {
		AtomicInteger runs = new AtomicInteger();
		PerTick<Integer> value = new PerTick<>(runs::incrementAndGet);
		assertEquals(0, runs.get(), "nothing asked for it yet");
		assertEquals(1, value.get());
		assertEquals(1, value.get());
		ClientTicks.next();
		assertEquals(2, value.get());
		assertEquals(2, value.get());
	}

	@Test
	void anErrorIsTriedAgain() {
		AtomicInteger runs = new AtomicInteger();
		PerTick<String> value = new PerTick<>(() -> {
			if (runs.incrementAndGet() == 1) throw new IllegalStateException("not loaded yet");
			return "ok";
		});
		assertThrows(IllegalStateException.class, value::get);
		assertEquals("ok", value.get());
	}
}
