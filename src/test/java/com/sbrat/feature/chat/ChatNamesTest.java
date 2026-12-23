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
	void friends() {
		assertEquals("Alice_8", ChatNames.playerIn("You are now friends with [MVP] Alice_8"));
		assertEquals("Alice_8", ChatNames.playerIn("You are now friends with Alice_8"));
		assertEquals("Alice_8", ChatNames.playerIn("Friend request from [MVP+] Alice_8"));
		assertEquals("Alice_8", ChatNames.playerIn("-----------\nFriend request from [MVP+] Alice_8\n[ACCEPT] - [DENY] - [BLOCK]\n-----------"));
		assertEquals("Alice_8", ChatNames.playerIn("You sent a friend request to [VIP] Alice_8! They have 5 minutes to accept it!"));
		assertEquals("Alice_8", ChatNames.playerIn("Your friend request to [VIP] Alice_8 has expired."));
		assertEquals("Alice_8", ChatNames.playerIn("You removed Alice_8 from your friends list!"));
		assertEquals("Alice_8", ChatNames.playerIn("[MVP+] Alice_8 removed you from their friends list!"));
		assertEquals("Alice_8", ChatNames.playerIn("Friend > Alice_8 left."));
	}

	@Test
	void party() {
		assertEquals("Alice_8", ChatNames.playerIn("-----------\n[MVP+] Alice_8 has invited you to join their party!\nYou have 60 seconds to accept. Click here to join!\n-----------"));
		assertEquals("Alice_8", ChatNames.playerIn("You have joined [MVP++] Alice_8's party!"));
		assertEquals("Alice_8", ChatNames.playerIn("You have joined Alice_8's party!"));
		assertEquals("Alice_8", ChatNames.playerIn("[VIP] Bob invited [MVP] Alice_8 to the party! They have 60 seconds to accept."));
		assertEquals("Alice_8", ChatNames.playerIn("[VIP] Bob has promoted Alice_8 to Party Moderator"));
		assertEquals("Alice_8", ChatNames.playerIn("The party leader, [MVP+] Alice_8 has disconnected, they have 5 minutes to rejoin before the party is disbanded."));
		assertEquals("Alice_8", ChatNames.playerIn("The party invite to [MVP+] Alice_8 has expired"));
		assertEquals("Alice_8", ChatNames.playerIn("The party was transferred to [VIP] Alice_8 by [MVP+] Bob"));
		assertEquals("Alice_8", ChatNames.playerIn("[MVP+] Alice_8 has disbanded the party!"));
		assertEquals("Alice_8", ChatNames.playerIn("You have been kicked from the party by [VIP] Alice_8"));
		assertEquals("Alice_8", ChatNames.playerIn("Kicked [VIP] Alice_8 because they were offline."));
		assertEquals("Alice_8", ChatNames.playerIn("Party Finder > Alice_8 set their class to Mage Level 30!"));
	}

	@Test
	void guildTradeAndIsland() {
		assertEquals("Alice_8", ChatNames.playerIn("Guild > Alice_8 joined."));
		assertEquals("Alice_8", ChatNames.playerIn("[VIP] Alice_8 was kicked from the guild by [MVP+] Bob!"));
		assertEquals("Alice_8", ChatNames.playerIn("[MVP+] Alice_8 was promoted from Member to Officer"));
		assertEquals("Alice_8", ChatNames.playerIn("[MVP+] Alice_8 has sent you a trade request. Click here to accept!"));
		assertEquals("Alice_8", ChatNames.playerIn("You have sent a trade request to Alice_8."));
		assertEquals("Alice_8", ChatNames.playerIn("Trade completed with [VIP] Alice_8!"));
		assertEquals("Alice_8", ChatNames.playerIn("[MVP+] Alice_8 cancelled the trade!"));
		assertEquals("Alice_8", ChatNames.playerIn("Alice_8 declined your trade request!"));
		assertEquals("Alice_8", ChatNames.playerIn("Your trade request to [VIP] Alice_8 expired."));
		assertEquals("Alice_8", ChatNames.playerIn("The trade request from Alice_8 expired."));
		assertEquals("Alice_8", ChatNames.playerIn("You declined Alice_8's trade request."));
		assertEquals("Alice_8", ChatNames.playerIn("[Auction] Alice_8 bought Hyperion for 900,000,000 coins CLICK"));
		assertEquals("Alice_8", ChatNames.playerIn("You collected 5,000 coins from selling Aspect of the End to [VIP] Alice_8 in an auction!"));
		assertEquals("Alice_8", ChatNames.playerIn("[SkyBlock] [MVP+] Alice_8 is visiting Your Island!"));
		assertEquals("Alice_8", ChatNames.playerIn(" >>> [MVP++] Alice_8 joined the lobby! <<<"));
		assertEquals("Alice_8", ChatNames.playerIn("LOOT SHARE You received loot for assisting Alice_8!"));
		assertEquals("Alice_8", ChatNames.playerIn(" ❣ Alice_8 was revived!"));
		assertEquals("Alice_8", ChatNames.playerIn("Alice_8 opened a WITHER door!"));
		assertEquals("Alice_8", ChatNames.playerIn("[ዞ] Alice_8 joined the party."));
		assertEquals("Alice_8", ChatNames.playerIn("[ዞ] Alice_8: hello"));
	}

	@Test
	void anyRankedName() {
		assertEquals("Alice_8", ChatNames.playerIn("Some brand new notice about [MVP++] Alice_8 and more"));
	}

	@Test
	void chatterWinsOverNamesInTheirMessage() {
		assertEquals("Bob", ChatNames.playerIn("[12] Bob: You are now friends with [MVP] Alice_8"));
	}

	@Test
	void notPlayers() {
		assertNull(ChatNames.playerIn("You left the party."));
		assertNull(ChatNames.playerIn("You cancelled the trade!"));
		assertNull(ChatNames.playerIn("You joined the party."));
		assertNull(ChatNames.playerIn("Party Finder > Your party has been queued in the dungeon finder!"));
		assertNull(ChatNames.playerIn("[NPC] Banker: Hello!"));
		assertNull(ChatNames.playerIn("[BOSS] Maxor: WELL WELL WELL"));
		assertNull(ChatNames.playerIn("-----------"));
		assertNull(ChatNames.playerIn("You removed Hyperion from your auction."));
		assertNull(ChatNames.playerIn("RARE DROP! Enchanted Diamond (+250% ✯ Magic Find)"));
		assertNull(ChatNames.playerIn("SkyBlock Level: 200"));
		assertNull(ChatNames.playerIn("You don't have enough mana!"));
		assertNull(ChatNames.playerIn(""));
		assertNull(ChatNames.playerIn(null));
	}
}
