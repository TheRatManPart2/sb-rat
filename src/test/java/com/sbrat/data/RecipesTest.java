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
		assertEquals(30, r.forgeSeconds());
		assertEquals(1, r.makes());
		assertEquals(new Recipes.Slot("TITANIUM_DRILL_4", 1), r.grid().get(0));
		assertNull(r.grid().get(3));
		assertEquals(List.of("TITANIUM_DRILL_4", "SKYBLOCK_COIN", "DIVAN_ALLOY"), List.copyOf(r.totals().keySet()));
		assertEquals(1, Recipes.buyPrice(Recipes.COINS));
	}

	@Test
	void junk() {
		assertTrue(Recipes.parseAll("oops", "X").isEmpty());
		assertTrue(Recipes.parseAll("{\"displayname\":\"x\"}", "X").isEmpty());
		assertTrue(Recipes.parse("{\"recipe\":{\"A1\":\"\"}}").isEmpty());
	}
}
