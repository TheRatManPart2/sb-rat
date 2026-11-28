package com.skytools.core;

import com.skytools.config.SkyToolsConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Drag HUD widgets around. Opened with /skytools hud. */
public class HudEditorScreen extends Screen {
	private final Screen parent;
	private HudWidget dragging;
	private int dragOffsetX;
	private int dragOffsetY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("SkyTools HUD editor"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(Button.builder(Component.literal("Reset positions"), b -> {
			SkyToolsConfig.get().hudPositions.clear();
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
			int[] pos = HudManager.position(w, font, lines, width, height);
			int ww = w.width(font, lines);
			int hh = w.height(font, lines);
			boolean hovered = mouseX >= pos[0] && mouseX < pos[0] + ww && mouseY >= pos[1] && mouseY < pos[1] + hh;
			w.draw(g, font, pos[0], pos[1], lines);
			int border = hovered || w == dragging ? 0xFFFFFF55 : 0x80FFFFFF;
			g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + 1, border);
			g.fill(pos[0], pos[1] + hh - 1, pos[0] + ww, pos[1] + hh, border);
			g.fill(pos[0], pos[1], pos[0] + 1, pos[1] + hh, border);
			g.fill(pos[0] + ww - 1, pos[1], pos[0] + ww, pos[1] + hh, border);
		}
		g.centeredText(font, Component.literal("Drag the boxes to move them. Turn widgets on/off in /skytools."),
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
				List<Component> lines = linesFor(w);
				int[] pos = HudManager.position(w, font, lines, width, height);
				if (event.x() >= pos[0] && event.x() < pos[0] + w.width(font, lines)
						&& event.y() >= pos[1] && event.y() < pos[1] + w.height(font, lines)) {
					dragging = w;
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
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}
}
