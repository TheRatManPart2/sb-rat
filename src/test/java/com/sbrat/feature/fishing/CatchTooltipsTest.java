package com.sbrat.feature.fishing;

import org.junit.jupiter.api.Test;

import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.*;

class CatchTooltipsTest {
	@Test
	void trophyLines() {
		// what Hypixel sends now (with its symbol in front), and the wording from before
		for (String line : new String[]{"\uE02A TROPHY FISH! You caught Lavahorse SILVER!", "♔ TROPHY FISH! You caught Lavahorse SILVER!",
				"TROPHY FISH! You caught a Lavahorse SILVER."}) {
			Matcher m = Fishing.TROPHY.matcher(line);
			assertTrue(m.matches(), line);
			assertEquals("Lavahorse", m.group(1));
			assertEquals("SILVER", m.group(2));
		}
		assertFalse(Fishing.TROPHY.matcher("[MVP+] Bob: TROPHY FISH! You caught Blobfish GOLD!").matches());
	}

	@Test
	void trophyNamesAreMatchedHoweverTheyAreWritten() {
		assertEquals("Lava Horse", TrophyFish.canonical("Lavahorse"));
		assertEquals("Obfuscated 1", TrophyFish.canonical("Obfuscated-1"));
		assertEquals("Steaming-Hot Flounder", TrophyFish.canonical("Steaming-Hot Flounder"));
		assertEquals("New Fish", TrophyFish.canonical("New Fish"));
	}

	@Test
	void treasureItems() {
		assertNull(CatchTooltips.treasureItem("⛃ GOOD CATCH! You caught 36,064 Coins!"));
		assertEquals("Enchanted Clay Ball", CatchTooltips.treasureItem("⛃ GREAT CATCH! You caught an Enchanted Clay Ball!"));
		assertEquals("Fish Affinity Talisman", CatchTooltips.treasureItem("GOOD CATCH! You caught a Fish Affinity Talisman."));
		assertEquals("Pufferfish", CatchTooltips.treasureItem("\uE02A OUTSTANDING CATCH! You caught 12x Pufferfish!"));
		assertNull(CatchTooltips.treasureItem("[MVP+] Bob: GOOD CATCH! You caught a Hyperion!"));
	}

	@Test
	void everyCreatureHasAPlace() {
		for (Fishing.Creature c : Fishing.CREATURES) assertNotNull(CatchTooltips.info(c.name()), c.name());
	}
}
