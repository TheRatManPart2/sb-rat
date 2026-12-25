package com.sbrat.feature.fishing;

import com.sbrat.feature.fishing.FishingWatch.Alert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FishingWatchTest {
	private final FishingWatch watch = new FishingWatch();
	private long now;
	private int bobber;
	private boolean inFluid, grabbed, bite, coming, full, hurt, steering, fluidNearby;
	private double bobberX, x;

	@BeforeEach
	void start() {
		now = 1_000_000;
		bobber = 1;
		inFluid = true;
	}

	private List<Alert> run(double seconds) {
		List<Alert> out = new ArrayList<>();
		int ticks = (int) Math.round(seconds * 20);
		for (int i = 0; i < ticks; i++) {
			now += 50;
			out.addAll(watch.tick(new FishingWatch.Tick(now, bobber, inFluid, bobberX, 0, 0, grabbed, bite, coming, full, hurt, steering, x, 0, 0),
					40, () -> fluidNearby));
		}
		return out;
	}

	@Test
	void quietWhenAllIsWell() {
		assertEquals(List.of(), run(39));
	}

	@Test
	void noBiteOncePerWait() {
		assertEquals(List.of(Alert.NO_BITE), run(100));
		bite = true;
		run(0.5);
		bite = false;
		assertEquals(List.of(), run(39));
		assertEquals(List.of(Alert.NO_BITE), run(3));
	}

	@Test
	void noBiteWaitsForAFishOnItsWay() {
		coming = true;
		assertEquals(List.of(), run(45));
	}

	@Test
	void fullInventoryOnceAMinute() {
		run(1);
		full = true;
		assertEquals(List.of(Alert.INVENTORY_FULL), run(30));
		full = false;
		run(1);
		full = true;
		assertEquals(List.of(Alert.INVENTORY_FULL), run(1));
	}

	@Test
	void fullInventoryOnlyWhileFishing() {
		bobber = -1;
		inFluid = false;
		full = true;
		assertEquals(List.of(), run(100));
	}

	@Test
	void badCastOnceNearWaterOrAfterFishing() {
		inFluid = false;
		assertEquals(List.of(), run(5)); // a rod used away from any water
		bobber = 2;
		fluidNearby = true;
		assertEquals(List.of(Alert.BAD_CAST), run(5));
		fluidNearby = false;
		bobber = 3;
		inFluid = true;
		run(5);
		bobber = 4;
		inFluid = false;
		assertEquals(List.of(Alert.BAD_CAST), run(5));
	}

	@Test
	void flyingBobberIsNotABadCast() {
		inFluid = false;
		fluidNearby = true;
		for (int i = 0; i < 60; i++) {
			bobberX += 0.5;
			assertEquals(List.of(), run(0.05));
		}
	}

	@Test
	void stuckToAMob() {
		run(1);
		bobber = 2;
		inFluid = false;
		grabbed = true;
		assertEquals(List.of(Alert.HOOKED_SOMETHING), run(3));
	}

	@Test
	void hitWhileFishing() {
		run(1);
		hurt = true;
		assertEquals(List.of(Alert.HURT), run(10));
	}

	@Test
	void movedOnlyWhenYouDidNotWalk() {
		run(2);
		steering = true;
		x = 5;
		assertEquals(List.of(), run(1));
		steering = false;
		x = 5.5; // the slide after letting go
		assertEquals(List.of(), run(2));
		x = 9;
		assertEquals(List.of(Alert.MOVED), run(2));
	}
}
