package com.sbrat.core;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Drag HUD widgets around. Opened with /sbrat hud. */
public class HudEditorScreen extends Screen {
	private final Screen parent;
	private HudWidget dragging;
	private int dragOffsetX;
	private int dragOffsetY;

	public HudEditorScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("SB-Rat HUD editor"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		// Toolbar in the middle of the screen, where HUD boxes rarely sit (they hug the edges).
		int y = height / 2 + 14;
		addRenderableWidget(Ui.button(Component.literal("Reset all"), width / 2 - 82, y, 80, 18, Ui.Kind.NEUTRAL, b -> {
			SkyToolsConfig c = SkyToolsConfig.get();
			if (c.hudPositions.isEmpty() && c.hudScales.isEmpty()) return;
			var positions = new java.util.HashMap<>(c.hudPositions);
			var scales = new java.util.HashMap<>(c.hudScales);
			c.hudPositions.clear();
			c.hudScales.clear();
			undo.addLast(() -> {
				SkyToolsConfig now = SkyToolsConfig.get();
				now.hudPositions.clear();
				now.hudPositions.putAll(positions);
				now.hudScales.clear();
				now.hudScales.putAll(scales);
				say("Your layout is back");
			});
			say("Reset every box · Ctrl+Z to undo");
		}));
		addRenderableWidget(Ui.button(Component.literal("Done"), width / 2 + 2, y, 80, 18, Ui.Kind.PRIMARY, b -> onClose()));
	}

