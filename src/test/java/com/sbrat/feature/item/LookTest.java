package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LookTest {
	@Test
	void namesSplitAtTheirCodes() {
		assertEquals(List.of(new LookName.Part("Golden ", 0xFFAA00, ""), new LookName.Part("Blade", 0xFFAA00, "l")), LookName.parse("&6Golden &lBlade"));
		assertEquals(List.of(new LookName.Part("Any", 0xFF8800, ""), new LookName.Part(" color", 0x55FFFF, "")), LookName.parse("&l&#FF8800Any&b color"));
		assertEquals(List.of(new LookName.Part("Plain", -1, "")), LookName.parse("&6&rPlain"));
	}

	@Test
	void textThatIsNoCodeStays() {
		for (String s : List.of("Salt & Pepper", "ends with &", "&#12", "&#nothex!")) {
			assertEquals(List.of(new LookName.Part(s, -1, "")), LookName.parse(s));
		}
		assertTrue(LookName.parse("").isEmpty());
	}

	@Test
	void namesSurviveARoundTrip() {
		for (String s : List.of("&6Golden &lBlade", "&#FF8800Any&b color", "&dHeroic &l&nHyperion&d ✪", "Plain")) assertEquals(s, LookName.codes(LookName.parse(s)));
	}

	@Test
	void pickerColorsConvertBothWays() {
		for (int rgb : new int[]{0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0x123456, 0xFF8800, 0x808080, 0xF17FB0}) {
			float[] c = LookColor.hsv(rgb);
			assertEquals(rgb, LookColor.rgb(c[0], c[1], c[2]), LookColor.hex(rgb));
		}
	}

	@Test
	void dyes() {
		assertEquals(-1, LookColor.dye("", -1, -1, 5));
		assertEquals(0x123456, LookColor.dye("", 0x123456, 0xFFFFFF, 1234));
		assertEquals(0x123456, LookColor.dye("fade", 0x123456, -1, 1234)); // nothing to fade to
		assertEquals(0xFF0000, LookColor.dye("fade", 0xFF0000, 0x0000FF, 0));
		assertEquals(0x0000FF, LookColor.dye("fade", 0xFF0000, 0x0000FF, 2_000));
		assertEquals(LookColor.dye("fade", 0xFF0000, 0x0000FF, 1_000), LookColor.dye("fade", 0xFF0000, 0x0000FF, 3_000));
		Set<Integer> fade = new HashSet<>(), rainbow = new HashSet<>();
		for (int ms = 0; ms < 20_000; ms += 7) {
			fade.add(LookColor.dye("fade", 0xFF0000, 0x0000FF, ms));
			rainbow.add(LookColor.dye("rainbow", -1, -1, ms));
		}
		assertEquals(33, fade.size());
		assertEquals(72, rainbow.size());
	}

	@Test
	void whatTexturePacksAreTold() {
		SkyToolsConfig.ItemLook look = new SkyToolsConfig.ItemLook();
		assertEquals("", PackLooks.wanted(null));
		look.name = "&6Only a name";
		assertEquals("", PackLooks.wanted(look));
		look.model = "skyblock:HYPERION";
		assertEquals("skyblock:hyperion", PackLooks.wanted(look));
		look.model = "skyblock:WOLF;4"; // packs name pets differently
		assertEquals("off", PackLooks.wanted(look));
		look.model = "diamond_sword";
		assertEquals("off", PackLooks.wanted(look));
		look.model = "";
		look.dye = 0xFF0000;
		assertEquals("off", PackLooks.wanted(look));
	}
}
