package com.sbrat.feature.misc;

import com.sbrat.core.RecentErrors;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BugReportTest {
	@Test
	void layout() {
		String r = BugReport.build(List.of("SB-Rat 1.0.0"), List.of("Items > Tools > Item lock: off"),
				List.of(new RecentErrors.Entry("HUD box pet failed: NullPointerException", List.of("com.sbrat.A.b:1"), 3, 0)), 120_000);
		assertEquals("""
				```
				SB-Rat bug report
				SB-Rat 1.0.0

				Changed settings (1)
				- Items > Tools > Item lock: off

				Recent errors (1)
				- HUD box pet failed: NullPointerException [3 times, last 2 min ago]
				    at com.sbrat.A.b:1
				```
				""", r);
	}

	@Test
	void longSettingListsAreCut() {
		assertTrue(BugReport.build(List.of(), Collections.nCopies(100, "x"), List.of(), 0).contains("- and 20 more\n"));
	}

	@Test
	void placesDontSayWhoseIslandItIs() {
		assertEquals("a player's island", BugReport.place("Bob's Island"));
		assertEquals("Jerry's Workshop", BugReport.place("Jerry's Workshop"));
		assertEquals("Private Island", BugReport.place("Private Island"));
		assertEquals("place unknown", BugReport.place(""));
	}

	@Test
	void systems() {
		assertEquals("Windows", BugReport.system("Windows 11"));
		assertEquals("macOS", BugReport.system("Mac OS X"));
		assertEquals("Linux", BugReport.system("Linux"));
	}
}