	private List<Component> linesFor(HudWidget w) {
		try {
			List<Component> live = w.visible() ? w.lines() : List.of();
			return (live.isEmpty() ? w.exampleLines() : live).stream().map(Ui::bold).toList();
		} catch (RuntimeException e) {
			ErrorLog.once("HUD box " + w.id, e);
			return List.of(Component.literal(w.title));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		Font font = Ui.FONT;
		java.util.Map<HudWidget, int[]> placed = placed();
		for (HudWidget w : HudManager.widgets()) {
			if (!w.enabled()) continue;
			List<Component> lines = linesFor(w);
			float scale = HudManager.scaleOf(w.id);
			int[] pos = placed.get(w);
			int ww = Math.round(w.width(font, lines) * scale);
			int hh = Math.round(w.height(font, lines) * scale);
			boolean hovered = mouseX >= pos[0] && mouseX < pos[0] + ww && mouseY >= pos[1] && mouseY < pos[1] + hh;

			HudManager.drawBox(g, font, w, pos[0], pos[1], lines);

			boolean deleting = hovered && deleteHeld();
			int border = deleting ? 0xFFFF5555 : hovered || w == dragging ? 0xFFFFFF55 : 0x80FFFFFF;
			if (deleting) g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + hh, 0x40FF5555);
			g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + 1, border);
			g.fill(pos[0], pos[1] + hh - 1, pos[0] + ww, pos[1] + hh, border);
			g.fill(pos[0], pos[1], pos[0] + 1, pos[1] + hh, border);
			g.fill(pos[0] + ww - 1, pos[1], pos[0] + ww, pos[1] + hh, border);
			if (hovered || w == dragging) {
				String tag = deleting ? w.title + " §c· click to turn off" : w.title + " §7" + Math.round(scale * 100) + "%";
				g.text(font, tag, pos[0], pos[1] - 10, deleting ? 0xFFFF5555 : 0xFFFFFF55, true);
			}
		}
		String help = System.currentTimeMillis() < messageUntil ? message
				: "Drag to move · scroll to resize · right-click to reset · Del+click to hide";
		int tw = font.width(help) + 12;
		Theme.soft(g, width / 2 - tw / 2, height / 2 - 4, tw, 14, Theme.HUD_BG);
		g.centeredText(font, Component.literal(help), width / 2, height / 2 - 1, 0xFFC8C8D8);
	}

	/** How to undo each reset and each box turned off, newest last (Ctrl+Z runs the last one). */
	private final java.util.ArrayDeque<Runnable> undo = new java.util.ArrayDeque<>();
	private String message = "";
	private long messageUntil;

	private boolean deleteHeld() {
		return com.sbrat.compat.Compat.isKeyDown(com.sbrat.compat.Keys.KEY_DELETE)
				|| com.sbrat.compat.Compat.isKeyDown(com.sbrat.compat.Keys.KEY_BACKSPACE);
	}

	private void say(String text) {
		message = text;
		messageUntil = System.currentTimeMillis() + 4000;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event.key() == com.sbrat.compat.Keys.KEY_Z && event.hasControlDown() && !undo.isEmpty()) {
			undo.pollLast().run();
			SkyToolsConfig.save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == Keys.MOUSE_BUTTON_LEFT && deleteHeld()) {
			// Delete (or Backspace) + click: turn that box off.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (w.enabled() && hit(w, event.x(), event.y())) {
					w.setEnabled(false);
					SkyToolsConfig.save();
					undo.addLast(() -> {
						w.setEnabled(true);
						say("Turned " + w.title + " back on");
					});
					say("Turned off " + w.title + " · Ctrl+Z to undo");
					return true;
				}
			}
		}
		if (event.button() == Keys.MOUSE_BUTTON_RIGHT) {
			// Right-click a box: back to its default place and size.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (w.enabled() && hit(w, event.x(), event.y())) {
					SkyToolsConfig.HudPos position = SkyToolsConfig.get().hudPositions.remove(w.id);
					Float scale = SkyToolsConfig.get().hudScales.remove(w.id);
					if (position != null || scale != null) {
						undo.addLast(() -> {
							if (position != null) SkyToolsConfig.get().hudPositions.put(w.id, position);
							if (scale != null) SkyToolsConfig.get().hudScales.put(w.id, scale);
							say("Put " + w.title + " back");
						});
						say("Reset " + w.title + " · Ctrl+Z to undo");
					}
					return true;
				}
			}
		}
		if (event.button() == Keys.MOUSE_BUTTON_LEFT) {
			// Topmost (last drawn) first.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (!w.enabled()) continue;
				if (hit(w, event.x(), event.y())) {
					dragging = w;
					int[] pos = placed().get(w);
					dragOffsetX = (int) event.x() - pos[0];
					dragOffsetY = (int) event.y() - pos[1];
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			List<Component> lines = linesFor(dragging);
			float scale = HudManager.scaleOf(dragging.id);
			int ww = Math.round(dragging.width(font, lines) * scale);
			int hh = Math.round(dragging.height(font, lines) * scale);
			HudManager.setPosition(dragging, (int) event.x() - dragOffsetX, (int) event.y() - dragOffsetY, ww, hh, width, height);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		List<HudWidget> list = HudManager.widgets();
		for (int i = list.size() - 1; i >= 0; i--) {
			HudWidget w = list.get(i);
			if (w.enabled() && hit(w, mouseX, mouseY)) {
				HudManager.nudgeScale(w, dy);
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, dx, dy);
	}

	/** Where every enabled box is drawn, laid out like the HUD itself (fixed spots). */
	private java.util.Map<HudWidget, int[]> placed() {
		List<HudWidget> on = new java.util.ArrayList<>();
		List<List<Component>> lines = new java.util.ArrayList<>();
		for (HudWidget w : HudManager.widgets()) {
			if (!w.enabled()) continue;
			on.add(w);
			lines.add(linesFor(w));
		}
		List<int[]> pos = HudManager.layout(on, lines, font, width, height);
		java.util.Map<HudWidget, int[]> out = new java.util.IdentityHashMap<>();
		for (int i = 0; i < on.size(); i++) out.put(on.get(i), pos.get(i));
		return out;
	}

	/** Is (x, y) inside this widget's scaled box? */
	private boolean hit(HudWidget w, double x, double y) {
		List<Component> lines = linesFor(w);
		float scale = HudManager.scaleOf(w.id);
		int[] pos = placed().get(w);
		int ww = Math.round(w.width(font, lines) * scale);
		int hh = Math.round(w.height(font, lines) * scale);
		return x >= pos[0] && x < pos[0] + ww && y >= pos[1] && y < pos[1] + hh;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}
}
