package com.sbrat.core;

import com.sbrat.core.ChatCoords.Found;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatCoordsTest {
	private static Found one(String text) {
		List<Found> all = ChatCoords.find(text, true);
		assertEquals(1, all.size(), text + " -> " + all);
		return all.get(0);
	}

	private static void spot(int x, int y, int z, String note, String text) {
		assertEquals(new Found(x, y, z, note), one(text), text);
	}

	private static void none(String text) {
		assertEquals(List.of(), ChatCoords.find(text, true), text);
	}

	@Test
	void labelled() {
		spot(10, 70, -5, "Inquisitor here!", "x: 10, y: 70, z: -5 Inquisitor here!");
		spot(10, 70, -5, "Lapis Corpse", "x: 10, y: 70, z: -5 | (Lapis Corpse)");
		spot(10, 70, -5, "", "x:10 y:70 z:-5");
		spot(10, 70, -5, "", "X=10 Y=70 Z=-5");
		spot(10, 70, -5, "", "x 10 | y 70 | z -5");
		spot(10, 70, -5, "", "x10, y70, z-5");
		spot(10, 70, -5, "worm", "x: 10.53, y: 70.0, z: -5.25 worm");
	}

	@Test
	void notesBeforeTheNumbers() {
		spot(10, 70, -5, "inquis", "inquis at x: 10, y: 70, z: -5");
		spot(10, 70, -5, "inquis", "inquis coords: x: 10, y: 70, z: -5 come quick!!");
		spot(-10, 70, 15, "MINOS INQUISITOR", "A MINOS INQUISITOR has spawned near [Foraging Island ] at Coords -10 70 15");
		spot(10, 70, -5, "", "I'm at x: 10, y: 70, z: -5 come here pls");
	}

	@Test
	void plainNumbers() {
		spot(-123, 70, 45, "", "-123 70 45");
		spot(-123, 70, 45, "ghost", "ghost -123, 70, 45");
		spot(-123, 70, 45, "", "(-123, 70, 45)");
		spot(-123, 70, 45, "", "[-123/70/45]");
		spot(523, 110, 640, "jungle temple", "523 110 640 jungle temple");
		spot(20, 70, 45, "fairy", "fairy at 20 70 45");
		spot(-123, 70, 45, "", "-123.5 70.0 45.5.");
	}

	@Test
	void teleportCommand() {
		spot(-12, 70, 45, "", "/execute in minecraft:overworld run tp @s -12.51 70.00 45.30 90.00 12.50");
	}

	@Test
	void numbersThatAreNotPlaces() {
		none("3 2 1 go");
		none("1 2 3 4");
		none("-100 70 200 5");
		none("1,250,000 for it");
		none("120,000,000");
		none("selling 200 100 300");
		none("lvl 100 50 200");
		none("got 200 100 300k");
		none("2026 12 25");
		none("12.5.2026 200 100");
		none("150 900 200");
		none("200 100 300%");
		none("Meet at 5");
		assertEquals(List.of(), ChatCoords.find("-123 70 45", false));
	}

	@Test
	void severalInOneMessage() {
		assertEquals(List.of(new Found(300, 100, 400, "temple"), new Found(500, 90, 600, "divan")),
				ChatCoords.find("temple 300 100 400, divan 500 90 600", true));
		assertEquals(List.of(new Found(300, 100, 400, "temple"), new Found(500, 90, 600, "divan")),
				ChatCoords.find("300 100 400 temple | 500 90 600 divan", true));
		assertEquals(List.of(new Found(1, 2, 3, "a chest"), new Found(4, 5, 6, "b")),
				ChatCoords.find("x: 1, y: 2, z: 3 a chest; x: 4, y: 5, z: 6 b", true));
	}

	@Test
	void hostileInputIsQuick() {
		assertTimeoutPreemptively(java.time.Duration.ofSeconds(2), () -> {
			ChatCoords.find("1 ".repeat(500), true);
			ChatCoords.find("x: 1 y: ".repeat(120), true);
			ChatCoords.find("a has just spawned ".repeat(50), true);
			ChatCoords.find("tp @s 1 ".repeat(120), true);
		});
	}
}
