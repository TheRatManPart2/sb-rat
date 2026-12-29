package com.sbrat.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecentErrorsTest {
	private static final Predicate<String> OURS = c -> c.startsWith("com.sbrat.") && !c.startsWith("com.sbrat.addon.");

	@Test
	void onlyKindsAndStatusesOfTheValuesAreKept() {
		assertEquals(" (IOException, HTTP 503)", RecentErrors.details(new Object[]{"Bob",
				"java.io.IOException: HTTP 503 from https://example.com/player/Bob"}));
		assertEquals("", RecentErrors.details(new Object[]{"C:\\Users\\bob\\sbrat.json", 42, null}));
		assertEquals("", RecentErrors.details(null));
	}

	@Test
	void otherModsAreNotNamed() {
		StackTraceElement[] trace = {frame("com.sbrat.core.Ui", "text"), frame("com.sbrat.addon.Box", "draw"),
				frame("org.other.Thing", "run"), frame("net.minecraft.client.Minecraft", "handler$abc$othermod$tick"),
				frame("net.minecraft.client.Minecraft", "tick")};
		assertEquals(List.of("com.sbrat.core.Ui.text:7", "(another mod)", "net.minecraft.client.Minecraft.(another mod):7",
				"net.minecraft.client.Minecraft.tick:7"), RecentErrors.frames(trace, OURS));
		assertEquals("Tooltip helper com.sbrat.feature.item.Museum failed",
				RecentErrors.withoutForeignClasses("Tooltip helper com.sbrat.feature.item.Museum$$Lambda/0x0000123 failed", OURS));
		assertEquals("Tooltip helper another mod failed", RecentErrors.withoutForeignClasses("Tooltip helper org.other.mod.Thing failed", OURS));
	}

	@Test
	void anAddonsErrorIsNoticed() {
		var e = new IllegalStateException();
		e.setStackTrace(new StackTraceElement[]{frame("com.sbrat.core.Ui", "text"), frame("com.sbrat.addon.Box", "draw")});
		assertTrue(RecentErrors.fromOtherMod(e, OURS));
		e.setStackTrace(new StackTraceElement[]{frame("com.sbrat.core.Ui", "text"), frame("net.minecraft.client.Minecraft", "tick")});
		assertFalse(RecentErrors.fromOtherMod(e, OURS));
	}

	private static StackTraceElement frame(String c, String method) {
		return new StackTraceElement(c, method, "X.java", 7);
	}
}
