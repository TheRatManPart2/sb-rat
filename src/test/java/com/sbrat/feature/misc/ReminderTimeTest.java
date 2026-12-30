package com.sbrat.feature.misc;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ReminderTimeTest {
	private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 19, 17, 0, 0, 0, ZoneId.of("Europe/London"));
	private static final long NOW_MS = NOW.toInstant().toEpochMilli();

	@Test
	void durations() {
		assertEquals(600_000L, ReminderTime.duration("10m"));
		assertEquals(600_000L, ReminderTime.duration("10"));
		assertEquals(5_400_000L, ReminderTime.duration("1h30m"));
		assertEquals(45_000L, ReminderTime.duration("45s"));
		assertEquals(2 * 86_400_000L, ReminderTime.duration("2d"));
		assertEquals(600_000L, ReminderTime.duration("10min"));
		assertEquals(-1, ReminderTime.duration("soon"));
		assertEquals(-1, ReminderTime.duration(""));
		assertEquals(-1, ReminderTime.duration("m"));
	}

	@Test
	void inAndText() throws Exception {
		ReminderTime.Parsed p = ReminderTime.parse("10m Check the minions", NOW);
		assertEquals(NOW_MS + 600_000L, p.atMs());
		assertEquals(0, p.repeatMs());
		assertEquals("Check the minions", p.text());
		assertEquals(NOW_MS + 3_600_000L, ReminderTime.parse("in 1h", NOW).atMs());
		assertEquals(ReminderTime.DEFAULT_TEXT, ReminderTime.parse("5m", NOW).text());
	}

	@Test
	void clockTimes() throws Exception {
		assertEquals(NOW.withHour(18).withMinute(30).toInstant().toEpochMilli(), ReminderTime.parse("at 18:30 Dark Auction", NOW).atMs());
		assertEquals(NOW.withHour(18).withMinute(30).toInstant().toEpochMilli(), ReminderTime.parse("6:30pm DA", NOW).atMs());
		assertEquals(NOW.withHour(18).withMinute(30).toInstant().toEpochMilli(), ReminderTime.parse("6:30 PM DA", NOW).atMs());
		// Already past today: tomorrow
		assertEquals(NOW.plusDays(1).withHour(9).withMinute(0).toInstant().toEpochMilli(), ReminderTime.parse("9am", NOW).atMs());
		assertEquals(NOW.plusDays(1).withHour(0).withMinute(0).toInstant().toEpochMilli(), ReminderTime.parse("12am", NOW).atMs());
		assertEquals("DA", ReminderTime.parse("6:30 pm DA", NOW).text());
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("25:00 x", NOW));
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("13pm x", NOW));
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("at 18 x", NOW));
	}

	@Test
	void repeating() throws Exception {
		ReminderTime.Parsed p = ReminderTime.parse("every 20m Drink a God Potion", NOW);
		assertEquals(1_200_000L, p.repeatMs());
		assertEquals(NOW_MS + 1_200_000L, p.atMs());
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("every 30s x", NOW));
		// Missed three while closed: next one is in the future, no catch-up spam
		assertEquals(1000 + 4 * 100, ReminderTime.nextRepeat(1000, 100, 1350));
		assertEquals(5000, ReminderTime.nextRepeat(5000, 100, 1000));
	}

	@Test
	void badInput() {
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("", NOW));
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("dinner", NOW));
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("0m x", NOW));
		assertThrows(ReminderTime.Bad.class, () -> ReminderTime.parse("31d x", NOW));
	}

	@Test
	void textIsCleanedAndCapped() throws Exception {
		assertEquals("ab", ReminderTime.parse("1m a§b", NOW).text());
		assertEquals(ReminderTime.MAX_TEXT, ReminderTime.parse("1m " + "x".repeat(300), NOW).text().length());
	}

	@Test
	void formatting() {
		assertEquals("45s", ReminderTime.left(45_000));
		assertEquals("12m 5s", ReminderTime.left(725_000));
		assertEquals("1h 30m", ReminderTime.left(5_400_000));
		assertEquals("2d 3h", ReminderTime.left(2 * 86_400_000L + 3 * 3_600_000L));
		assertEquals("20m", ReminderTime.every(1_200_000));
		assertEquals("1h 30m", ReminderTime.every(5_400_000));
		assertEquals("1m 30s", ReminderTime.every(90_000));
	}
}
