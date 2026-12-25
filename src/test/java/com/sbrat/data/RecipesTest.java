package com.sbrat.data;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RecipesTest {
	@Test
	void singleRecipe() {
		var all = Recipes.parseAll("{\"recipe\":{\"A1\":\"GIANT_FRAGMENT_LASER:1\",\"B2\":\"NECRON_BLADE:1\",\"C3\":\"GIANT_FRAGMENT_LASER:2\",\"A2\":\"\"}}", "HYPERION");
		assertEquals(1, all.size());
		var r = all.get(0);
		assertEquals(Map.of("GIANT_FRAGMENT_LASER", 3, "NECRON_BLADE", 1), r.totals());
		assertEquals(new Recipes.Slot("GIANT_FRAGMENT_LASER", 1), r.grid().get(0));
		assertEquals(new Recipes.Slot("NECRON_BLADE", 1), r.grid().get(4));
		assertEquals(new Recipes.Slot("GIANT_FRAGMENT_LASER", 2), r.grid().get(8));
		assertNull(r.grid().get(1));
		assertEquals(1, r.makes());
	}

	@Test
	void recipesListWithCountsAndOverrides() {
		// Enchanted items keep their recipes in a "recipes" list (the old parser missed these).
		String json = "{\"recipes\":["
				+ "{\"type\":\"crafting\",\"A2\":\"DIAMOND:32\",\"B1\":\"DIAMOND:32\",\"B2\":\"DIAMOND:32\",\"B3\":\"DIAMOND:32\",\"C2\":\"DIAMOND:32\",\"count\":1},"
				+ "{\"type\":\"crafting\",\"B2\":\"DIAMOND_BLOCK:32\",\"count\":9},"
				+ "{\"type\":\"npc_shop\",\"B2\":\"DIAMOND:1\"},"
				+ "{\"type\":\"crafting\",\"B2\":\"STONE:1\",\"overrideOutputId\":\"SOMETHING_ELSE\"}]}";
		List<Recipes.Recipe> all = Recipes.parseAll(json, "ENCHANTED_DIAMOND");
		assertEquals(2, all.size());
		assertEquals(Map.of("DIAMOND", 160), all.get(0).totals());
		assertEquals(9, all.get(1).makes());
		assertEquals(Map.of("DIAMOND", 160), Recipes.parse(json));
	}

	@Test
	void damageValuesUseHypixelIds() {
		// The repo says INK_SACK-4, Hypixel (prices, names, items in game) says INK_SACK:4.
		var r = Recipes.parseAll("{\"recipe\":{\"A2\":\"INK_SACK-4:32\",\"B2\":\"LOG-1\",\"C2\":\"PET_SKIN_RAT_RAT-STRONAUT:1\"}}", "X").get(0);
		assertEquals(Map.of("INK_SACK:4", 32, "LOG:1", 1, "PET_SKIN_RAT_RAT-STRONAUT", 1), r.totals());
		assertEquals(new Recipes.Slot("INK_SACK:4", 32), r.grid().get(1));
		String json = "{\"recipes\":[{\"type\":\"crafting\",\"A1\":\"LAPIS_BLOCK:1\",\"count\":9,\"overrideOutputId\":\"INK_SACK-4\"}]}";
		assertEquals(9, Recipes.parseAll(json, "INK_SACK:4").get(0).makes());
	}

	@Test
	void forgeRecipe() {
		String json = "{\"recipes\":[{\"type\":\"forge\",\"inputs\":[\"TITANIUM_DRILL_4:1\",\"SKYBLOCK_COIN:50000000\",\"DIVAN_ALLOY:1.0\"],"
				+ "\"count\":1.0,\"overrideOutputId\":\"DIVAN_DRILL\",\"duration\":30}]}";
		var all = Recipes.parseAll(json, "DIVAN_DRILL");
		assertEquals(1, all.size());
		var r = all.get(0);
		assertEquals(30, r.seconds());
		assertEquals(Recipes.Kind.FORGE, r.kind());
		assertEquals(1, r.makes());
		assertEquals(new Recipes.Slot("TITANIUM_DRILL_4", 1), r.grid().get(0));
		assertNull(r.grid().get(3));
		assertEquals(List.of("TITANIUM_DRILL_4", "SKYBLOCK_COIN", "DIVAN_ALLOY"), List.copyOf(r.totals().keySet()));
		assertEquals(1, Recipes.buyPrice(Recipes.COINS));
	}

	@Test
	void katAndTrades() {
		String kat = "{\"recipes\":[{\"type\":\"katgrade\",\"coins\":50000,\"time\":1800,\"input\":\"WOLF;3\",\"output\":\"WOLF;4\",\"items\":[\"ENCHANTED_SPRUCE_LOG:32\"]}]}";
		var r = Recipes.parseAll(kat, "WOLF;4").get(0);
		assertEquals(Recipes.Kind.KAT, r.kind());
		assertEquals(1800, r.seconds());
		assertEquals(Map.of("WOLF;3", 1, "ENCHANTED_SPRUCE_LOG", 32, Recipes.COINS, 50000), r.totals());
		// Crafting comes first; trades whose price varies are left out.
		String trades = "{\"recipes\":[{\"type\":\"trade\",\"cost\":\"LOG-1\",\"min\":65,\"max\":76,\"result\":\"EMERALD\"},"
				+ "{\"type\":\"trade\",\"cost\":\"SPIDER_EYE:117\",\"result\":\"EMERALD\"},{\"type\":\"crafting\",\"A1\":\"EMERALD_BLOCK:1\",\"count\":9}]}";
		var all = Recipes.parseAll(trades, "EMERALD");
		assertEquals(List.of(Recipes.Kind.CRAFT, Recipes.Kind.TRADE), all.stream().map(Recipes.Recipe::kind).toList());
		assertEquals(Map.of("SPIDER_EYE", 117), all.get(1).totals());
	}

	@Test
	void itemsHypixelLeavesOut() {
		assertEquals("Wolf Pet (Common)", ItemRepo.displayName("WOLF;0"));
		assertEquals("Kuudra Key", ItemRepo.displayName("KUUDRA_TIER_KEY"));
		assertEquals("ENCHANTMENT_LIFE_STEAL_2", ExtraItems.marketId("LIFE_STEAL;2"));
		assertEquals("SHARD_SPARROW", ExtraItems.marketId("ATTRIBUTE_SHARD_FIG_COLLECTOR;1"));
		assertEquals("WOLF;4", Recipes.recipeId("PET", "WOLF;4", "[Lvl 100] Wolf"));
		assertEquals("LIFE_STEAL;2", Recipes.recipeId("ENCHANTED_BOOK", "ENCHANTMENT_LIFE_STEAL_2", "Enchanted Book"));
		assertEquals("ENCHANTED_BOOK", Recipes.recipeId("ENCHANTED_BOOK", "ENCHANTMENT_SHARPNESS_5", "Enchanted Book"));
		assertEquals("ATTRIBUTE_SHARD_FIG_COLLECTOR;1", Recipes.recipeId("ATTRIBUTE_SHARD", "ATTRIBUTE_SHARD", "Sparrow Shard"));
		assertEquals("HYPERION", Recipes.recipeId("HYPERION", "HYPERION", "Heroic Hyperion"));
		assertEquals("WOOL:10", Recipes.hypixelId("WOOL-10"));
		assertEquals("CAKE;-1", Recipes.hypixelId("CAKE;-1"));
	}

	@Test
	void itemsWithTheSameName() {
		assertEquals("TERMINATOR", ItemRepo.pick(List.of("STARRED_TERMINATOR", "TERMINATOR"), id -> false, id -> true));
		assertEquals("HAY_BLOCK", ItemRepo.pick(List.of("HAY_BALE", "HAY_BLOCK"), "HAY_BLOCK"::equals, id -> true));
		assertEquals("SALMON_BOOTS_NEW", ItemRepo.pick(List.of("SALMON_BOOTS", "SALMON_BOOTS_NEW"), id -> false, "SALMON_BOOTS_NEW"::equals));
		assertEquals("", ItemRepo.pick(List.of(), id -> true, id -> true));
	}

	@Test
	void junk() {
		assertTrue(Recipes.parseAll("oops", "X").isEmpty());
		assertTrue(Recipes.parseAll("{\"displayname\":\"x\"}", "X").isEmpty());
		assertTrue(Recipes.parse("{\"recipe\":{\"A1\":\"\"}}").isEmpty());
	}
}
