package com.sbrat.debugger;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebuggerPartsTest {
	@Test
	void playerMessagesAreLeftOut() {
		assertEquals("[MVP+] Steve: (text left out)", Privacy.chat("[MVP+] Steve: my address is 1 Road", "Alex"));
		for (String s : List.of("Party > [VIP] Steve: hi", "From [VIP] Steve: hi", "To Steve: hi", "Guild > Steve [GM]: hi", "Co-op > Steve: hi")) {
			assertEquals("(private or group message left out)", Privacy.chat(s, "Alex"));
		}
	}

	@Test
	void gameMessagesStay() {
		assertEquals("You dug out a Griffin Burrow! (2/4)", Privacy.chat("You dug out a Griffin Burrow! (2/4)", "Alex"));
		assertEquals("[NPC] Dean: Hello there", Privacy.chat("[NPC] Dean: Hello there", "Alex"));
	}

	@Test
	void namesIdsAndCodesAreMasked() {
		assertEquals("(you) joined", Privacy.clean("Alex joined", "Alex"));
		assertEquals("Alexander joined", Privacy.clean("Alexander joined", "Alex"));
		assertEquals("id (id)", Privacy.clean("id 069a79f4-44e9-4726-a5be-fca90e38aaf5", null));
		assertEquals("id (id)", Privacy.clean("id 069a79f444e94726a5befca90e38aaf5", null));
		assertEquals("(email)", Privacy.clean("someone@example.com", null));
		assertEquals("(code)", Privacy.clean("a1".repeat(40), null));
		assertEquals("/msg (rest left out)", Privacy.command("msg Steve hello"));
		assertEquals("/hub", Privacy.command("hub"));
	}

	@Test
	void ringKeepsTheNewest() {
		Ring<Integer> r = new Ring<>(3);
		for (int i = 0; i < 5; i++) r.add(i);
		assertEquals(List.of(2, 3, 4), r.copy());
	}

	@SuppressWarnings("unused")
	private static final class Feature {
		static final int LIMIT = 5;
		static final List<String> FIXED = List.of("a");
		static final List<Object> seen = new ArrayList<>(List.of("x", 1.5, new int[]{1, 2}));
		static double coins = 12;
		static Object nothing;
		static final Spot spot = new Spot();
	}

	private static final class Spot {
		final int crit = 3;
		Spot self = this;
	}

	@Test
	void readsWhatAFeatureRemembers() {
		Map<String, String> state = new StateReader(o -> null).read(Feature.class);
		assertFalse(state.containsKey("LIMIT"));
		assertFalse(state.containsKey("FIXED"));
		assertEquals("3 [\"x\", 1.500, 2 [1, 2]]", state.get("seen"));
		assertEquals("12", state.get("coins"));
		assertEquals("null", state.get("nothing"));
		assertTrue(state.get("spot").startsWith("Spot(crit=3, self=Spot(")); // and it stops, though it points at itself
	}

	@Test
	void findsSbRatInTheLog() {
		String log = """
				[21:05:01] [Render thread/INFO]: Setting user: Alex
				[21:05:02] [Render thread/ERROR]: (SB-Rat) burrows tick failed
				java.lang.NullPointerException: x
				\tat com.sbrat.feature.events.Burrows.tick(Burrows.java:1)
				[21:05:03] [Render thread/INFO]: [CHAT] Steve: SB-Rat is nice
				[21:05:04] [Render thread/INFO]: (Other) hello""";
		List<String> found = LogLines.about(log);
		assertEquals(1, found.size());
		assertTrue(found.getFirst().endsWith("Burrows.java:1)"));
	}
}
