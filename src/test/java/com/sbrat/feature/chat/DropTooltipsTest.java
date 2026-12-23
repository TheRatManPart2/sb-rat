package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DropTooltipsTest {
	@Test
	void dropNames() {
		assertEquals("Foul Flesh", DropTooltips.dropName("RARE DROP! Foul Flesh (+254 ✯ Magic Find)"));
		assertEquals("Warden Heart", DropTooltips.dropName("CRAZY RARE DROP! (Warden Heart) (+345% ✯ Magic Find)"));
		assertNull(DropTooltips.dropName("[MVP+] Steve: RARE DROP! Hyperion"));
	}

	@Test
	void nameVariants() {
		assertEquals(List.of("Foul Flesh"), DropTooltips.nameVariants("Foul Flesh"));
		assertEquals(List.of("◆ Ice Rune I", "Ice Rune I"), DropTooltips.nameVariants("◆ Ice Rune I"));
		assertEquals(List.of("[Lvl 1] Baby Yeti", "Baby Yeti"), DropTooltips.nameVariants("[Lvl 1] Baby Yeti"));
		assertEquals(List.of("Enchanted Book (Smite VI)", "Smite VI"), DropTooltips.nameVariants("Enchanted Book (Smite VI)"));
		assertEquals(List.of("Golden Dragon Pet", "Golden Dragon"), DropTooltips.nameVariants("Golden Dragon Pet"));
	}

	@Test
	void guessId() {
		assertEquals("FEL_PEARL", DropTooltips.guessId("Fel Pearl"));
		assertEquals("ICE_RUNE_I", DropTooltips.guessId("◆ Ice Rune I"));
		assertEquals("", DropTooltips.guessId("  "));
	}
}
