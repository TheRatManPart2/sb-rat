package com.sbrat.feature.slayer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BeaconTrackerTest {
	private static final Vec3 MY_BOSS = new Vec3(0, 60, 0), OTHER_BOSS = new Vec3(4, 60, 0);
	private final BeaconTracker t = new BeaconTracker();

	private void hold(int from, int to) {
		for (int i = from; i < to; i++) {
			t.boss(i, MY_BOSS, true);
			t.update(i, false);
		}
	}

	@Test
	void followsYourBeaconFromThrowToBlockToBroken() {
		hold(0, 40);
		assertTrue(t.holding());
		t.boss(40, MY_BOSS, false);
		t.fly(40, 7, new Vec3(0, 62, 0));
		t.update(40, false);
		assertEquals(List.of(7), t.inAir());
		assertTrue(t.takeNew());
		t.fly(50, 7, new Vec3(8, 61, 0));
		BlockPos block = new BlockPos(9, 60, 0);
		t.land(51, block, 1000);
		t.update(51, false);
		assertTrue(t.inAir().isEmpty());
		assertEquals(block, t.landed().get(0).pos());
		assertEquals(3000, t.landed().get(0).left(3000));
		assertFalse(t.takeNew()); // one alert per beacon
		t.gone(block);
		assertTrue(t.landed().isEmpty());
	}

	@Test
	void anotherPlayersBeaconIsNotYours() {
		t.boss(0, MY_BOSS, false);
		t.fly(0, 9, OTHER_BOSS);
		t.update(0, false);
		t.land(5, new BlockPos(4, 60, 0), 0);
		for (int i = 5; i < 40; i++) {
			t.boss(i, MY_BOSS, false);
			t.update(i, false);
		}
		assertTrue(t.inAir().isEmpty() && t.landed().isEmpty() && t.blocks().isEmpty());
		assertFalse(t.takeNew());
	}

	@Test
	void picksTheOneThrownAtYourBossWhenTwoFlyAtOnce() {
		hold(0, 40);
		t.boss(40, MY_BOSS, false);
		t.fly(40, 9, OTHER_BOSS);
		t.fly(40, 7, new Vec3(0, 62, 0));
		t.update(40, false);
		assertEquals(List.of(7), t.inAir());
	}

	@Test
	void aBeaconAlreadyInTheAirIsNotTheOneJustThrown() {
		hold(0, 20);
		t.fly(20, 9, new Vec3(1, 62, 0)); // flew past while yours still held its own
		hold(20, 40);
		t.boss(40, MY_BOSS, false);
		t.fly(40, 9, new Vec3(3, 62, 0));
		t.update(40, false);
		assertTrue(t.inAir().isEmpty());
		t.fly(42, 7, new Vec3(0, 62, 0)); // shows up two ticks late
		t.update(42, false);
		assertEquals(List.of(7), t.inAir());
	}

	@Test
	void everyBeaconIsYoursWhenNobodyElseFightsOne() {
		t.bossGone();
		t.land(3, new BlockPos(30, 60, 0), 0);
		t.update(3, true);
		assertEquals(1, t.landed().size());
		assertTrue(t.takeNew());
	}

	@Test
	void aBlockNextToSomeoneElsesFreshBlockIsStillYours() {
		hold(0, 40);
		t.boss(40, MY_BOSS, false);
		t.fly(40, 7, new Vec3(0, 62, 0));
		t.fly(40, 9, new Vec3(12, 62, 0));
		t.update(40, false);
		t.fly(45, 9, new Vec3(9, 60.5, 0.5));
		t.fly(45, 7, new Vec3(6, 61, 0.5));
		t.land(45, new BlockPos(9, 60, 0), 0); // theirs
		t.update(45, false);
		t.fly(46, 7, new Vec3(7, 61, 0.5)); // drawn late: still closer to their block than to its own
		BlockPos mine = new BlockPos(10, 60, 0);
		t.land(46, mine, 0);
		t.update(46, false);
		assertEquals(List.of(mine), t.landed().stream().map(BeaconTracker.Landed::pos).toList());
	}

	@Test
	void aThrowWhileTheBossIsOutOfSightForAMomentCounts() {
		hold(0, 40);
		t.bossGone();
		assertFalse(t.holding());
		t.fly(41, 7, new Vec3(0, 62, 0));
		t.update(41, false);
		t.boss(44, new Vec3(20, 60, 0), false);
		t.update(44, false);
		t.fly(45, 7, new Vec3(2, 62, 0));
		t.update(45, false);
		assertEquals(List.of(7), t.inAir());
	}
}
