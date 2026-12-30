package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.ClientTicks;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.rendering.v1.ExtractItemDecorationsCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

	/** One thing drawn on a slot: a border, a tint over the whole slot, or a small text. Positions are inside the slot. */
	private record Mark(int kind, FormattedCharSequence text, int x, int y, int color) {}

	private static final int FRAME = 0, TINT = 1, TEXT = 2, SMALL = 3;
	private static final Mark[] NOTHING = {};

	/** How many ticks an item's marks are kept, unless a cooldown or a search can change them any moment. */
	private static final int KEEP = 5;

	/** What each item in view shows. A changed item is a new one here, so it never waits for the old one's marks. */
	private static final Map<ItemStack, Mark[]> marks = new IdentityHashMap<>();
	private static int marksAt = -KEEP;
	private static Screen marksIn;
	private static boolean marksLive;

	private static void decorate(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
		if (stack.isEmpty()) return;
		Screen screen = Minecraft.getInstance().gui.screen();
		int now = ClientTicks.now();
		boolean live = InventorySearch.active() || AbilityCooldowns.any();
		if (now - marksAt >= (live || marksLive ? 1 : KEEP) || marksIn != screen) {
			marks.clear();
			marksAt = now;
			marksIn = screen;
			marksLive = live;
		}
		Mark[] show = marks.get(stack);
		if (show == null) {
			List<Mark> out = new ArrayList<>(3);
			read(out, font, stack, screen);
			marks.put(stack, show = out.isEmpty() ? NOTHING : out.toArray(NOTHING));
		}
		for (Mark m : show) {
			switch (m.kind) {
				case FRAME -> frame(g, x, y, m.color);
				case TINT -> g.fill(x, y, x + 16, y + 16, m.color);
				case TEXT -> g.text(font, m.text, x + m.x, y + m.y, m.color, true);
				default -> small(g, font, m.text, x, y, m.color);
			}
		}
	}

	private static void read(List<Mark> out, Font font, ItemStack stack, Screen screen) {

		if (InventorySearch.active() && screen instanceof AbstractContainerScreen<?>) {
			if (InventorySearch.matches(stack)) {
				out.add(new Mark(FRAME, null, 0, 0, 0xFFFFFF55));
			} else {
				out.add(new Mark(TINT, null, 0, 0, 0xC0000000));
			}
		}

		if (!SkyblockState.inSkyblock()) return;
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;

		if (c.rarityBorder) {
			int color = SkyblockItems.rarityColor(SkyblockItems.rarity(stack));
			if (color >= 0) out.add(new Mark(FRAME, null, 0, 0, 0xC0000000 | color));
		}

		if (c.abilityCooldowns) {
			AbilityCooldowns.Entry cd = AbilityCooldowns.entryFor(stack);
			if (cd != null) {
				double left = cd.secondsLeft();
				if (left > 0) {
					// Counting down: red -> orange -> yellow as it gets closer to ready.
					double total = Math.max(0.001, (cd.readyAt() - cd.startedAt()) / 1000.0);
					out.add(new Mark(TINT, null, 0, 0, 0x60000000));
					String t = left >= 10 ? String.valueOf((int) Math.ceil(left)) : String.format(Locale.ROOT, "%.1f", left);
					out.add(new Mark(TEXT, letters(t), 8 - font.width(t) / 2, 4, AbilityCooldowns.countdownColor(left / total)));
					return;
				}
				// Ready: a green R in the corner.
				corner(out, font, "R", 0xFF55FF55);
				return;
			}
		}

		String name = SkyblockItems.name(stack);
		String id = SkyblockItems.skyblockId(stack);

		if (c.slotPetLevel && id.equals("PET")) {
			String level = petLevel(name);
			if (!level.isEmpty()) {
				corner(out, font, level, 0xFFFFFF55);
				return;
			}
		}
		if (c.slotMinionTier && (id.endsWith("_GENERATOR_1") || id.contains("_GENERATOR_") || name.contains(" Minion "))) {
			Matcher m = MINION.matcher(name);
			if (m.find()) {
				int tier = Numbers.roman(m.group(1));
				if (tier > 0) {
					corner(out, font, String.valueOf(tier), 0xFF55FFFF);
					return;
				}
			}
		}
		if (c.slotBookLevel && id.equals("ENCHANTED_BOOK")) {
			String priceId = SkyblockItems.priceId(stack);
			int us = priceId.lastIndexOf('_');
			if (priceId.startsWith("ENCHANTMENT_") && us > 0) {
				corner(out, font, priceId.substring(us + 1), 0xFFFFFFFF);
				return;
			}
		}
		if (c.slotDungeonStars) {
			int stars = SkyblockItems.stars(stack);
			if (stars > 0 && !id.isEmpty()) {
				out.add(new Mark(SMALL, letters(stars + "✪"), 0, 0, stars > 5 ? 0xFFFF5555 : 0xFFFFAA00));
			}
		}
		if (c.slotMenuLevels && id.isEmpty() && stack.getCount() == 1 && screen != null && showsLevels(screen)) {
			Matcher m = TRAILING_LEVEL.matcher(name);
			if (m.find()) {
				int level = Numbers.level(m.group(1));
				if (level > 0 && level <= 100) corner(out, font, String.valueOf(level), 0xFFFFFF55);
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
	private static void corner(List<Mark> out, Font font, String text, int color) {
		out.add(new Mark(TEXT, letters(text), 19 - 2 - font.width(text), 6 + 3, color));
	}

	private static FormattedCharSequence letters(String text) {
		return Component.literal(text).getVisualOrderText();
	}

	/** Three-quarter size text at the given position. */
	private static void small(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, float x, float y, int color) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.75f, 0.75f);
		g.text(font, text, 0, 0, color, true);
		g.pose().popMatrix();
	}

	private static final net.minecraft.resources.Identifier BORDER = net.minecraft.resources.Identifier.fromNamespaceAndPath("sbrat", "textures/gui/slot_frame.png");

	/** A 1px border. One picture and not four thin boxes: the game compares everything it draws with what's already there. */
	private static void frame(GuiGraphicsExtractor g, int x, int y, int color) {
		com.sbrat.compat.Compat.blit(g, BORDER, x, y, 0, 0, 16, 16, 16, 16, 16, 16, color);
	}
}
