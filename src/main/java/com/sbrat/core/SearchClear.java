package com.sbrat.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The little "✕" on the far right inside a search box. It's always there (dim while the box is empty), and a
 * left click on it clears the box. {@link Box} is a ready-made bordered search box with it built in.
 */
public final class SearchClear {
	/** Width the ✕ takes inside a box, so the text can stop short of it. */
	public static final int SPACE = 12;
	private static final String X = "✕";

	private SearchClear() {}

	/** Where the ✕ sits for a box at (x, y) of this size: {x, y, width, height}. */
	public static int[] rect(int bx, int by, int bw, int bh) {
		int s = Math.min(10, bh - 2);
		return new int[]{bx + bw - s - 3, by + (bh - s) / 2, s, s};
	}

	public static boolean hit(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	/**
	 * Draws the ✕: dim while the box is empty ({@code active} false), lighter once there's text, brightest
	 * while hovered. {@code bg} is painted behind it first, 0 for none.
	 */
	public static void draw(GuiGraphicsExtractor g, Font font, int[] r, int mx, int my, int bg, boolean active) {
		boolean hover = active && hit(r, mx, my);
		if (bg != 0) g.fill(r[0] - 1, r[1], r[0] + r[2] + 1, r[1] + r[3], bg);
		if (hover) Theme.panel(g, r[0], r[1], r[2], r[3], Theme.ROW_HOVER);
		int color = hover ? Theme.TEXT : active ? Theme.MUTED : Theme.FAINT;
		g.text(font, X, r[0] + (r[2] - font.width(X) + 1) / 2, r[1] + (r[3] - 8) / 2 + 1, color, false);
	}

	/** True when this click is a left click on the ✕ of a box that has text in it. */
	public static boolean clicked(EditBox box, int[] r, MouseButtonEvent event) {
		return box.visible && !box.getValue().isEmpty() && event.button() == InputConstants.MOUSE_BUTTON_LEFT && hit(r, event.x(), event.y());
	}

	/** A normal bordered text box with the ✕ inside it on the right. */
	public static class Box extends EditBox {
		private final Font font;

		public Box(Font font, int x, int y, int width, int height, Component name) {
			super(font, x, y, width, height, name);
			this.font = font;
		}

		private int[] clearRect() {
			return rect(getX(), getY(), getWidth(), getHeight());
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (clicked(this, clearRect(), event)) {
				setValue("");
				setFocused(true);
				return true;
			}
			return super.mouseClicked(event, doubleClick);
		}

		@Override
		public void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
			super.extractWidgetRenderState(g, mx, my, delta);
			// The inside of a vanilla box is black, so long text slides under the ✕ instead of through it.
			if (visible) draw(g, font, clearRect(), mx, my, 0xFF000000, !getValue().isEmpty());
		}
	}
}
