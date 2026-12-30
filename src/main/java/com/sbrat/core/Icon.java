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
	SEARCH, CLOSE, STAR, LEFT, RIGHT, PLUS, MINUS, ARROW, CLOCK;

	public static final int SIZE = 11;
	private static final Identifier SHEET = Identifier.fromNamespaceAndPath("sbrat", "textures/gui/icons.png");
	private static final int COUNT = values().length;

	public void draw(GuiGraphicsExtractor g, int x, int y, int color) {
		Compat.blit(g, SHEET, x, y, ordinal() * SIZE, 0, SIZE, SIZE, SIZE, SIZE, COUNT * SIZE, SIZE, color);
	}

	/** In the middle of a box. */
	public void middle(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		draw(g, x + (w - SIZE) / 2, y + (h - SIZE) / 2, color);
	}
}
