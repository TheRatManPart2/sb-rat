package com.sbrat.feature.item;

import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws one inventory button as a small key: a colored face with a light top and a darker lip, and an icon, text or
 * both on it. Icons and text only shrink to sizes where each of their pixels is a whole number of screen pixels.
 */
public final class QuickNavKey {
	/** "Light" is the grey of Minecraft's own inventories, "None" has no key behind the icon. */
	public static final List<String> COLORS = List.of("Dark", "Light", "Red", "Orange", "Yellow", "Green", "Teal", "Blue", "Purple", "Pink", "Brown", "None");
	/** Smallest size text and icons shrink to. */
	private static final float SMALLEST = 0.5f;
	/** A letter's height without the part below the line. */
	private static final int CAPITALS = 7;

	/** How far text may stick out of its room before letters are cut off: onto the key's edge, not past it. */
	private static final float SPARE = 3.4f;

	private QuickNavKey() {}

	/** The color of a key's face. */
	public static int face(String color) {
		return switch (color) {
			case "Light" -> 0xFFC6C6C6;
			case "Red" -> 0xFF8A3D3B;
			case "Orange" -> 0xFF9A5E2C;
			case "Yellow" -> 0xFF94792B;
			case "Green" -> 0xFF4B7340;
			case "Teal" -> 0xFF2F6F6B;
			case "Blue" -> 0xFF3C5F8F;
			case "Purple" -> 0xFF62498C;
			case "Pink" -> 0xFF8E4A6D;
			case "Brown" -> 0xFF6E5138;
			case "None" -> 0;
			default -> Theme.mix(Theme.ROW, 0xFFFFFFFF, 0.06f);
		};
	}

