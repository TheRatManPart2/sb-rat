package com.sbrat.core;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Things SB-Rat draws on top of a screen (the chest value box, inventory tabs, solver highlights…). They're drawn
 * after the screen but before its tooltips (see ScreenOverlayMixin), so an item's tooltip is never covered.
 * Register from ScreenEvents.AFTER_INIT; the list is cleared whenever the screen is set up again.
 */
public final class ScreenOverlays {
	@FunctionalInterface
	public interface Overlay {
		void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta);
	}

	private static final Map<Screen, List<Overlay>> OVERLAYS = new WeakHashMap<>();

	private ScreenOverlays() {}

	public static void init() {
		ScreenEvents.BEFORE_INIT.register((mc, screen, w, h) -> OVERLAYS.remove(screen));
	}

	public static void add(Screen screen, Overlay overlay) {
		OVERLAYS.computeIfAbsent(screen, s -> new ArrayList<>()).add(overlay);
	}

	/** Called from ScreenOverlayMixin, right before the screen draws its tooltips. */
	public static void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		List<Overlay> list = OVERLAYS.get(screen);
		if (list == null) return;
		for (Overlay o : List.copyOf(list)) {
			Matrix3x2f before = new Matrix3x2f(g.pose());
			try {
				o.draw(screen, g, mouseX, mouseY, delta);
			} catch (RuntimeException e) {
				ErrorLog.once("Screen overlay " + o.getClass().getName(), e);
				g.pose().set(before);
			}
		}
	}
}
