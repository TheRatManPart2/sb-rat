package com.sbrat.feature.rift;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MirrorverseTest {
	@Test
	void danceLinesShowNowAndNext() {
		assertEquals(List.of("MOVE", "MOVE", "MOVE", "MOVE"), Mirrorverse.danceLines(0));
		assertEquals("SNEAK JUMP", Mirrorverse.danceLines(13).getFirst());
		assertEquals(List.of("PUNCH"), Mirrorverse.danceLines(Mirrorverse.DANCE.size() - 1));
		assertTrue(Mirrorverse.danceLines(Mirrorverse.DANCE.size()).isEmpty());
	}

	@Test
	void danceSounds() {
		assertTrue(Mirrorverse.danceSuccess("block.note_block.bass", 0.6984127f, 1f));
		assertTrue(Mirrorverse.danceSuccess("block.note_block.bass", 0.52380955f, 1f));
		assertFalse(Mirrorverse.danceSuccess("block.note_block.bass", 1f, 1f));
		assertTrue(Mirrorverse.danceFail("entity.player.burp", 1f, 0.8f));
		assertTrue(Mirrorverse.danceFail("entity.player.levelup", 1.8412699f, 1f));
		assertFalse(Mirrorverse.danceFail("entity.player.levelup", 1f, 1f));
	}
}
