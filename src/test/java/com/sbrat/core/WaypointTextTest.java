package com.sbrat.core;

import com.sbrat.core.WaypointText.Spot;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaypointTextTest {
	@Test
	void copiedListComesBackTheSame() {
		List<Spot> spots = List.of(new Spot("Home | base (old)", 1, 70, -3, 0x55FFFF), new Spot("x: 5 thing at", -200, 90, 12, 0x000001));
		String text = WaypointText.line(spots.get(0)) + "\r\n" + WaypointText.line(spots.get(1)) + "\n";
		assertEquals(spots, WaypointText.parse(text));
	}

	@Test
	void looseLines() {
		assertEquals(List.of(new Spot("temple", 300, 100, 400, WaypointText.DEFAULT_COLOR), new Spot("", -5, 70, 12, WaypointText.DEFAULT_COLOR)),
				WaypointText.parse("my list\ntemple 300 100 400\n\n-5 70 12"));
	}

	@Test
	void json() {
		assertEquals(List.of(new Spot("1", 10, 70, -5, 0x00FF00), new Spot("Two", -2, 5, 6, 0xFF0000), new Spot("", 7, 8, 9, WaypointText.DEFAULT_COLOR)),
				WaypointText.parse("[{\"x\":10,\"y\":70,\"z\":-5,\"r\":0,\"g\":1,\"b\":0,\"options\":{\"name\":\"1\"}},"
						+ "{\"x\":-1.5,\"y\":5,\"z\":6,\"name\":\"§aTwo\",\"color\":16711680},{\"x\":7,\"y\":8,\"z\":9},{\"x\":\"no\"},3]"));
	}

	@Test
	void junk() {
		assertEquals(List.of(), WaypointText.parse(null));
		assertEquals(List.of(), WaypointText.parse(""));
		assertEquals(List.of(), WaypointText.parse("{broken"));
		assertEquals(List.of(), WaypointText.parse("[".repeat(50_000)));
		assertEquals(List.of(), WaypointText.parse("[{\"x\":1e99,\"y\":1,\"z\":1}]"));
	}
}
