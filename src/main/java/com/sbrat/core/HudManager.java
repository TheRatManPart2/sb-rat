package com.sbrat.core;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.ClientTicks;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.List;

/** Draws every registered {@link HudWidget} at its saved position. */
public final class HudManager {
	private static final List<HudWidget> widgets = new ArrayList<>();

	/** A box that's on screen: where it goes and what it says. */
	private record Box(HudWidget widget, int x, int y, List<Component> lines) {}

	/** The boxes on screen, and the tick, screen size, GUI scale and font they were worked out for. */
	private static List<Box> ready = List.of();
	private static int readyAt = -1, readyWidth, readyHeight, readyScale, readyFont;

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
		// What the boxes say changes at most once a tick, so work it out once and draw the same boxes until the next one.
		int width = g.guiWidth(), height = g.guiHeight(), scale = (int) mc.getWindow().getGuiScale(), letters = RichText.fontVersion();
		if (readyAt != ClientTicks.now() || width != readyWidth || height != readyHeight || scale != readyScale || letters != readyFont) {
			collect(font, width, height);
			readyAt = ClientTicks.now();
			readyWidth = width;
			readyHeight = height;
			readyScale = scale;
			readyFont = letters;
		}
		for (Box b : ready) drawBox(g, font, b.widget, b.x, b.y, b.lines);
	}

	/** Forgets the boxes worked out last (you've left the world they were for). */
	public static void forget() {
		ready = List.of();
		readyAt = -1;
	}

	/** Asks every box what to show and where it goes. */
	private static void collect(Font font, int screenW, int screenH) {
		List<HudWidget> shown = new ArrayList<>();
		List<List<Component>> shownLines = new ArrayList<>();
		for (HudWidget w : widgets) {
			try {
				if (!w.enabled() || HudPresets.hidden(w.id) || !w.visible()) continue;
				List<Component> lines = w.lines();
				if (lines.isEmpty()) continue;
				shown.add(w);
				shownLines.add(lines);
			} catch (RuntimeException e) {
				ErrorLog.once("HUD box " + w.id, e);
			}
		}
		List<int[]> placed = layout(shown, shownLines, font, screenW, screenH);
		List<Box> boxes = new ArrayList<>(shown.size());
		for (int i = 0; i < shown.size(); i++) {
			boxes.add(new Box(shown.get(i), placed.get(i)[0], placed.get(i)[1], shownLines.get(i)));
		}
		ready = boxes;
	}

	/**
	 * Draws one box with its top-left corner at (x, y), at its saved size. If it breaks halfway, everything drawn
	 * after it still ends up in the right place.
	 */
	static void drawBox(GuiGraphicsExtractor g, Font font, HudWidget w, int x, int y, List<Component> lines) {
		float scale = scaleOf(w.id);
		Matrix3x2f before = new Matrix3x2f(g.pose());
		g.pose().pushMatrix();
		try {
			g.pose().translate(x, y);
			g.pose().scale(scale, scale);
			w.draw(g, font, 0, 0, lines);
		} catch (RuntimeException e) {
			ErrorLog.once("HUD box " + w.id, e);
		} finally {
			g.pose().popMatrix();
			g.pose().set(before); // a box that broke inside its own push leaves one too many: go back to where we were
		}
	}

	/**
	 * Where each of these boxes goes this frame: every box sits at its own spot (where you put it, or its default)
	 * and stays there. Boxes don't slide around each other, so they can overlap; move them in the HUD editor.
	 * Returns {x, y} per box, in order.
	 */
	public static List<int[]> layout(List<HudWidget> shown, List<List<Component>> lines, Font font, int screenW, int screenH) {
		List<int[]> out = new ArrayList<>(shown.size());
		for (int i = 0; i < shown.size(); i++) {
			HudWidget w = shown.get(i);
			try {
				out.add(position(w, font, lines.get(i), screenW, screenH));
			} catch (RuntimeException e) {
				ErrorLog.once("HUD box " + w.id, e);
				out.add(new int[]{w.defaultX, w.defaultY});
			}
		}
		return out;
	}

	/**
	 * Where to draw a widget. A saved position is kept relative to the screen edge the box was placed against:
	 * a box on the right keeps its right edge where you put it, a box near the bottom keeps its bottom edge.
	 * So when a box changes size (the scoreboard gaining a line or a wider value) it grows away from that
	 * edge and snaps back to the same spot when it shrinks, instead of drifting. Clamped to stay on screen.
	 */
	public static int[] position(HudWidget w, Font font, List<Component> lines, int screenW, int screenH) {
		SkyToolsConfig.HudPos p = HudPresets.position(w.id);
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
		HudPresets.positionsFor(w.id).put(w.id, anchor(c[0], c[1], width, height, screenW, screenH));
	}

	public static float scaleOf(String id) {
		Float s = HudPresets.scale(id);
		return s == null ? 1f : Math.max(0.5f, Math.min(2f, s));
	}

	public static void nudgeScale(HudWidget w, double delta) {
		float next = Math.round((scaleOf(w.id) + (delta > 0 ? 0.1f : -0.1f)) * 10f) / 10f;
		HudPresets.scalesFor(w.id).put(w.id, Math.max(0.5f, Math.min(2f, next)));
	}
}
