package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig.Composter;
import com.sbrat.config.SkyToolsConfig.ForgeItem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadyAlertsTest {
	private static final long T = 1_800_000_000_000L, MIN = 60_000, HOUR = 3_600_000;

	private static List<String> forge(String... slots) {
		List<String> tab = new ArrayList<>(List.of("Area: Dwarven Mines", "", "Forges:"));
		tab.addAll(List.of(slots));
		tab.addAll(List.of("", "Commissions:", "Goblin Slayer: 10%"));
		return tab;
	}

	private static void see(List<ForgeItem> known, long now, String... slots) {
		ForgeSlots.update(known, ForgeSlots.fromTab(forge(slots)), now);
	}

	@Test
	void readsTheForgeWidget() {
		var seen = ForgeSlots.fromTab(forge("1) Refined Diamond: 3h 5m", "2) Drill Motor: Ready!", "3) EMPTY", "4) LOCKED"));
		assertEquals(4, seen.size());
		assertEquals("Refined Diamond", seen.get(0).item());
		assertEquals(3 * HOUR + 5 * MIN, seen.get(0).left().ms());
		assertEquals(0, seen.get(1).left().ms());
		assertEquals("", seen.get(2).item());
		assertEquals("", seen.get(3).item());
		assertEquals(1, ForgeSlots.fromTab(List.of("Forges: (+1 more)", "1) Drill Motor: 42s")).size());
		assertTrue(ForgeSlots.fromTab(List.of("Area: Hub")).isEmpty());
	}

	@Test
	void readsTheForgeMenu() {
		var s = ForgeSlots.fromMenu(2, "Refined Diamond", List.of("", "Time Remaining: 1h 2m 3s"));
		assertEquals(HOUR + 2 * MIN + 3000, s.left().ms());
		assertEquals(0, ForgeSlots.fromMenu(2, "Drill Motor", List.of("Time Remaining: Completed!")).left().ms());
		assertNull(ForgeSlots.fromMenu(2, "Close", List.of()));
	}

	@Test
	void tellsYouOnceAndNeverEarly() {
		List<ForgeItem> known = new ArrayList<>();
		// Really 10m 30s left, shown as "10m".
		long done = T + 10 * MIN + 30_000;
		see(known, T, "1) Drill Motor: 10m");
		assertTrue(known.get(0).doneMs >= done);
		see(known, T + 30_500, "1) Drill Motor: 9m");
		assertTrue(known.get(0).doneMs >= done && known.get(0).doneMs <= done + 1000);
		assertTrue(ForgeSlots.takeDone(known, done - 1000).isEmpty());
		assertEquals(1, ForgeSlots.takeDone(known, done + 1000).size());
		assertTrue(ForgeSlots.takeDone(known, done + 2000).isEmpty());
		see(known, done + 3000, "1) Drill Motor: Ready!");
		assertTrue(ForgeSlots.takeDone(known, done + 4000).isEmpty());
	}

	@Test
	void sameItemAgainIsANewAlert() {
		List<ForgeItem> known = new ArrayList<>();
		see(known, T, "1) Drill Motor: Ready!");
		assertTrue(ForgeSlots.takeDone(known, T).isEmpty()); // was done before SB-Rat ever saw it
		see(known, T + MIN, "1) Drill Motor: 30s");
		assertTrue(ForgeSlots.takeDone(known, T + MIN).isEmpty());
		assertEquals(1, ForgeSlots.takeDone(known, T + 2 * MIN).size());
		see(known, T + 3 * MIN, "1) EMPTY");
		assertTrue(known.isEmpty());
	}

	private static ComposterTimer.Reading composter(String matter, String fuel, String next) {
		return ComposterTimer.fromTab(List.of("Composter:", "Organic Matter: " + matter, "Fuel: " + fuel, "Time Left: " + next, "Stored Compost: 12"));
	}

	@Test
	void readsTheComposterWidget() {
		var r = composter("58.6k", "21,600", "1m 12s");
		assertEquals(58_600, r.matter(), 0.1);
		assertEquals(21_600, r.fuel(), 0.1);
		assertEquals(72_000, r.nextMs());
		assertEquals(-1, composter("0", "21.6k", "INACTIVE").nextMs());
		assertNull(ComposterTimer.fromTab(List.of("Area: Garden")));
	}

	@Test
	void worksOutHowLongItRuns() {
		// 10 composts of matter, 5 of fuel, 10 minutes each
		assertEquals(5 * 10 * MIN + 4 * MIN, ComposterTimer.runsFor(composter("40k", "10k", "4m"), 0, 0));
		assertEquals("fuel", ComposterTimer.shortOf(composter("40k", "10k", "4m")));
		// maxed: 6x as fast, 25% cheaper
		assertEquals(20 * 100_000, ComposterTimer.runsFor(composter("60k", "100k", "0s"), 25, 25));
	}

	@Test
	void readsUpgradeLevels() {
		assertEquals(12, ComposterTimer.upgradeLevel("Composter Speed XII", "Composter Speed"));
		assertEquals(0, ComposterTimer.upgradeLevel("Cost Reduction", "Cost Reduction"));
		assertEquals(-1, ComposterTimer.upgradeLevel("Multi Drop V", "Cost Reduction"));
	}

	@Test
	void composterWarnsOncePerRefill() {
		Composter c = new Composter();
		c.speed = c.costReduction = 0;
		ComposterTimer.update(c, composter("40k", "100k", "0s"), T); // 100 minutes
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T, HOUR));
		assertEquals(ComposterTimer.Alert.LOW, ComposterTimer.takeAlert(c, T + 41 * MIN, HOUR));
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T + 42 * MIN, HOUR));
		assertEquals(ComposterTimer.Alert.EMPTY, ComposterTimer.takeAlert(c, T + 100 * MIN, HOUR));
		ComposterTimer.update(c, composter("0", "80k", "INACTIVE"), T + 101 * MIN);
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T + 101 * MIN, HOUR));
		ComposterTimer.update(c, composter("40k", "80k", "10m"), T + 102 * MIN);
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T + 102 * MIN, HOUR));
		assertEquals(ComposterTimer.Alert.LOW, ComposterTimer.takeAlert(c, T + 160 * MIN, HOUR));
	}

	@Test
	void unusedOrUnknownComposterStaysQuiet() {
		Composter c = new Composter();
		ComposterTimer.update(c, composter("0", "0", "INACTIVE"), T);
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T, HOUR));
		ComposterTimer.update(c, composter("40k", "80k", "10m"), T); // upgrades not known yet
		assertEquals(ComposterTimer.Alert.NONE, ComposterTimer.takeAlert(c, T + 5 * HOUR, HOUR));
		ComposterTimer.update(c, composter("0", "80k", "INACTIVE"), T + 6 * HOUR);
		assertEquals(ComposterTimer.Alert.EMPTY, ComposterTimer.takeAlert(c, T + 6 * HOUR, HOUR));
	}
}
