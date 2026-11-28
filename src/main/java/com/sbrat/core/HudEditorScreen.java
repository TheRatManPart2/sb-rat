package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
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
		super(Component.literal("SB-Rat HUD editor"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(Button.builder(Component.literal("Reset positions & sizes"), b -> {
			SkyToolsConfig.get().hudPositions.clear();
			SkyToolsConfig.get().hudScales.clear();
		}).bounds(width / 2 - 155, height - 28, 150, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(width / 2 + 5, height - 28, 150, 20).build());
	}

	private List<Component> linesFor(HudWidget w) {
		List<Component> live = w.visible() ? w.lines() : List.of();
		return live.isEmpty() ? w.exampleLines() : live;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		Font font = this.font;
		for (HudWidget w : HudManager.widgets()) {
			if (!w.enabled()) continue;
			List<Component> lines = linesFor(w);
			float scale = HudManager.scaleOf(w.id);
			int[] pos = HudManager.position(w, font, lines, width, height);
			int ww = Math.round(w.width(font, lines) * scale);
			int hh = Math.round(w.height(font, lines) * scale);
			boolean hovered = mouseX >= pos[0] && mouseX < pos[0] + ww && mouseY >= pos[1] && mouseY < pos[1] + hh;

			g.pose().pushMatrix();
			g.pose().translate(pos[0], pos[1]);
			g.pose().scale(scale, scale);
			w.draw(g, font, 0, 0, lines);
			g.pose().popMatrix();

			int border = hovered || w == dragging ? 0xFFFFFF55 : 0x80FFFFFF;
			g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + 1, border);
			g.fill(pos[0], pos[1] + hh - 1, pos[0] + ww, pos[1] + hh, border);
			g.fill(pos[0], pos[1], pos[0] + 1, pos[1] + hh, border);
			g.fill(pos[0] + ww - 1, pos[1], pos[0] + ww, pos[1] + hh, border);
			if (hovered || w == dragging) {
				g.text(font, w.title + " §7" + Math.round(scale * 100) + "%", pos[0], pos[1] - 10, 0xFFFFFF55, true);
			}
		}
		g.centeredText(font, Component.literal("Drag to move · scroll over a box to resize · turn widgets on/off in /sbrat"),
				width / 2, height - 42, 0xFFAAAAAA);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0) {
			// Topmost (last drawn) first.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (!w.enabled()) continue;
				if (hit(w, event.x(), event.y())) {
					dragging = w;
					int[] pos = HudManager.position(w, font, linesFor(w), width, height);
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
			HudManager.setPosition(dragging, (int) event.x() - dragOffsetX, (int) event.y() - dragOffsetY);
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

	/** Is (x, y) inside this widget's scaled box? */
	private boolean hit(HudWidget w, double x, double y) {
		List<Component> lines = linesFor(w);
		float scale = HudManager.scaleOf(w.id);
		int[] pos = HudManager.position(w, font, lines, width, height);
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
