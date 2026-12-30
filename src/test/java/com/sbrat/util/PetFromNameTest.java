package com.sbrat.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PetFromNameTest {
	private static String id(Component name) {
		return SkyblockItems.petPriceId(SkyblockItems.petFromName(name));
	}

	@Test
	void typeAndRarity() {
		assertEquals("GHOUL;3", id(Component.literal("§7[Lvl 1] §5Ghoul")));
		assertEquals("GOLDEN_DRAGON;4", id(Component.literal("§6⭐ §7[Lvl 200] §6Golden Dragon§4 ✦")));
		assertEquals("TYRANNOSAURUS;4", id(Component.literal("§7[Lvl 3] §6T-Rex")));
		assertEquals("WOLF;4", id(Component.literal("[Lvl 5] ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("Wolf").withStyle(ChatFormatting.GOLD))));
	}

	@Test
	void notAPet() {
		assertNull(SkyblockItems.petFromName(Component.literal("§6Aspect of the End")));
		assertNull(SkyblockItems.petFromName(Component.literal("[Lvl 5] Wolf"))); // no color, no rarity
	}
}
