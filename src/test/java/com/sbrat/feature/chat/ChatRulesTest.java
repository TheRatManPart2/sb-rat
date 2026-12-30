package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatRulesTest {
	private static String fill(String template, String regex, String line) {
		Matcher m = Pattern.compile(regex).matcher(line);
		m.find();
		return ChatRules.fill(template, m);
	}

	@Test
	void putsGroupsIn() {
		assertEquals("Bob sold Pie", fill("$1 sold $2", "(\\w+) -> (\\w+)", "Bob -> Pie"));
		assertEquals("a, not $3 or $", fill("$1, not $3 or $", "(a)(b)", "ab"));
		assertEquals("a2", fill("$12", "(a)(b)", "ab"));
		assertEquals("j", fill("$10", "(a)(b)(c)(d)(e)(f)(g)(h)(i)(j)", "abcdefghij"));
		assertEquals("[]", fill("[$2]", "(a)|(b)", "a"));
	}

	@Test
	void caughtTextIsNotFilledInAgain() {
		assertEquals("x and $1", fill("$1 and $2", "(x) (\\S+)", "x $1"));
	}
}
