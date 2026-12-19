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
				+ "{\"type\":\"forge\",\"B2\":\"DIAMOND:1\"},"
				+ "{\"type\":\"crafting\",\"B2\":\"STONE:1\",\"overrideOutputId\":\"SOMETHING_ELSE\"}]}";
		List<Recipes.Recipe> all = Recipes.parseAll(json, "ENCHANTED_DIAMOND");
		assertEquals(2, all.size());
		assertEquals(Map.of("DIAMOND", 160), all.get(0).totals());
		assertEquals(9, all.get(1).makes());
		assertEquals(Map.of("DIAMOND", 160), Recipes.parse(json));
	}

	@Test
	void junk() {
		assertTrue(Recipes.parseAll("oops", "X").isEmpty());
		assertTrue(Recipes.parseAll("{\"displayname\":\"x\"}", "X").isEmpty());
		assertTrue(Recipes.parse("{\"recipe\":{\"A1\":\"\"}}").isEmpty());
	}
}
