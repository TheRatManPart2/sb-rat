package com.sbrat.feature.slayer;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoidgloomTest {
	@Test
	void readsTheShieldFromTheNameTag() {
		assertEquals(94, Voidgloom.shieldHits("☠ Voidgloom Seraph IV 94 Hits"));
		assertEquals(1, Voidgloom.shieldHits("[Lv655]  Voidgloom Seraph IV 1 Hit"));
		assertEquals(0, Voidgloom.shieldHits("☠ Voidgloom Seraph IV 140M❤"));
		assertEquals(0, Voidgloom.shieldHits("☠ Voidgloom Seraph IV 99999999999 Hits"));
	}

	@Test
	void headsBelongToTheClosestFighter() {
		Vec3 me = new Vec3(0, 0, 0), other = new Vec3(10, 0, 0);
		assertTrue(Voidgloom.closest(new Vec3(3, 1, 0), me, List.of(other)));
		assertFalse(Voidgloom.closest(new Vec3(8, 1, 0), me, List.of(other)));
		assertTrue(Voidgloom.closest(new Vec3(8, 1, 0), me, List.of()));
	}

	@Test
	void aHeadIsLookedAtAgainWhenAnotherFightersTagArrivesLate() {
		Voidgloom.Head late = new Voidgloom.Head(0);
		assertTrue(late.mine(0, false, () -> false));
		assertFalse(late.mine(3, true, () -> false));
		assertFalse(late.mine(4, true, () -> true)); // decided
		Voidgloom.Head settled = new Voidgloom.Head(0);
		for (int i = 0; i <= 20; i++) assertTrue(settled.mine(i, false, () -> false));
		assertTrue(settled.mine(60, true, () -> false)); // someone walked up later
	}

	@Test
	void theMostUrgentThingComesFirst() {
		assertEquals("BEACON! 3.2s, 2 heads, Shield 94 hits", Voidgloom.status(3200, false, false, -1, 2, 94).text());
		assertEquals("Lasers 5.0s", Voidgloom.status(-1, false, false, 5000, 0, 0).text());
		assertEquals("Beacon coming", Voidgloom.status(-1, false, true, -1, 0, 0).text());
		assertEquals("", Voidgloom.status(-1, false, false, -1, 0, 0).text());
	}
}
