package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.*;

class ChatFitTest {
	/** Every drawn character is 1 pixel; § codes are 0. */
	private static final ToIntFunction<List<ChatFit.Seg<Boolean>>> WIDTH = line -> {
		int w = 0;
		for (ChatFit.Seg<Boolean> s : line) {
			String t = s.text();
			for (int i = 0; i < t.length(); i++) {
				if (t.charAt(i) == '§' && i + 1 < t.length()) i++;
				else w++;
			}
		}
		return w;
	};

	private static List<ChatFit.Seg<Boolean>> line(String... texts) {
		return java.util.Arrays.stream(texts).map(t -> new ChatFit.Seg<>(t, false)).toList();
	}

	private static String text(List<ChatFit.Seg<Boolean>> line) {
		StringBuilder b = new StringBuilder();
		for (ChatFit.Seg<Boolean> s : line) b.append(s.text());
		return b.toString();
	}

	private static List<ChatFit.Seg<Boolean>> fit(List<ChatFit.Seg<Boolean>> line, int max) {
		return ChatFit.fitLine(line, max, WIDTH, b -> b);
	}

	@Test
	void fittingLineIsUntouched() {
		var l = line("§a----------");
		assertSame(l, fit(l, 20));
	}

	@Test
	void separatorIsCut() {
		var l = line("§a§l", "-".repeat(40));
		assertEquals("§a§l" + "-".repeat(30), text(fit(l, 30)));
	}

	@Test
	void struckSpacesSeparatorIsCut() {
		assertEquals("§9§m" + " ".repeat(25), text(fit(line("§9§m" + " ".repeat(40)), 25)));
		var struck = List.of(new ChatFit.Seg<>(" ".repeat(40), true));
		assertEquals(25, WIDTH.applyAsInt(ChatFit.fitLine(struck, 25, WIDTH, b -> b)));
	}

	@Test
	void centeredLineLosesLeadingSpaces() {
		var out = fit(line("          §6Mage Reputation"), 20);
		assertEquals("     §6Mage Reputation", text(out));
	}

	@Test
	void gapShrinksBeforeOtherSpaces() {
		var out = fit(line("  §dNeutral", "                    ", "§dFriendly"), 25);
		assertEquals(25, WIDTH.applyAsInt(out));
		assertTrue(text(out).startsWith("  §dNeutral"));
		assertTrue(text(out).endsWith("§dFriendly"));
	}

	@Test
	void textThatCantFitIsLeftToWrap() {
		var out = fit(line("You earned 25 Mage Reputation."), 10);
		assertEquals("You earned 25 Mage Reputation.", text(out));
	}

	@Test
	void shortDashesAreNotASeparator() {
		// "a - b" in normal chat must never be cut, only its spaces squeezed.
		var out = fit(line("a  -  b  -  c"), 9);
		assertEquals("a - b - c", text(out));
	}

	@Test
	void activeCodes() {
		assertEquals("§a§l", ChatFit.activeCodes("§c§ohi §a§lthere"));
		assertEquals("", ChatFit.activeCodes("§atext§r"));
		assertEquals("", ChatFit.activeCodes("plain"));
	}
}
