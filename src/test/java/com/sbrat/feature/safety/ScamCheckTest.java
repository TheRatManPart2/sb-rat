package com.sbrat.feature.safety;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ScamCheckTest {
	private static final String LIST = """
			{
			  "000c97aaf948417a9a74d6858c01aaae": {"operated_staff": "x", "reason": "scammed 550k coins", "uuid": "000c97aaf948417a9a74d6858c01aaae"},
			  "0123456789abcdef0123456789abcdef": {"reason": "Ratted a player with a fake mod (token logger)"},
			  "ABCDEF01-2345-6789-abcd-ef0123456789": {"reason": "§cScammed\\nan aote"},
			  "not-a-uuid": {"reason": "ignored"},
			  "11111111111111111111111111111111": "not an object"
			}
			""";

	@Test
	void readsTheListAndSkipsBadRows() {
		Map<String, ScamCheck.Entry> m = ScamCheck.parse(LIST);
		assertEquals(3, m.size());
		assertEquals("scammed 550k coins", m.get("000c97aaf948417a9a74d6858c01aaae").reason());
		assertFalse(m.get("000c97aaf948417a9a74d6858c01aaae").ratter());
		assertTrue(m.get("0123456789abcdef0123456789abcdef").ratter());
		// Dashes and upper case are normalised; colour codes and new lines are taken out of the reason.
		assertEquals("Scammed an aote", m.get("abcdef0123456789abcdef0123456789").reason());
	}

	@Test
	void brokenListThrows() {
		assertThrows(RuntimeException.class, () -> ScamCheck.parse("<html>rate limited</html>"));
	}

	@Test
	void tellsRattersFromScammers() {
		assertTrue(ScamCheck.isRatter("Rat"));
		assertTrue(ScamCheck.isRatter("ratting people through a fake skyblock mod"));
		assertTrue(ScamCheck.isRatter("Sent a session stealer"));
		assertTrue(ScamCheck.isRatter("Spreading malware"));
		assertFalse(ScamCheck.isRatter("Scammed a Hyperion in a trade"));
		assertFalse(ScamCheck.isRatter("scammed 20m in a bazaar flip 'ratio' deal")); // "ratio" isn't "rat"
		assertFalse(ScamCheck.isRatter("pirate"));
		assertFalse(ScamCheck.isRatter(null));
	}

	@Test
	void findsThePlayerALineIsAbout() {
		assertEquals("Steve", ScamCheck.playerIn("[86] [MVP+] Steve: anyone selling a hyperion?"));
		assertEquals("Steve", ScamCheck.playerIn("Party > [VIP] Steve: hi"));
		assertEquals("Steve", ScamCheck.playerIn("Guild > [MVP++] Steve: hi"));
		assertEquals("Steve", ScamCheck.playerIn("Guild > [MVP++] Steve [Officer]: hi"));
		assertEquals("Steve", ScamCheck.playerIn("Co-op > Steve: hi"));
		assertEquals("Steve", ScamCheck.playerIn("From [MVP+] Steve: free coins"));
		assertEquals("Steve", ScamCheck.playerIn("[MVP+] Steve has invited you to join their party!"));
		assertEquals("Steve", ScamCheck.playerIn("Steve has invited you to join [MVP+] Alex's party!"));
		assertEquals("Steve", ScamCheck.playerIn("[VIP] Steve joined the party."));
		assertEquals("Steve", ScamCheck.playerIn("[MVP+] Steve has sent you a trade request. Click here to accept!"));
		assertEquals("Steve", ScamCheck.playerIn("You have sent a trade request to Steve."));
		assertEquals("Steve", ScamCheck.playerIn("Friend request from [MVP+] Steve"));
		assertEquals("Steve", ScamCheck.playerIn("You are now friends with [MVP] Steve"));
		// Hypixel sends some of these as one message with dashes around it.
		assertEquals("Steve", ScamCheck.playerIn("-----------\nFriend request from [MVP+] Steve\n[ACCEPT] - [DENY] - [BLOCK]\n-----------"));
	}

	@Test
	void ignoresServerLines() {
		assertEquals("", ScamCheck.playerIn("[NPC] Banker: Hello!"));
		assertEquals("", ScamCheck.playerIn("[BOSS] Maxor: WELL WELL WELL"));
		assertEquals("", ScamCheck.playerIn("To [MVP+] Steve: hi")); // your own message
		assertEquals("", ScamCheck.playerIn("Profile ID: 1234"));
		assertEquals("", ScamCheck.playerIn("RARE DROP! Enchanted Book"));
		assertEquals("", ScamCheck.playerIn("You earned 30 coins"));
	}

	@Test
	void normalisesUuids() {
		assertEquals("0123456789abcdef0123456789abcdef", ScamCheck.normalizeUuid("01234567-89AB-CDEF-0123-456789ABCDEF"));
		assertNull(ScamCheck.normalizeUuid("Steve"));
		assertNull(ScamCheck.normalizeUuid(null));
	}
}
