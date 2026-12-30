package com.sbrat.data;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeorgePricesTest {
	@Test
	void byTypeAndRarity() {
		assertEquals(25_000, GeorgePrices.price("GHOUL", "COMMON"));
		assertEquals(5_000_000, GeorgePrices.price("PHOENIX", "VERY SPECIAL"));
		assertEquals(50_000, GeorgePrices.price(JsonParser.parseString("{\"type\":\"WOLF\",\"tier\":\"LEGENDARY\"}").getAsJsonObject()));
	}

	@Test
	void unknownPets() {
		assertTrue(Double.isNaN(GeorgePrices.price("BINGO", "COMMON")));
		assertTrue(Double.isNaN(GeorgePrices.price("GHOUL", "MYTHIC")));
		assertTrue(Double.isNaN(GeorgePrices.price(null)));
	}
}
