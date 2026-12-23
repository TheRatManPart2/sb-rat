package com.sbrat.feature.dungeon;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LividRevealTest {
	private static final String INTRO = "[BOSS] Livid: Welcome, you've arrived right on time. I am Livid, the Master of Shadows.";

	private static boolean ticks(LividReveal r, String wool, boolean blind, int count) {
		boolean out = false;
		for (int i = 0; i < count; i++) out = r.tick(wool, blind);
		return out;
	}

	@Test
	void redBeforeTheFightIsNotAnAnswer() {
		LividReveal r = new LividReveal();
		assertFalse(ticks(r, "red_wool", false, 500));
		assertFalse(ticks(r, "red_wool", true, 500)); // blinded by something in the clear
		r.onChat(INTRO);
		assertFalse(ticks(r, "red_wool", false, 500));
	}

	@Test
	void namesTheRealOneAfterTheSwap() {
		LividReveal r = new LividReveal();
		r.onChat(INTRO);
		assertFalse(ticks(r, "red_wool", true, 10));
		assertFalse(ticks(r, "lime_wool", true, LividReveal.SETTLE_TICKS));
		assertTrue(r.tick("lime_wool", false));
		assertTrue(r.tick("blue_wool", false)); // later color changes count at once
	}

	@Test
	void redCanStillBeTheRealOne() {
		LividReveal r = new LividReveal();
		r.onChat(INTRO);
		assertTrue(ticks(r, "red_wool", true, LividReveal.SETTLE_TICKS + 1));
	}

	@Test
	void resetForgetsTheLastRun() {
		LividReveal r = new LividReveal();
		r.onChat(INTRO);
		assertTrue(ticks(r, "red_wool", true, LividReveal.SETTLE_TICKS + 1));
		r.reset();
		assertFalse(ticks(r, "red_wool", false, 100));
	}

	@Test
	void readsLividLines() {
		assertTrue(LividReveal.isLividLine(INTRO));
		assertTrue(LividReveal.isLividLine("[BOSS] Hockey Livid: hello"));
		assertFalse(LividReveal.isLividLine("[BOSS] The Watcher: Livid: no"));
		assertFalse(LividReveal.isLividLine("Party > Bob: Livid: hi"));
	}
}
