package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small numbers drawn on items: pet level, minion tier, book level, dungeon stars,
 * menu levels, ability cooldowns, plus the rarity border and search dimming.
 */
public final class SlotText {
	/** Symbols may come before the level: a pet starred in the pets menu is named "⭐ [Lvl 100] Wolf". */
	private static final Pattern PET_LEVEL = Pattern.compile("^\\W*\\[Lvl (\\d+)]");
	private static final Pattern MINION = Pattern.compile(" Minion ([IVXL]+)$");
	private static final Pattern TRAILING_LEVEL = Pattern.compile(" ([IVXLC]+|\\d{1,3})$");
	private static final Pattern MENU_TITLES = Pattern.compile(
			"(?i)^(your skills|.*collections?|.*collection|slayer|.*bestiary.*|heart of the mountain|heart of the forest|.* skill)$");

	private SlotText() {}

	public static void init() {
		ExtractItemDecorationsCallback.EVENT.register(SlotText::decorate);
	}

	private static void decorate(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		Screen screen = mc.gui.screen();

		if (InventorySearch.active() && screen instanceof AbstractContainerScreen<?>) {
			if (InventorySearch.matches(stack)) {
				frame(g, x, y, 0xFFFFFF55);
			} else {
				g.fill(x, y, x + 16, y + 16, 0xC0000000);
			}
		}

		if (!SkyblockState.inSkyblock()) return;
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;

		if (c.rarityBorder) {
			int color = SkyblockItems.rarityColor(SkyblockItems.rarity(stack));
			if (color >= 0) frame(g, x, y, 0xC0000000 | color);
		}

		if (c.abilityCooldowns) {
			AbilityCooldowns.Entry cd = AbilityCooldowns.entryFor(stack);
			if (cd != null) {
				double left = cd.secondsLeft();
				if (left > 0) {
					// Counting down: red -> orange -> yellow as it gets closer to ready.
					double total = Math.max(0.001, (cd.readyAt() - cd.startedAt()) / 1000.0);
					g.fill(x, y, x + 16, y + 16, 0x60000000);
					String t = left >= 10 ? String.valueOf((int) Math.ceil(left)) : String.format(Locale.ROOT, "%.1f", left);
					g.text(font, t, x + 8 - font.width(t) / 2, y + 4, AbilityCooldowns.countdownColor(left / total), true);
					return;
				}
				// Ready: a green R in the corner.
				corner(g, font, "R", x, y, 0xFF55FF55);
				return;
			}
		}

		String name = SkyblockItems.name(stack);
		String id = SkyblockItems.skyblockId(stack);

		if (c.slotPetLevel && id.equals("PET")) {
			String level = petLevel(name);
			if (!level.isEmpty()) {
				corner(g, font, level, x, y, 0xFFFFFF55);
				return;
			}
		}
		if (c.slotMinionTier && (id.endsWith("_GENERATOR_1") || id.contains("_GENERATOR_") || name.contains(" Minion "))) {
			Matcher m = MINION.matcher(name);
			if (m.find()) {
				int tier = Numbers.roman(m.group(1));
				if (tier > 0) {
					corner(g, font, String.valueOf(tier), x, y, 0xFF55FFFF);
					return;
				}
			}
		}
		if (c.slotBookLevel && id.equals("ENCHANTED_BOOK")) {
			String priceId = SkyblockItems.priceId(stack);
			int us = priceId.lastIndexOf('_');
			if (priceId.startsWith("ENCHANTMENT_") && us > 0) {
				corner(g, font, priceId.substring(us + 1), x, y, 0xFFFFFFFF);
				return;
			}
		}
		if (c.slotDungeonStars) {
			int stars = SkyblockItems.stars(stack);
			if (stars > 0 && !id.isEmpty()) {
				small(g, font, stars + "✪", x, y, stars > 5 ? 0xFFFF5555 : 0xFFFFAA00);
			}
		}
		if (c.slotMenuLevels && id.isEmpty() && stack.getCount() == 1 && screen != null && showsLevels(screen)) {
			Matcher m = TRAILING_LEVEL.matcher(name);
			if (m.find()) {
				int level = Numbers.level(m.group(1));
				if (level > 0 && level <= 100) corner(g, font, String.valueOf(level), x, y, 0xFFFFFF55);
			}
		}
	}

	private static java.lang.ref.WeakReference<Screen> lastScreen = new java.lang.ref.WeakReference<>(null);
	private static boolean lastShows;

	/** Whether this is a menu that lists levels (skills, collections...). Asked for every slot, so the answer is kept. */
	private static boolean showsLevels(Screen screen) {
		if (lastScreen.get() != screen) {
			lastScreen = new java.lang.ref.WeakReference<>(screen);
			lastShows = MENU_TITLES.matcher(screen.getTitle().getString().trim()).find();
		}
		return lastShows;
	}

	/** The level in a pet's name ("[Lvl 100] Wolf", starred or not), or empty. Public for the tests. */
	public static String petLevel(String name) {
		Matcher m = PET_LEVEL.matcher(name);
		return m.find() ? m.group(1) : "";
	}

	/** Text in the bottom-right corner, where the stack count normally goes. */
	private static void corner(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
		g.text(font, text, x + 19 - 2 - font.width(text), y + 6 + 3, color, true);
	}

	/** Three-quarter size text at the given position. */
	private static void small(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(font, text, 0, 0, color, true);
		g.pose().popMatrix();
	}

	private static void frame(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x, y, x + 16, y + 1, color);
		g.fill(x, y + 15, x + 16, y + 16, color);
		g.fill(x, y + 1, x + 1, y + 15, color);
		g.fill(x + 15, y + 1, x + 16, y + 15, color);
	}
}
