package com.sbrat.feature.misc;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Zoom: hold V (Controls › SB-Rat) to zoom in, scroll while zoomed to zoom further or less, let go to zoom out.
 * It eases in and out, and the mouse slows down while zoomed so aiming stays steady. Only the view changes.
 */
public final class Zoom {
	public static final double MIN = 1.5, MAX = 50;

	private static boolean toggled, wasActive;
	private static double level = 4;
	private static double shown = 1;
	private static long lastFrame, changedAt;

	private Zoom() {}

	public static void init() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "zoom"), (g, delta) -> {
			if (System.currentTimeMillis() - changedAt > 1200 || !active()) return;
			var font = Minecraft.getInstance().font;
			String text = String.format(java.util.Locale.ROOT, "%.1fx", level);
			g.text(font, text, (g.guiWidth() - font.width(text)) / 2, g.guiHeight() / 2 + 10, Theme.TEXT, true);
		});
	}

	/** Zoomed in right now (key held, or toggled on). */
	public static boolean active() {
		Minecraft mc = Minecraft.getInstance();
		var c = SkyToolsConfig.get().misc;
		if (!c.zoom || mc.player == null || mc.gui.screen() != null || Keybinds.zoom == null) return false;
		return c.zoomToggle ? toggled : Keybinds.zoom.isDown();
	}

	public static void tick(Minecraft mc) {
		if (Keybinds.zoom == null) return;
		while (Keybinds.zoom.consumeClick()) {
			if (SkyToolsConfig.get().misc.zoomToggle && mc.gui.screen() == null) toggled = !toggled;
		}
		boolean now = active();
		if (now && !wasActive) level = SkyToolsConfig.get().misc.zoomLevel; // each zoom starts at your usual level
		wasActive = now;
	}

	/** The field of view to use (called from CameraZoomMixin every frame). */
	public static float fov(float fov) {
		long now = System.nanoTime();
		double dt = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1e9);
		lastFrame = now;
		double target = active() ? level : 1;
		if (SkyToolsConfig.get().misc.zoomSmooth) shown += (target - shown) * Math.min(1, dt * 14);
		else shown = target;
		if (Math.abs(shown - target) < 0.001) shown = target;
		return shown <= 1.0001 ? fov : (float) (fov / shown);
	}

	/** Scrolling while zoomed changes the zoom (and doesn't change your hotbar slot). Returns true if used. */
	public static boolean scroll(double amount) {
		if (amount == 0 || !active() || !SkyToolsConfig.get().misc.zoomScroll) return false;
		level = step(level, amount);
		changedAt = System.currentTimeMillis();
		return true;
	}

	/** One scroll notch further in (up) or out (down), within 1.5×–50×. Public for the self-test. */
	public static double step(double level, double amount) {
		return Math.max(MIN, Math.min(MAX, level * (amount > 0 ? 1.2 : 1 / 1.2)));
	}

	/** Mouse sensitivity while zoomed, so turning feels as fast on screen as without zoom. */
	public static double sensitivity(double s) {
		if (shown <= 1.01 || !SkyToolsConfig.get().misc.zoomSensitivity) return s;
		return slowed(s, shown);
	}

	/**
	 * The sensitivity that turns {@code zoom} times slower. Minecraft turns by (0.6·s + 0.2)³, so solve for the
	 * new s. Public for the self-test.
	 */
	public static double slowed(double s, double zoom) {
		double base = 0.6 * s + 0.2;
		return Math.max(0, (base * Math.cbrt(1 / zoom) - 0.2) / 0.6);
	}
}
