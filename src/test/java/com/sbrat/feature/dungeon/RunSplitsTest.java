package com.sbrat.feature.dungeon;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunSplitsTest {
	private static final String WATCHER_DONE = "[BOSS] The Watcher: You have proven yourself. You may pass.";
	private static final String[] M7 = {
			"The BLOOD DOOR has been opened!", WATCHER_DONE, "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!",
			"[BOSS] Storm: Pathetic Maxor, just like expected.", "[BOSS] Goldor: Who dares trespass into my domain?", "The Core entrance is opening!",
			"[BOSS] Necron: You went further than any human before, congratulations.", "[BOSS] Necron: All this, for nothing...",
			"☠ Defeated The Wither King in 06m 12s (NEW RECORD!)"};

	private static RunSplits play(String floor, Map<String, Long> best, long step, String... lines) {
		RunSplits run = new RunSplits();
		run.onLine(RunSplits.START, floor, best, 1000);
		for (int i = 0; i < lines.length; i++) run.onLine(lines[i], floor, best, 1000 + step * (i + 1));
		return run;
	}

	@Test
	void everyPhaseOfM7() {
		Map<String, Long> best = new HashMap<>();
		RunSplits run = play("M7", best, 10_000, M7);
		assertEquals(List.of("Blood open", "Blood clear", "Boss entry", "Maxor", "Storm", "Terminals", "Goldor", "Necron", "Dragons"),
				run.done().stream().map(RunSplits.Done::name).toList());
		assertTrue(run.done().stream().allMatch(d -> d.time() == 10_000));
		assertEquals(90_000, run.total().time());
		assertEquals(10, best.size());
		assertEquals(90_000, run.elapsed(999_999)); // the clock stops
	}

	@Test
	void onlyFasterTimesReplaceTheBest() {
		Map<String, Long> best = new HashMap<>();
		play("M7", best, 10_000, M7);
		RunSplits slow = play("M7", best, 12_000, M7);
		assertFalse(slow.total().isBest());
		assertEquals(90_000L, best.get(RunSplits.TOTAL));
		RunSplits fast = play("M7", best, 9_000, M7);
		assertTrue(fast.total().isBest());
		assertEquals(90_000, fast.total().before());
		assertEquals(9_000L, best.get("Storm"));
	}

	@Test
	void aMissedLineGivesNoTimeInsteadOfAWrongOne() {
		Map<String, Long> best = new HashMap<>();
		RunSplits run = play("F6", best, 10_000, "[BOSS] The Watcher: Oh.. hello?", "[BOSS] Sadan: So you made it all the way here...", "[BOSS] Sadan: ENOUGH!");
		assertEquals(List.of(10_000L, -1L, -1L, 10_000L), run.done().stream().map(RunSplits.Done::time).toList());
		assertEquals(Map.of("Blood open", 10_000L, "Terracottas", 10_000L), best);
		assertEquals("Giants", run.current());
	}

	@Test
	void aLostRunStopsWithoutATotal() {
		RunSplits run = play("F1", new HashMap<>(), 10_000, "The BLOOD DOOR has been opened!", "                       > EXTRA STATS <");
		assertTrue(run.over());
		assertNull(run.total());
		assertEquals(20_000, run.elapsed(500_000));
	}

	@Test
	void aPlayerTypingTheEndLineDoesNotEndTheRun() {
		RunSplits run = play("F1", new HashMap<>(), 10_000, "The BLOOD DOOR has been opened!", "Party > Squeakers: > EXTRA STATS <");
		assertFalse(run.over());
	}

	@Test
	void everyFloorHasItsParts() {
		for (int f = 1; f <= 7; f++) for (String mode : List.of("F", "M")) {
			List<String> names = RunSplits.names(mode + f);
			assertTrue(names.size() >= 4, mode + f);
			assertEquals(names.size(), names.stream().distinct().count());
		}
		assertEquals(List.of("Blood open", "Watcher"), RunSplits.names("E"));
		assertTrue(RunSplits.names("").isEmpty());
	}

	@Test
	void nothingRunsWithoutTheStartOrFromPlayerChat() {
		RunSplits run = new RunSplits();
		run.onLine("Party > Bob: " + RunSplits.START, "F1", new HashMap<>(), 5);
		run.onLine("The BLOOD DOOR has been opened!", "F1", new HashMap<>(), 9);
		assertFalse(run.started());
		assertTrue(run.done().isEmpty());
	}

	@Test
	void timesReadWell() {
		assertEquals("42.3s", RunSplits.time(42_390));
		assertEquals("59.9s", RunSplits.time(59_999));
		assertEquals("5:21", RunSplits.time(321_900));
		assertEquals("1:02:03", RunSplits.time(3_723_000));
		assertEquals("-3.2s", RunSplits.difference(-3_200));
		assertEquals("+1:04", RunSplits.difference(64_000));
	}
}
