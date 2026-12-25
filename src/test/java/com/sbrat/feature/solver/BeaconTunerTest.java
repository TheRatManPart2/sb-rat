package com.sbrat.feature.solver;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BeaconTunerTest {
	@Test
	void shortestWayRound() {
		assertEquals(0, BeaconTuner.clicks(4, 4, 13));
		assertEquals(3, BeaconTuner.clicks(12, 2, 13));
		assertEquals(-2, BeaconTuner.clicks(1, 12, 13));
		assertEquals(-1, BeaconTuner.clicks(0, 2, 3));
		assertEquals(2, BeaconTuner.clicks(1, 3, 5));
	}

	@Test
	void speedFromTicks() {
		int[] ticks = {50, 40, 30, 20, 10};
		for (int i = 0; i < ticks.length; i++) {
			assertEquals(i + 1, BeaconTuner.speedOf(ticks[i]));
			assertEquals(i + 1, BeaconTuner.speedOf(ticks[i] - 1));
			assertEquals(i + 1, BeaconTuner.speedOf(ticks[i] + 4));
		}
		assertEquals(0, BeaconTuner.speedOf(0));
		assertEquals(0, BeaconTuner.speedOf(200));
	}

	@Test
	void oneLaggyMoveIsIgnored() {
		assertEquals(0, BeaconTuner.typical(List.of()));
		assertEquals(20, BeaconTuner.typical(List.of(20, 45, 20)));
	}

	@Test
	void readsYourSettings() {
		assertEquals(3, BeaconTuner.speedFrom(List.of("Changes how fast it goes.", "", "Current Speed: 3")));
		assertEquals(0, BeaconTuner.speedFrom(List.of("Click to change!")));
		assertEquals(2, BeaconTuner.pitchFrom(List.of("", "Current Pitch: High", "Click to change!")));
		assertEquals(-1, BeaconTuner.pitchFrom(List.of("Click to change!")));
		assertEquals(0, BeaconTuner.pitchIndex(0.0952381f));
		assertEquals(-1, BeaconTuner.pitchIndex(1f));
	}
}
