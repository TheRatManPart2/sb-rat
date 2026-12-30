package com.sbrat.feature.mining;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PickobulusPreviewTest {
	@Test
	void readyUntilUsedThenReadyAgain() {
		var t = new PickobulusPreview.Tracker();
		assertTrue(t.ready(0));
		t.onChat("You used your Pickobulus Pickaxe Ability!", 1000, 50);
		assertFalse(t.ready(2000));
		assertTrue(t.lastWasPickobulus());
		t.onChat("Pickobulus is now available!", 30_000, -1);
		assertTrue(t.ready(30_000));
	}

	@Test
	void fallbackTimerAndCooldownCorrection() {
		var t = new PickobulusPreview.Tracker();
		t.onChat("You used your Pickobulus Pickaxe Ability!", 0, -1);
		assertFalse(t.ready(59_000));
		assertTrue(t.ready(60_000)); // default 60s if the "now available" line is missed
		t.onChat("Your pickaxe ability is on cooldown for 12.5s.", 100_000, -1);
		assertFalse(t.ready(112_000));
		assertTrue(t.ready(112_500));
	}

	@Test
	void otherAbilityClearsPickobulus() {
		var t = new PickobulusPreview.Tracker();
		t.onChat("Pickobulus is now available!", 0, -1);
		assertTrue(t.lastWasPickobulus());
		t.onChat("You used your Mining Speed Boost Pickaxe Ability!", 10, -1);
		assertFalse(t.lastWasPickobulus());
	}

	@Test
	void blastIsARadiusThreeSphere() {
		assertTrue(PickobulusPreview.inBlast(0, 0, 0));
		assertTrue(PickobulusPreview.inBlast(3, 0, 0));
		assertTrue(PickobulusPreview.inBlast(2, 2, 0));
		assertFalse(PickobulusPreview.inBlast(2, 2, 2));
		assertFalse(PickobulusPreview.inBlast(4, 0, 0));
	}

	@Test
	void loreChecks() {
		List<String> drill = List.of("Ability: Pickobulus  RIGHT CLICK", "Cooldown: 50s", "", "LEGENDARY DRILL");
		assertTrue(PickobulusPreview.isMiningTool(drill));
		assertTrue(PickobulusPreview.namesPickobulus(drill));
		assertEquals(50, PickobulusPreview.loreCooldown(drill));
		assertFalse(PickobulusPreview.isMiningTool(List.of("Ability: Instant Transmission", "LEGENDARY SWORD")));
		assertTrue(PickobulusPreview.isMiningTool(List.of("RARE PICKAXE", "")));
		assertTrue(PickobulusPreview.isMiningTool(List.of("a LEGENDARY DRILL a")), "recombobulated");
	}
}
