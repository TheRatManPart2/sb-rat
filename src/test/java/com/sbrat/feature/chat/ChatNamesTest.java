package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChatNamesTest {
	@Test
	void playerChat() {
		assertEquals("Technoblade", ChatNames.playerIn("[MVP+] Technoblade: hello"));
		assertEquals("Rat_Man", ChatNames.playerIn("[312] ♲ [MVP++] Rat_Man: anyone selling a hype?"));
		assertEquals("Bob", ChatNames.playerIn("[12] Bob: hi"));
		assertEquals("Bob", ChatNames.playerIn("Bob: hi"));
		assertEquals("Alice", ChatNames.playerIn("Party > [VIP] Alice: !w"));
		assertEquals("Alice", ChatNames.playerIn("Guild > [VIP+] Alice [Officer]: gm"));
		assertEquals("Alice", ChatNames.playerIn("Co-op > Alice: sold the stack"));
		assertEquals("Alice", ChatNames.playerIn("From [MVP+] Alice: you there?"));
		assertEquals("Alice", ChatNames.playerIn("To Alice: yeah"));
	}

	@Test
	void notices() {
		assertEquals("Alice", ChatNames.playerIn("[MVP+] Alice has invited you to join their party!"));
		assertEquals("Alice", ChatNames.playerIn("Alice joined the party."));
		assertEquals("Alice", ChatNames.playerIn("[VIP] Alice has left the party."));
		assertEquals("Alice", ChatNames.playerIn("Party Finder > Alice joined the dungeon group! (Mage Level 30)"));
		assertEquals("Alice", ChatNames.playerIn("Friend > Alice joined."));
		assertEquals("Alice", ChatNames.playerIn("You invited [MVP+] Alice to the party! They have 60 seconds to accept."));
		assertEquals("Alice", ChatNames.playerIn(" ☠ Alice was killed by Withermancer and became a ghost."));
	}

	@Test
	void notPlayers() {
		assertNull(ChatNames.playerIn("RARE DROP! Enchanted Diamond (+250% ✯ Magic Find)"));
		assertNull(ChatNames.playerIn("SkyBlock Level: 200"));
		assertNull(ChatNames.playerIn("You don't have enough mana!"));
		assertNull(ChatNames.playerIn(""));
		assertNull(ChatNames.playerIn(null));
	}
}
