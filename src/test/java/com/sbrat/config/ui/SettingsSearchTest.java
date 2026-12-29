package com.sbrat.config.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsSearchTest {
	private static int score(String query, String name, String desc, String section, String category) {
		return SettingsSearch.score(SettingsSearch.words(query), false, name, desc, section, category);
	}

	@Test
	void namesBeatSectionsBeatDescriptions() {
		int name = score("slayer", "Slayer alerts", "", "Alerts", "Misc");
		int section = score("slayer", "Miniboss ESP", "", "Slayer", "Skills");
		int desc = score("slayer", "Boss dialogue", "Hides slayer bosses' lines.", "Spam filter", "Chat");
		assertTrue(name > section && section > desc && desc > 0);
	}

	@Test
	void everyWordCountsInAnyOrder() {
		assertTrue(score("miniboss slayer", "Miniboss ESP", "", "Slayer", "Skills") > 0);
		assertEquals(0, score("miniboss fishing", "Miniboss ESP", "", "Slayer", "Skills"));
		assertEquals(0, score("  ", "Miniboss ESP", "", "Slayer", "Skills"));
	}

	@Test
	void shortWordsOnlyMatchTheStart() {
		assertEquals(0, score("ah", "Sell hint", "That one", "Bazaar", "Prices"));
		assertTrue(score("ah", "Auction details", "", "Auction house", "Prices") > 0);
	}

	@Test
	void typosOnlyWhenAsked() {
		var words = SettingsSearch.words("salyer");
		assertEquals(0, SettingsSearch.score(words, false, "Miniboss ESP", "", "Slayer", "Skills"));
		assertTrue(SettingsSearch.score(words, true, "Miniboss ESP", "", "Slayer", "Skills") > 0);
		assertTrue(SettingsSearch.nearlyIn("scorebord", "custom scoreboard"));
		assertFalse(SettingsSearch.nearlyIn("zoom", "slayer"));
	}

	@Test
	void distances() {
		assertEquals(0, SettingsSearch.distance("pets", "pets"));
		assertEquals(1, SettingsSearch.distance("salyer", "slayer"));
		assertEquals(1, SettingsSearch.distance("pet", "pets"));
	}
}
