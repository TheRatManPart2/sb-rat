package com.sbrat.feature.slayer;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SlayerKillsTooltipTest {
	@Test
	void readsXpToLevelLore() {
		var p = SlayerKillsTooltip.progress(List.of("Some text", "Zombie XP to LVL 8:", " 960,000/1,000,000 XP"));
		assertNotNull(p);
		assertEquals("zombie", p.type());
		assertEquals(8, p.nextLevel());
		assertEquals(40_000, p.left());
		assertNull(SlayerKillsTooltip.progress(List.of("Reward: 1,500 Slayer XP")));
		assertNull(SlayerKillsTooltip.progress(List.of("Wolf XP to LVL 3:", "no numbers")));
		assertNull(SlayerKillsTooltip.progress(List.of("Wolf XP to LVL 3:", "250/250"))); // full, but not maxed
	}

	@Test
	void readsOtherWaysToWriteIt() {
		var line = SlayerKillsTooltip.progress(List.of("Zombie Slayer XP to LVL 8: 960,000/1,000,000"));
		assertEquals(new SlayerKillsTooltip.Progress("zombie", 8, 40_000), line);
		var unnamed = List.of("XP to Level VIII", "", "960k/1M");
		assertEquals(new SlayerKillsTooltip.Progress("wolf", 8, 40_000), SlayerKillsTooltip.progress(unnamed, "wolf"));
		assertNull(SlayerKillsTooltip.progress(unnamed)); // a skill, not a slayer
		assertTrue(SlayerKillsTooltip.TIER_ITEM.matcher("☠ Revenant Horror").matches());
		assertEquals(50_000, SlayerKillsTooltip.fee(List.of("Cost to start: 50,000 Coins")).amount());
	}

	@Test
	void countsPerTier() {
		assertEquals("8,000 T1 · 1,600 T2 · 400 T3 · 80 T4 · 27 T5", SlayerKillsTooltip.counts("zombie", 40_000, 0));
		assertEquals("4,000 T1 · 1,600 T2 · 667 T3 · 334 T4 · 267 T5", SlayerKillsTooltip.counts("vampire", 40_000, 0));
		assertEquals("8,000 T1 · 1,600 T2 · 400 T3 · 80 T4 · 27 T5", SlayerKillsTooltip.counts("wolf", 40_000, 0));
		assertEquals("80 T4", SlayerKillsTooltip.counts("enderman", 40_000, 4));
		assertEquals("", SlayerKillsTooltip.counts("blaze", 40_000, 5));
		assertEquals("zombie", SlayerKillsTooltip.type("Atoned Horror"));
		assertEquals("vampire", SlayerKillsTooltip.type("Riftstalker Bloodfiend"));
	}

	@Test
	void questFees() {
		var f = SlayerKillsTooltip.fee(List.of("Reward: 500 Slayer XP", "", "Cost", "50,000 Coins", "", "Click to slay!"));
		assertNotNull(f);
		assertEquals(50_000, f.amount());
		assertEquals("coins", f.currency());
		var inline = SlayerKillsTooltip.fee(List.of("Cost: 2,000 Motes"));
		assertEquals("motes", inline.currency());
		assertNull(SlayerKillsTooltip.fee(List.of("Reward: 500 Slayer XP")));
		assertEquals(100_000, SlayerKillsTooltip.feeFor("zombie", 5).amount());
		assertNull(SlayerKillsTooltip.feeFor("vampire", 1));
		assertEquals("4M coins", SlayerKillsTooltip.costText(new SlayerKillsTooltip.Fee(50_000, "coins"), 80));
	}

	@Test
	void costToNextLevel() {
		assertEquals("1.25M coins", SlayerKillsTooltip.costToLevel("wolf", 4, 12_500, 500));
		assertEquals("1M coins", SlayerKillsTooltip.costToLevel("wolf", 4, 12_500, 625)); // 25% more XP
		assertEquals("3.75M coins", SlayerKillsTooltip.costToLevel("blaze", 4, 12_500, 500));
		assertEquals("", SlayerKillsTooltip.costToLevel("blaze", 5, 12_500, 1500));
		assertEquals("", SlayerKillsTooltip.costToLevel("vampire", 4, 120, 120));
		assertEquals("", SlayerKillsTooltip.costToLevel("wolf", 4, 0, 500));
	}

	@Test
	void learnsWhatAQuestReallyCost() {
		SlayerKillsTooltip.learnPaid("spider", 4, 48_000);
		assertEquals(48_000, SlayerKillsTooltip.feeFor("spider", 4).amount());
		SlayerKillsTooltip.learnPaid("spider", 4, 300_000); // something else you bought
		SlayerKillsTooltip.learnPaid("spider", 4, 100);
		assertEquals(48_000, SlayerKillsTooltip.feeFor("spider", 4).amount());
	}
}
