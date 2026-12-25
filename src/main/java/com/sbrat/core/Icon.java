package com.sbrat.core;

import com.sbrat.compat.Compat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * SB-Rat's own icons: 11×11 pixel art on the same grid as the game's font. They're drawn in tools/make_icons.py, in
 * this order.
 */
public enum Icon {
	TOOLS, SLIDERS, COINS, SWORD, CHAT, SCREEN, PICKAXE, ISLAND, SKULL, PUZZLE, BARS, GEAR,
	SEARCH, CLOSE, STAR, LEFT, RIGHT, PLUS, MINUS, ARROW;

	public static final int SIZE = 11;
	private static final Identifier SHEET = Identifier.fromNamespaceAndPath("sbrat", "textures/gui/icons.png");
	private static final int COUNT = values().length;

	public void draw(GuiGraphicsExtractor g, int x, int y, int color) {
		draw(g, ordinal(), x, y, color);
	}

	/** In the middle of a box. */
	public void middle(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		draw(g, x + (w - SIZE) / 2, y + (h - SIZE) / 2, color);
	}

	/** The rat's face, in its own colors. */
	public static void rat(GuiGraphicsExtractor g, int x, int y) {
		draw(g, COUNT, x, y, 0xFFFFFFFF);
	}

	private static void draw(GuiGraphicsExtractor g, int index, int x, int y, int color) {
		Compat.blit(g, SHEET, x, y, index * SIZE, 0, SIZE, SIZE, SIZE, SIZE, (COUNT + 1) * SIZE, SIZE, color);
	}
}
