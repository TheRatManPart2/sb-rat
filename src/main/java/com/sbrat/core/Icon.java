package com.sbrat.core;

import com.sbrat.compat.Compat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * SB-Rat's own icons. Each is two shapes: a base in the text color and a detail in the theme's accent. They're drawn from
 * art/icons/*.svg by tools/make_ui_art.py, which reads the names (and their order) from here.
 */
public enum Icon {
	TOOLS, SLIDERS, COINS, SWORD, CHAT, HUD, PICKAXE, ISLAND, GATE, PUZZLE, BARS, SHAPES, COMPASS, PIN, BELL, CLOCK,
	HOURGLASS, SEARCH, TAG, PALETTE, WARP, CHEST, SACK, CRAFT, SLOT, MAP, KEY, DOOR, SKULL, SWORDS, ARROW, SHIELD,
	POTION, BOOK, ENCHANT, GEM, STAR, SPARKLE, LOCK, BAN, EYE, EYE_OFF, CHART, PERCENT, SCALE, GAVEL, ANVIL, FISH, HOOK,
	WHEAT, HOE, TREE, LEAF, PAW, HEART, DROP, BOLT, FIRE, SNOW, CROWN, CALENDAR, NOTE, TERMINAL, SWITCH, PARTY, PERSON,
	GIFT, EGG, COOKIE, FLAG, BLOCK, SHOVEL, GLOBE, REFRESH, UNDO, DOWNLOAD, FONT, LAYOUT, LIST, INFO, MOUSE, ZOOM, WAND,
	BUG, TROPHY, TARGET, ROUTE, ROBOT, ROCKET, CAKE, LASSO, POWER, SERVER, TOOLTIP, MOON, TICKET, CART, FOSSIL, INGOT,
	BOMB, HELMET, MIRROR, WINDOW, SOUND, COPY, MUSEUM, RING, MOB, LEVEL, SPEED, RAT, CLOSE, LEFT, RIGHT, PLUS, MINUS,
	CHECK, EXTERNAL, TRASH, PENCIL;

	/** The sizes there are sheets for, in screen pixels. Same as in tools/make_ui_art.py, like the numbers below. */
	private static final int[] SIZES = {10, 16, 20, 30, 32, 40, 48, 50, 60, 64, 80, 96};
	private static final int COLUMNS = 16, GAP = 2;
	private static final int ROWS = (values().length + COLUMNS - 1) / COLUMNS;
	private static final Identifier[] SHEETS = new Identifier[SIZES.length];

	static {
		for (int i = 0; i < SIZES.length; i++) SHEETS[i] = Identifier.fromNamespaceAndPath("sbrat", "textures/gui/ui/icons_" + SIZES[i] + ".png");
	}

	/** For a skill by its name. */
	public static Icon skill(String skill) {
		return switch (skill.toUpperCase(java.util.Locale.ROOT)) {
			case "FARMING" -> WHEAT;
			case "MINING" -> PICKAXE;
			case "COMBAT" -> SWORD;
			case "FORAGING" -> TREE;
			case "FISHING" -> FISH;
			case "ENCHANTING" -> ENCHANT;
			case "ALCHEMY" -> POTION;
			case "TAMING" -> PAW;
			case "CARPENTRY" -> CRAFT;
			case "HUNTING" -> LASSO;
			case "RUNECRAFTING" -> WAND;
			case "SOCIAL" -> PARTY;
			default -> LEVEL;
		};
	}

	/** The usual look: text color with the accent. */
	public void draw(GuiGraphicsExtractor g, int x, int y, int size) {
		draw(g, x, y, size, Theme.ICON, Theme.ACCENT);
	}

	/** Draws it {@code size} GUI pixels wide and high; either color can be see-through. */
	public void draw(GuiGraphicsExtractor g, int x, int y, int size, int base, int accent) {
		float want = size * Shapes.zoom(g);
		int sheet = 0;
		while (sheet < SIZES.length - 1 && SIZES[sheet] < want - 0.4f) sheet++;
		int px = SIZES[sheet], cell = px + GAP;
		int u = ordinal() % COLUMNS * cell, v = ordinal() / COLUMNS * cell;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / (float) px, size / (float) px);
		Compat.blit(g, SHEETS[sheet], 0, 0, u, v, px, px, px, px, COLUMNS * cell, ROWS * 2 * cell, base);
		Compat.blit(g, SHEETS[sheet], 0, 0, u, v + ROWS * cell, px, px, px, px, COLUMNS * cell, ROWS * 2 * cell, accent);
		g.pose().popMatrix();
	}
}
