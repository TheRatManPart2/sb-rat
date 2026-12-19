package com.sbrat.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CalcTest {
	@Test
	void suffixesAndPrecedence() {
		assertEquals(1.5e6 * 64 - 20e3, Calc.eval("1.5m * 64 - 20k"), 1e-6);
		assertEquals(14, Calc.eval("2 + 3 * 4"), 1e-9);
		assertEquals(20, Calc.eval("(2 + 3) * 4"), 1e-9);
		assertEquals(512, Calc.eval("2 ^ 3 ^ 2"), 1e-9); // right-associative
		assertEquals(-4, Calc.eval("-2 * 2"), 1e-9);
		assertEquals(1_234_567, Calc.eval("1,234,567"), 1e-9);
		assertEquals(2e9, Calc.eval("2B"), 1e-3);
		assertEquals(3e6, Calc.eval("(1.5)m * 2"), 1e-6);
		assertEquals(12, Calc.eval("3x4"), 1e-9);
	}

	@Test
	void badInputThrows() {
		assertThrows(IllegalArgumentException.class, () -> Calc.eval("2 +"));
		assertThrows(IllegalArgumentException.class, () -> Calc.eval("(2"));
		assertThrows(IllegalArgumentException.class, () -> Calc.eval("abc"));
		assertThrows(IllegalArgumentException.class, () -> Calc.eval(""));
	}

	@Test
	void hugeInputIsRefusedNotACrash() {
		assertThrows(IllegalArgumentException.class, () -> Calc.eval("(".repeat(100_000) + "1" + ")".repeat(100_000)));
		assertThrows(IllegalArgumentException.class, () -> Calc.eval("-".repeat(100_000) + "1"));
		assertEquals(1, Calc.eval("(".repeat(100) + "1" + ")".repeat(100)), 1e-9);
	}
}
