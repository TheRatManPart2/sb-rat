package com.sbrat.feature.solver;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sbrat.feature.solver.CommunityShop.State.MAXED;
import static com.sbrat.feature.solver.CommunityShop.State.NONE;
import static com.sbrat.feature.solver.CommunityShop.State.UPGRADING;
import static com.sbrat.feature.solver.CommunityShop.state;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CommunityShopTest {
	@Test
	void readsTheState() {
		assertEquals(UPGRADING, state(List.of("Account Upgrade", "", "Currently upgrading!")));
		assertEquals(MAXED, state(List.of("Account Upgrade", "", "Maxed out!")));
		assertEquals(MAXED, state(List.of("MAXED OUT!")));
	}

	@Test
	void otherLinesGetNothing() {
		assertEquals(NONE, state(List.of()));
		assertEquals(NONE, state(List.of("Cost", "2,000 Bits", "Click to start upgrade!")));
		assertEquals(NONE, state(List.of("Click to claim!")));
		assertEquals(NONE, state(List.of("You already have an upgrade in progress!")));
		assertEquals(NONE, state(List.of("Max tier: 10")));
	}

	@Test
	void onlyInElizabethsMenu() {
		assertEquals(true, new CommunityShop().matches("Community Shop"));
		assertEquals(false, new CommunityShop().matches("Slayer"));
	}
}
