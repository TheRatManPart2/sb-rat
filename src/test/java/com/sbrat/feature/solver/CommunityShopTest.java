package com.sbrat.feature.solver;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sbrat.feature.solver.CommunityShop.State.MAXED;
import static com.sbrat.feature.solver.CommunityShop.State.NONE;
import static com.sbrat.feature.solver.CommunityShop.State.READY;
import static com.sbrat.feature.solver.CommunityShop.State.UPGRADING;
import static com.sbrat.feature.solver.CommunityShop.state;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CommunityShopTest {
	@Test
	void readsTheState() {
		assertEquals(UPGRADING, state("Minion Slots III", List.of("Account Upgrade", "", "Currently upgrading!")));
		assertEquals(MAXED, state("Minion Slots III", List.of("Account Upgrade", "", "Maxed out!")));
		assertEquals(MAXED, state("Minion Slots III", List.of("MAXED OUT!")));
	}

	@Test
	void otherLinesGetNothing() {
		assertEquals(NONE, state("Minion Slots III", List.of()));
		assertEquals(NONE, state("Minion Slots III", List.of("Cost", "2,000 Bits", "Click to start upgrade!")));
		assertEquals(NONE, state("Minion Slots III", List.of("You already have an upgrade in progress!")));
		assertEquals(NONE, state("Minion Slots III", List.of("Max tier: 10")));
	}

	@Test
	void runningInOtherWords() {
		for (String line : List.of("Upgrading... 3d 4h", "Time left: 3d 4h", "Time remaining: 12h", "Ready in 5h 2m", "Remaining: 1d", "Remaining: 3 hours", "3 days remaining", "3d 4h", "Ends: 4:03:02")) {
			assertEquals(UPGRADING, state("Minion Slots III", List.of("", line)), line);
			assertEquals(NONE, state("Fire Sale", List.of("", line)), line);
		}
		assertEquals(NONE, state("Island Size II", List.of("Duration: 4 days")));
		assertEquals(NONE, state("Minion Slots III", List.of("Slots remaining: 2")));
		assertEquals(NONE, state("Magic Find V", List.of("You are already upgrading something!")));
	}

	@Test
	void finishedButNotClaimed() {
		assertEquals(READY, state("Minion Slots III", List.of("", "Click to claim!")));
		assertEquals(NONE, state("Fire Sale", List.of("Click to claim!")));
		assertEquals(NONE, state("Island Size II", List.of("Duration: 1d 12h", "Click to start upgrade!")));
	}

	@Test
	void onlyInElizabethsMenu() {
		assertEquals(true, new CommunityShop().matches("Community Shop"));
		assertEquals(false, new CommunityShop().matches("Slayer"));
	}
}
