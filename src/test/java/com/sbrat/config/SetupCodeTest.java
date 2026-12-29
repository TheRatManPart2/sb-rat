package com.sbrat.config;

import com.sbrat.config.SkyToolsConfig.HudPos;
import com.sbrat.config.SkyToolsConfig.HudPreset;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetupCodeTest {
	private static final Set<String> BOXES = Set.of("pet", "clock", "skill_tracker", "dungeon_map");

	private static HudPos at(int x, int y, boolean right, boolean bottom) {
		HudPos p = new HudPos(x, y);
		p.right = right;
		p.bottom = bottom;
		p.anchored = true;
		return p;
	}

	private static SetupCode sample() {
		SetupCode c = new SetupCode();
		c.theme = "Ocean";
		c.font = "Open Sans";
		c.smartPresets = false;
		c.boxes.put("pet", true);
		c.boxes.put("skill_tracker", false);
		c.positions.put("skill_tracker", at(4, 120, true, true));
		c.scales.put("skill_tracker", 1.3f);
		c.scales.put("clock", 0.5f);
		HudPreset dungeons = new HudPreset();
		dungeons.hidden.put("pet", true);
		dungeons.hidden.put("clock", false);
		dungeons.positions.put("clock", at(7, 9, false, false));
		c.presets.put("DUNGEONS", dungeons);
		return c;
	}

	@Test
	void comesBackTheSame() {
		String code = sample().write();
		SetupCode back = SetupCode.read(code, BOXES::contains);
		assertNotNull(back);
		assertEquals(code, back.write());
		assertEquals("Open Sans", SetupCode.pick(back.font, List.of("Inter", "Open Sans"), "Minecraft"));
		assertFalse(back.smartPresets);
		HudPos p = back.positions.get("skill_tracker");
		assertTrue(p.right && p.bottom && p.anchored && p.x == 4 && p.y == 120);
		assertEquals(1.3f, back.scales.get("skill_tracker"));
		assertNull(back.positions.get("clock"));
		assertEquals(true, back.presets.get("DUNGEONS").hidden.get("pet"));
		assertEquals(7, back.presets.get("DUNGEONS").positions.get("clock").x);
	}

	@Test
	void survivesDiscord() {
		String code = sample().write();
		assertFalse(code.contains("_") || code.contains("*") || code.contains(" ") || code.contains(":"));
		String wrapped = "`" + code.substring(0, 30) + "\n  " + code.substring(30) + "`";
		assertEquals(code, SetupCode.read(wrapped, BOXES::contains).write());
	}

	@Test
	void badPartsAreSkipped() {
		SetupCode c = SetupCode.read("SBR1;theme=Nope;on=pet,virus;at=pet,L99999999999,T1,900;at=pet;at=clock,Lx,T2;in=MOON;hide=pet;at=pet,L1,T1;new=1;;=", BOXES::contains);
		assertNotNull(c);
		assertEquals("Mono", SetupCode.pick(c.theme, List.of("Original", "Mono"), "Mono"));
		assertEquals(Set.of("pet"), c.boxes.keySet());
		assertTrue(c.positions.isEmpty() && c.presets.isEmpty());
		assertEquals(2f, c.scales.get("pet"));
	}

	@Test
	void otherTextIsNotACode() {
		assertNull(SetupCode.read(null, BOXES::contains));
		assertNull(SetupCode.read("", BOXES::contains));
		assertNull(SetupCode.read("hello there", BOXES::contains));
		assertNull(SetupCode.read("SBR1;" + "a".repeat(20_000), BOXES::contains));
	}
}
