package com.sbrat.core;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Draws every registered {@link HudWidget} at its saved position. */
public final class HudManager {
	private static final List<HudWidget> widgets = new ArrayList<>();

	private HudManager() {}

	public static void add(HudWidget widget) {
		widgets.add(widget);
	}

	public static List<HudWidget> widgets() {
		return widgets;
	}

	public static boolean backgrounds() {
		return SkyToolsConfig.get().hud.backgrounds;
	}

	public static void register() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "widgets"), HudManager::render);
	}

	private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() instanceof HudEditorScreen) return;
		Font font = mc.font;
		for (HudWidget w : widgets) {
			try {
				if (!w.enabled() || !w.visible()) continue;
				List<Component> lines = w.lines();
				if (lines.isEmpty()) continue;
				float scale = scaleOf(w.id);
				int[] pos = position(w, font, lines, g.guiWidth(), g.guiHeight());
				g.pose().pushMatrix();
				g.pose().translate(pos[0], pos[1]);
				g.pose().scale(scale, scale);
				w.draw(g, font, 0, 0, lines);
				g.pose().popMatrix();
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("HUD widget {} failed", w.id, e);
			}
		}
	}

	/** Saved position, clamped so the (scaled) widget stays on screen. */
	public static int[] position(HudWidget w, Font font, List<Component> lines, int screenW, int screenH) {
		SkyToolsConfig.HudPos p = SkyToolsConfig.get().hudPositions.get(w.id);
		float scale = scaleOf(w.id);
		int width = Math.round(w.width(font, lines) * scale);
		int height = Math.round(w.height(font, lines) * scale);
		int x, y;
		if (p != null) {
			x = p.x;
			y = p.y;
		} else {
			int[] d = w.defaultPosition(screenW, screenH, width, height);
			x = d[0];
			y = d[1];
		}
		x = Math.max(0, Math.min(x, Math.max(0, screenW - width)));
		y = Math.max(0, Math.min(y, Math.max(0, screenH - height)));
		return new int[]{x, y};
	}

	public static void setPosition(HudWidget w, int x, int y) {
		SkyToolsConfig.get().hudPositions.put(w.id, new SkyToolsConfig.HudPos(x, y));
	}

	public static float scaleOf(String id) {
		Float s = SkyToolsConfig.get().hudScales.get(id);
		return s == null ? 1f : Math.max(0.5f, Math.min(2f, s));
	}

	public static void nudgeScale(HudWidget w, double delta) {
		float next = Math.round((scaleOf(w.id) + (delta > 0 ? 0.1f : -0.1f)) * 10f) / 10f;
		SkyToolsConfig.get().hudScales.put(w.id, Math.max(0.5f, Math.min(2f, next)));
	}
}
