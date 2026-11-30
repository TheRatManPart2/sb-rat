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

	/** Drawn just under the chat, so the chat and the tab list stay readable on top of HUD boxes. */
	public static void register() {
		HudElementRegistry.attachElementBefore(net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "widgets"), HudManager::render);
	}

	private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() instanceof HudEditorScreen) return;
		// the tab list covers most of the screen while Tab is held: keep the HUD out of its way
		if (mc.options.keyPlayerList.isDown() && com.sbrat.util.SkyblockState.onHypixel()) return;
		Font font = mc.font;
		List<HudWidget> shown = new ArrayList<>();
		List<List<Component>> shownLines = new ArrayList<>();
		for (HudWidget w : widgets) {
			try {
				if (!w.enabled() || !w.visible()) continue;
				List<Component> lines = w.lines();
				if (lines.isEmpty()) continue;
				shown.add(w);
				shownLines.add(lines);
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("HUD widget {} failed", w.id, e);
			}
		}
		List<int[]> placed = layout(shown, shownLines, font, g.guiWidth(), g.guiHeight());
		for (int i = 0; i < shown.size(); i++) {
			HudWidget w = shown.get(i);
			try {
				float scale = scaleOf(w.id);
				g.pose().pushMatrix();
				g.pose().translate(placed.get(i)[0], placed.get(i)[1]);
				g.pose().scale(scale, scale);
				w.draw(g, font, 0, 0, shownLines.get(i));
				g.pose().popMatrix();
			} catch (RuntimeException e) {
				SkyTools.LOGGER.error("HUD widget {} failed", w.id, e);
			}
		}
	}

	/**
	 * Where each of these boxes goes this frame, so none of them overlap. Boxes you placed yourself stay where you
	 * put them; the others start at their default spot and slide down past anything in the way (to the next column
	 * if they'd go off the bottom). Returns {x, y} per box, in order.
	 */
	public static List<int[]> layout(List<HudWidget> shown, List<List<Component>> lines, Font font, int screenW, int screenH) {
		int n = shown.size();
		int[][] rects = new int[n][]; // x, y, w, h
		List<int[]> taken = new ArrayList<>();
		for (int pass = 0; pass < 2; pass++) { // your boxes first, then the defaults around them
			for (int i = 0; i < n; i++) {
				HudWidget w = shown.get(i);
				boolean mine = SkyToolsConfig.get().hudPositions.containsKey(w.id);
				if (mine != (pass == 0)) continue;
				float scale = scaleOf(w.id);
				int bw = Math.round(w.width(font, lines.get(i)) * scale), bh = Math.round(w.height(font, lines.get(i)) * scale);
				int[] p = position(w, font, lines.get(i), screenW, screenH);
				if (!mine) p = freeSpot(p[0], p[1], bw, bh, taken, screenW, screenH);
				rects[i] = new int[]{p[0], p[1], bw, bh};
				taken.add(rects[i]);
			}
		}
		List<int[]> out = new ArrayList<>(n);
		for (int[] r : rects) out.add(new int[]{r[0], r[1]});
		return out;
	}

	/** The first spot at or below (x, y) where a w×h box doesn't touch any taken box. Public for the self-test. */
	public static int[] freeSpot(int x, int y, int w, int h, List<int[]> taken, int screenW, int screenH) {
		for (int tries = 0; tries < 64; tries++) {
			int[] hit = null;
			for (int[] t : taken) {
				if (x < t[0] + t[2] + 2 && x + w + 2 > t[0] && y < t[1] + t[3] + 2 && y + h + 2 > t[1]) {
					hit = t;
					break;
				}
			}
			if (hit == null) return clamp(x, y, w, h, screenW, screenH);
			y = hit[1] + hit[3] + 2;
			if (y + h > screenH) { // no room below: next column, back near the top
				x = hit[0] + hit[2] + 4;
				y = 4;
				if (x + w > screenW) return clamp(x, y, w, h, screenW, screenH);
			}
		}
		return clamp(x, y, w, h, screenW, screenH);
	}

	/**
	 * Where to draw a widget. A saved position is kept relative to the screen edge the box was placed against:
	 * a box on the right keeps its right edge where you put it, a box near the bottom keeps its bottom edge.
	 * So when a box changes size (the scoreboard gaining a line or a wider value) it grows away from that
	 * edge and snaps back to the same spot when it shrinks, instead of drifting. Clamped to stay on screen.
	 */
	public static int[] position(HudWidget w, Font font, List<Component> lines, int screenW, int screenH) {
		SkyToolsConfig.HudPos p = SkyToolsConfig.get().hudPositions.get(w.id);
		float scale = scaleOf(w.id);
		int width = Math.round(w.width(font, lines) * scale);
		int height = Math.round(w.height(font, lines) * scale);
		if (p != null) {
			if (!p.anchored) {
				// Saved by an older version as a plain top-left corner: convert once, keeping it where it is now.
				SkyToolsConfig.HudPos converted = anchor(p.x, p.y, width, height, screenW, screenH);
				p.x = converted.x;
				p.y = converted.y;
				p.right = converted.right;
				p.bottom = converted.bottom;
				p.anchored = true;
				SkyToolsConfig.save();
			}
			return resolve(p, width, height, screenW, screenH);
		}
		int[] d = w.defaultPosition(screenW, screenH, width, height);
		return clamp(d[0], d[1], width, height, screenW, screenH);
	}

	/** Turns a saved, edge-anchored position into a top-left corner for this size. Public for the self-test. */
	public static int[] resolve(SkyToolsConfig.HudPos p, int width, int height, int screenW, int screenH) {
		int x = p.right ? screenW - p.x - width : p.x;
		int y = p.bottom ? screenH - p.y - height : p.y;
		return clamp(x, y, width, height, screenW, screenH);
	}

	/**
	 * A top-left corner -> a position anchored to the nearest edges: right if the box's middle is in the right
	 * half of the screen, bottom if it's in the bottom third. Public for the self-test.
	 */
	public static SkyToolsConfig.HudPos anchor(int x, int y, int width, int height, int screenW, int screenH) {
		boolean right = x + width / 2.0 > screenW / 2.0;
		boolean bottom = y + height / 2.0 > screenH * 2 / 3.0;
		SkyToolsConfig.HudPos p = new SkyToolsConfig.HudPos(right ? screenW - x - width : x, bottom ? screenH - y - height : y);
		p.right = right;
		p.bottom = bottom;
		p.anchored = true;
		return p;
	}

	private static int[] clamp(int x, int y, int width, int height, int screenW, int screenH) {
		x = Math.max(0, Math.min(x, Math.max(0, screenW - width)));
		y = Math.max(0, Math.min(y, Math.max(0, screenH - height)));
		return new int[]{x, y};
	}

	/** Saves where a box was dropped (its scaled size and the screen size decide which edges it sticks to). */
	public static void setPosition(HudWidget w, int x, int y, int width, int height, int screenW, int screenH) {
		int[] c = clamp(x, y, width, height, screenW, screenH);
		SkyToolsConfig.get().hudPositions.put(w.id, anchor(c[0], c[1], width, height, screenW, screenH));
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
