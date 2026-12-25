package com.sbrat.feature.fishing;

import com.sbrat.feature.fishing.FishTrail.State;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FishTrailTest {
	/** One step of a fish at {@code dist} blocks and {@code angle} from (cx, cz): two particles flying off to its sides. */
	private static void step(FishTrail t, double cx, double cz, double dist, double angle, long now) {
		double sin = Math.sin(angle), cos = Math.cos(angle);
		t.add(cx + sin * dist, cz + cos * dist, cos * 0.04, -sin * 0.04, now);
		t.add(cx + sin * dist, cz + cos * dist, -cos * 0.04, sin * 0.04, now);
	}

	/** Swims from 4 blocks away with a wandering angle; returns the distance at which it first says BITING. */
	private static double swim(double perTick) {
		FishTrail t = new FishTrail();
		double angle = 1;
		int tick = 0;
		for (double d = 4; d > 0; d -= perTick, tick++) {
			angle += Math.sin(tick) * 0.1;
			step(t, 0, 0, d, angle, tick * 50L);
			State s = t.state(tick * 50L);
			if (s == State.BITING) return d;
			if (tick >= 3) assertEquals(State.COMING, s, "at " + d);
		}
		return -1;
	}

	@Test
	void waterFishComesThenBites() {
		assertEquals(0.2, swim(0.1), 0.051);
	}

	@Test
	void slowerLavaFishToo() {
		assertEquals(0.06, swim(0.03), 0.031);
	}

	@Test
	void bitesEvenIfTheLastStepsNeverArrive() {
		FishTrail t = new FishTrail();
		for (int i = 0; i <= 25; i++) step(t, 0, 0, 1.4 - i * 0.05, 0, i * 50L);
		assertEquals(State.COMING, t.state(1250));
		assertEquals(State.BITING, t.state(1350));
	}

	@Test
	void ignoresFishGoingToAnotherBobber() {
		FishTrail t = new FishTrail();
		for (int i = 0; i < 40; i++) {
			step(t, 1, 0.5, 4 - i * 0.1, 0.3, i * 50L);
			assertEquals(State.NONE, t.state(i * 50L));
		}
	}

	@Test
	void anotherFishDoesNotBreakYours() {
		FishTrail t = new FishTrail();
		for (int i = 0; i < 30; i++) {
			step(t, 1, 0.5, 4 - i * 0.1, 0.3, i * 50L);
			step(t, 0, 0, 4 - i * 0.1, 2, i * 50L);
		}
		assertEquals(State.COMING, t.state(1450));
	}

	@Test
	void forgetsAFishThatStops() {
		FishTrail t = new FishTrail();
		for (int i = 0; i < 10; i++) step(t, 0, 0, 4 - i * 0.1, 0, i * 50L);
		assertEquals(State.COMING, t.state(450));
		assertEquals(State.NONE, t.state(450 + FishTrail.LOST_MS + 1));
	}
}
