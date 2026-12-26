package com.sbrat.feature.slayer;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinibossMemoryTest {
	private static final String CHAMPION = "Revenant Champion";
	private static final Vec3 MOB = new Vec3(0, 60, 0);
	private static final Vec3 NEAR = new Vec3(5, 60, 0);
	private static final Vec3 FAR = new Vec3(70, 60, 0);

	/** A miniboss next to you in the Crypts that you then walked away from. */
	private static MinibossMemory left() {
		MinibossMemory m = new MinibossMemory();
		assertTrue(m.isNew("m1A", 1, CHAMPION, MOB));
		m.see(1, CHAMPION, MOB, NEAR, "Crypts", 0);
		m.update(Set.of(1), NEAR, 0);
		m.update(Set.of(), FAR, 1000);
		return m;
	}

	@Test
	void comingBackIsNotNew() {
		MinibossMemory m = left();
		assertFalse(m.isNew("m1A", 1, CHAMPION, MOB));
		m.newWorld(); // warped away and back
		assertFalse(m.isNew("m1A", 1, CHAMPION, MOB));
	}

	@Test
	void comingBackUnderAnotherIdIsNotNew() {
		MinibossMemory m = left();
		assertFalse(m.isNew("m1A", 9, CHAMPION, new Vec3(4, 60, 0)));
		assertFalse(m.isNew("m1A", 9, CHAMPION, new Vec3(4, 60, 0)));
	}

	@Test
	void otherMinibossesAreNew() {
		MinibossMemory m = left();
		assertTrue(m.isNew("m1A", 2, CHAMPION, new Vec3(30, 60, 0)));
		assertTrue(m.isNew("m1A", 3, "Deformed Revenant", MOB));
		assertTrue(m.isNew("m2B", 1, "Deformed Revenant", MOB)); // ids start over on another server
	}

	@Test
	void nextOneAtTheSameSpotIsNew() {
		MinibossMemory m = new MinibossMemory();
		m.isNew("m1A", 1, CHAMPION, MOB);
		m.see(1, CHAMPION, MOB, NEAR, "Crypts", 0);
		m.update(Set.of(), NEAR, 250); // killed next to you
		assertTrue(m.isNew("m1A", 2, CHAMPION, MOB));
	}

	@Test
	void markedInItsAreaOnly() {
		MinibossMemory m = left();
		assertEquals(List.of(new MinibossMemory.LastSeen(CHAMPION, MOB)), m.lastSeen("Crypts"));
		assertTrue(m.lastSeen("Graveyard").isEmpty());
	}

	@Test
	void areaIsWhereYouWereClosest() {
		MinibossMemory m = new MinibossMemory();
		m.see(1, CHAMPION, MOB, NEAR, "Crypts", 0);
		m.see(1, CHAMPION, MOB, new Vec3(40, 60, 0), "Graveyard", 500);
		m.update(Set.of(), FAR, 1000);
		assertEquals(1, m.lastSeen("Crypts").size());
		assertTrue(m.lastSeen("Graveyard").isEmpty());
	}

	@Test
	void markGoesAway() {
		MinibossMemory dead = new MinibossMemory();
		dead.see(1, CHAMPION, MOB, NEAR, "Crypts", 0);
		dead.update(Set.of(), NEAR, 250);
		dead.update(Set.of(), FAR, 500);
		assertTrue(dead.lastSeen("Crypts").isEmpty());

		MinibossMemory back = left();
		back.update(Set.of(), NEAR, 2000);
		assertTrue(back.lastSeen("Crypts").isEmpty());
		back.update(Set.of(), NEAR, 2000 + MinibossMemory.RELOAD_MS + 1);
		back.update(Set.of(), FAR, 5000);
		assertTrue(back.lastSeen("Crypts").isEmpty());

		MinibossMemory old = left();
		old.update(Set.of(), FAR, MinibossMemory.FORGET_MS + 1);
		assertTrue(old.lastSeen("Crypts").isEmpty());

		MinibossMemory visible = left();
		visible.see(1, CHAMPION, MOB, FAR, "Crypts", 2000);
		visible.update(Set.of(1), FAR, 2000);
		assertTrue(visible.lastSeen("Crypts").isEmpty()); // outlined instead
	}
}
