package com.sbrat.feature.chat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LootLineTest {
	private static void sure(String item, String line) {
		LootLine.Found f = LootLine.find(line);
		assertNotNull(f, line);
		assertEquals(item, f.names().getFirst(), line);
		assertTrue(f.sure(), line);
	}

	/** The item is among the names offered; the item list picks it out. */
	private static void offers(String item, String line) {
		LootLine.Found f = LootLine.find(line);
		assertNotNull(f, line);
		assertTrue(f.names().contains(item), line + " gave " + f.names());
		assertFalse(f.sure(), line);
	}

	@Test
	void dropBanners() {
		sure("Enchanted Diamond", "RARE DROP! Enchanted Diamond (+123% ✯ Magic Find)");
		sure("Foul Flesh", "RARE DROP! Foul Flesh (+254 ✯ Magic Find)");
		sure("Warden Heart", "CRAZY RARE DROP!  (Warden Heart) (+345% ✯ Magic Find)!");
		sure("◆ Couture Rune I", "VERY RARE DROP! (◆ Couture Rune I) (+168% ✯ Magic Find)");
		sure("Scythe Blade", "INSANE DROP! Scythe Blade (+302% ✯ Magic Find)");
		sure("Judgement Core", "PRAY TO RNGESUS DROP! Judgement Core (+302% ✯ Magic Find)");
		sure("Overflux Capacitor", "RNGESUS INCARNATE DROP! Overflux Capacitor");
		sure("Revenant Viscera", "RARE DROP! 2x Revenant Viscera");
		sure("Revenant Viscera", "RARE DROP! (2x Revenant Viscera) (+10 ✯ Magic Find)");
		sure("Griffin Feather", "RARE DROP! You dug out a Griffin Feather!");
		sure("Mutant Nether Wart", "RARE DROP! Mutant Nether Wart (+1,344☘)");
		sure("Enchanted Book (Smite VI)", "RARE DROP! Enchanted Book (Smite VI) (+168% ✯ Magic Find)");
		sure("Cropie", "RARE CROP! Cropie (+120%)");
		assertTrue(LootLine.find("PET DROP! Baby Yeti (+168% ✯ Magic Find)").pet());
	}

	@Test
	void sentences() {
		offers("Recombobulator 3000", "RARE REWARD! Bob found a Recombobulator 3000 in their Bedrock Chest!");
		offers("Necron's Handle", "CRAZY RARE REWARD! [MVP+] Bob found a Necron's Handle in their Bedrock chest!");
		offers("Necron's Handle", "[VIP] FlareGrinder unlocked Necron's Handle!");
		offers("Flawed Ruby Gemstone", "PRISTINE! You found ❤ Flawed Ruby Gemstone x4!");
		offers("Griffin Feather", "Wow! You dug out a Griffin Feather!");
		offers("Ent Shard", "CAPTURE! You caught an Ent and gained 3x Ent Shard!");
		offers("Hideonleaf Shard", "You caught x2 Hideonleaf Shards!");
		offers("Glacite Walker Shard", "LOOT SHARE You received a Glacite Walker Shard for assisting Steve!");
		offers("Parakeet Shard", "LOOT SHARE! You received 2x Parakeet Shard from Steve catching a Parakeet!");
		offers("Enchanted Sugar", "You received 64x Enchanted Sugar for killing a Mosquito!");
		offers("Jungle Heart", "You found a Jungle Heart with your Metal Detector!");
		offers("Fire Talisman", "RARE! Fire Talisman gift with [MVP+] Bob!");
	}

	@Test
	void rewardRows() {
		offers("Fine Jade Gemstone", "    ☘ Fine Jade Gemstone x2");
		offers("Undead Essence", "    Undead Essence x12");
		offers("Enchanted Book (Smite VI)", "    Enchanted Book (Smite VI)");
		assertNull(LootLine.find("Fine Jade Gemstone"));
	}

	@Test
	void notDrops() {
		assertNull(LootLine.find("[MVP+] Steve: RARE DROP! Hyperion"));
		assertNull(LootLine.find("Party > Steve: You found a Hyperion!"));
		assertNull(LootLine.find("[BOSS] The Professor: Oh? You found my Guardians' one weakness?"));
		assertNull(LootLine.find("⛃ GOOD CATCH! You caught an Enchanted Clay Ball!"));
		assertNull(LootLine.find(""));
		assertNull(LootLine.find("Your bag is full."));
	}
}