	/** @param here the menu this button opens is the one that's open */
	public static void draw(GuiGraphicsExtractor g, QuickNav.Tab t, int[] r, boolean hover, boolean here, boolean down) {
		int x = r[0], y = r[1], w = r[2], h = r[3];
		int face = face(t.color());
		if (face == 0) {
			if (hover) Theme.panel(g, x, y, w, h, 0x50FFFFFF);
			if (here) Theme.outline(g, x, y, w, h, Theme.ACCENT);
		} else {
			if (hover) face = Theme.mix(face, 0xFFFFFFFF, 0.14f);
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
			int light = Theme.mix(face, 0xFFFFFFFF, 0.3f), dark = Theme.mix(face, 0xFF000000, 0.32f);
			g.fill(x + 1, y + 1, x + w - 1, y + 2, down ? dark : light);
			g.fill(x + 1, y + 2, x + 2, y + h - 2, down ? dark : Theme.mix(face, light, 0.5f));
			if (!down) {
				g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, dark);
				g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, Theme.mix(face, dark, 0.5f));
			}
			Theme.outline(g, x, y, w, h, here ? Theme.ACCENT : hover ? 0xFFFFFFFF : Theme.mix(face, 0xFF000000, 0.72f));
		}
		content(g, t, x, y + (down ? 1 : 0), w, h);
	}

	private static void content(GuiGraphicsExtractor g, QuickNav.Tab t, int x, int y, int w, int h) {
		ItemStack icon = t.item().equals(QuickNavIcons.NONE) ? ItemStack.EMPTY : QuickNavIcons.stack(t.item());
		String text = t.text().trim();
		if (text.isEmpty() && icon.isEmpty()) text = t.label().substring(0, 1); // no icon, or items can't be drawn yet
		boolean light = t.color().equals("Light");
		if (icon.isEmpty()) {
			text(g, text, x + 2, y + 1, w - 4, h - 2, 1, light);
		} else if (text.isEmpty()) {
			g.item(icon, x + (w - 16) / 2, y + (h - 16) / 2);
		} else if (t.wide() > 1) {
			g.item(icon, x + 2, y + (h - 16) / 2);
			text(g, text, x + 20, y + 1, w - 23, h - 2, 1, light);
		} else {
			// like a Stream Deck key: the icon, with the text along the bottom
			int gs = guiScale();
			float iconScale = snap(0.7f, gs), textScale = fit(width(text), w - 4, snap(0.7f, gs), gs);
			float bottom = y + h - 2.5f;
			float textTop = bottom - CAPITALS * textScale;
			float size = 16 * iconScale;
			float iconTop = Math.max(y + 1, y + 1 + (textTop - y - 1 - size) / 2);
			g.pose().pushMatrix();
			g.pose().translate(round(x + (w - size) / 2, gs), round(iconTop, gs));
			g.pose().scale(iconScale, iconScale);
			g.item(icon, 0, 0);
			g.pose().popMatrix();
			line(g, text, x + 2, textTop, w - 4, textScale, gs, light);
		}
	}

	/** Text in the middle of a box, as big as fits; two lines when that's bigger than one. */
	private static void text(GuiGraphicsExtractor g, String text, int x, int y, int w, int h, float biggest, boolean light) {
		int gs = guiScale();
		List<String> lines = List.of(text);
		float scale = fit(width(text), w, biggest, gs);
		int cut = middleSpace(text);
		if (cut > 0 && width(text) * scale > w || cut > 0 && scale < 1) {
			String first = text.substring(0, cut).trim(), second = text.substring(cut).trim();
			float tall = snap(Math.min(biggest, h / (float) (CAPITALS * 2 + 2)), gs);
			float both = fit(Math.max(width(first), width(second)), w, tall, gs);
			if (both > scale || width(text) * scale > w) {
				// the second line starts in the color the first one ends in
				lines = new ArrayList<>(List.of(first, lastColor(first) + second));
				scale = both;
			}
		}
		float step = (CAPITALS + 2) * scale, all = CAPITALS * scale + (lines.size() - 1) * step;
		float top = y + (h - all) / 2;
		for (String l : lines) {
			line(g, l, x, top, w, scale, gs, light);
			top += step;
		}
	}

	private static void line(GuiGraphicsExtractor g, String text, float x, float y, float w, float scale, int gs, boolean light) {
		while (text.length() > 1 && width(text) * scale > w + SPARE) text = text.substring(0, text.length() - 1);
		Component shown = LookName.component(text);
		g.pose().pushMatrix();
		g.pose().translate(round(x + (w - width(text) * scale) / 2, gs), round(y, gs));
		g.pose().scale(scale, scale);
		g.text(Ui.font(), shown, 0, 0, light ? 0xFF2E2E2E : 0xFFFFFFFF, !light);
		g.pose().popMatrix();
	}

	/** Without the empty pixel behind the last letter. */
	private static int width(String text) {
		return Math.max(1, Ui.font().width(LookName.component(text)) - 1);
	}

	/** The space closest to the middle, or -1. Public for the self-test. */
	public static int middleSpace(String text) {
		int best = -1;
		for (int i = 1; i < text.length() - 1; i++) {
			if (text.charAt(i) == ' ' && (best < 0 || Math.abs(i * 2 - text.length()) < Math.abs(best * 2 - text.length()))) best = i;
		}
		return best;
	}

	private static final java.util.regex.Pattern COLOR_CODE = java.util.regex.Pattern.compile("[&§](?:#[0-9a-fA-F]{6}|[0-9a-fA-F])");

	/** "&6Dungeon" -> "&6", and the same for "&#FF8800". Public for the self-test. */
	public static String lastColor(String text) {
		String last = "";
		java.util.regex.Matcher m = COLOR_CODE.matcher(text);
		while (m.find()) last = m.group();
		return last;
	}

	private static int guiScale() {
		return Math.max(1, (int) Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** The biggest size up to {@code scale} that keeps pixels whole at this GUI scale. Public for the self-test. */
	public static float snap(float scale, int guiScale) {
		int smallest = Math.max(1, (int) Math.ceil(SMALLEST * guiScale));
		return Math.max(smallest, (int) Math.floor(scale * guiScale + 0.001f)) / (float) guiScale;
	}

	/** The biggest such size where this fits, or the smallest one if none does. Public for the self-test. */
	public static float fit(int width, float room, float biggest, int guiScale) {
		return snap(Math.min(biggest, room / width), guiScale);
	}

	private static float round(float v, int gs) {
		return Math.round(v * gs) / (float) gs;
	}
}
