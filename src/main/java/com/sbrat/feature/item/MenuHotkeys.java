package com.sbrat.feature.item;

import com.sbrat.compat.Compat;
import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.core.Theme;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/**
 * The number row in Hypixel's armor set, equipment set, loadout and pet menus: each key puts on the set (or
 * summons the pet) with that number on it. One press is one left click on that slot. Holding a key does nothing
 * more, and nothing is ever clicked without a press. A key never takes off what you already have on.
 */
public final class MenuHotkeys {
	/** The number row, left to right. In a class of its own, so the unit tests don't need the game's key codes. */
	private static final class Row {
		static final int[] KEYS = {Keys.KEY_1, Keys.KEY_2, Keys.KEY_3, Keys.KEY_4, Keys.KEY_5, Keys.KEY_6,
				Keys.KEY_7, Keys.KEY_8, Keys.KEY_9, Keys.KEY_0, Keys.KEY_MINUS, Keys.KEY_EQUALS};
	}

	private static final String[] LABELS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "="};
	/** A second press this soon after a click is dropped: the menu hasn't caught up with the first one yet. */
	private static final long MIN_GAP_MS = 150;

	/** Hypixel's menus these keys work in. */
	public enum Menu {
		/** Armor and equipment sets: a dye under each of the 9 columns. */
		SETS("(\\(\\d+/\\d+\\) )?(Armor Sets|Equipment Sets|Wardrobe)( \\(\\d+/\\d+\\))?"),
		/** Loadouts: 3 columns by 4 rows on the right. */
		LOADOUTS("(\\(\\d+/\\d+\\) )?Loadouts"),
		/** Pets, also while searching in them: Pets: "wolf". */
		PETS("(\\(\\d+/\\d+\\) )?Pets(: \".*\")?( \\(\\d+/\\d+\\))?");

		private final Pattern title;

		Menu(String title) {
			this.title = Pattern.compile(title);
		}

		/** The menu with this (plain) title, or null. */
		public static Menu of(String title) {
			String t = title.trim();
			for (Menu m : values()) if (m.title.matcher(t).matches()) return m;
			return null;
		}
	}

	/** What a click on a slot would do. */
	public enum State { READY, WORN, NOTHING }

	/** What's needed to know about a slot: the item's id path, its plain name and its lore. */
	public record Item(String id, String name, List<String> lore) {
		static final Item NONE = new Item("", "", List.of());
	}

	/** Keys held down since they last did something, so holding one (or a new menu opening) can't click again. */
	private static final Set<Integer> HELD = new HashSet<>();
	private static long lastClick;

	private MenuHotkeys() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			Menu menu = Menu.of(Text.strip(screen.getTitle()));
			if (menu == null) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) ->
					s.getFocused() instanceof EditBox box && box.isFocused() || !pressed(container, menu, event));
			// Which slot has which key is worked out once a tick (reading lore every frame is slow).
			List<Integer> slots = new ArrayList<>();
			ScreenEvents.afterTick(screen).register(s -> {
				slots.clear();
				if (enabled(menu)) slots.addAll(slots(menu, i -> item(container, i)));
			});
			ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (enabled(menu)) draw(container, slots, menu, g, mc.font);
			});
		});
	}

	/** Every tick: forget keys that aren't held any more. */
	public static void tick() {
		if (!HELD.isEmpty()) HELD.removeIf(key -> !Compat.isKeyDown(key));
	}

	private static boolean enabled(Menu menu) {
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;
		return SkyblockState.inSkyblock() && (menu == Menu.PETS ? c.petHotkeys : c.wardrobeHotkeys);
	}

	/** Handles a key press; true if it was one of ours (Minecraft would swap a hotbar item with the slot otherwise). */
	private static boolean pressed(AbstractContainerScreen<?> screen, Menu menu, KeyEvent event) {
		if (!enabled(menu) || event.hasControlDown()) return false;
		int n = number(event.key());
		if (n < 0 || menu == Menu.SETS && n >= 9) return false;
		if (!HELD.add(event.key())) return true; // still held: the game repeats the press
		List<Integer> slots = slots(menu, i -> item(screen, i));
		if (n < slots.size()) click(screen, menu, slots.get(n));
		return true;
	}

	/** Left-clicks a slot once, if that puts the set on (or summons the pet). */
	private static void click(AbstractContainerScreen<?> screen, Menu menu, int slot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.gui.screen() != screen) return;
		AbstractContainerMenu m = screen.getMenu();
		if (!m.getCarried().isEmpty() || state(menu, item(screen, slot)) != State.READY) return;
		long now = System.currentTimeMillis();
		if (now - lastClick < MIN_GAP_MS) return;
		lastClick = now;
		mc.gameMode.handleContainerInput(m.containerId, slot, 0, ContainerInput.PICKUP, mc.player);
	}

	private static int number(int key) {
		for (int i = 0; i < Row.KEYS.length; i++) if (Row.KEYS[i] == key && key > 0) return i;
		return -1;
	}

	/** The menu slot each key clicks, first key first. Public for the tests. */
	public static List<Integer> slots(Menu menu, IntFunction<Item> items) {
		List<Integer> out = new ArrayList<>();
		switch (menu) {
			case SETS -> {
				for (int i = 36; i < 45; i++) out.add(i);
			}
			case LOADOUTS -> {
				for (int row = 1; row <= 4; row++) for (int col = 5; col <= 7; col++) out.add(row * 9 + col);
			}
			case PETS -> {
				// favorites first, then the rest, both in the menu's order
				List<Integer> rest = new ArrayList<>();
				for (int row = 1; row <= 4; row++) {
					for (int col = 1; col <= 7; col++) {
						int slot = row * 9 + col;
						String name = items.apply(slot).name().trim();
						if (SlotText.petLevel(name).isEmpty()) continue;
						(name.startsWith("[") ? rest : out).add(slot);
					}
				}
				out.addAll(rest);
				if (out.size() > LABELS.length) out.subList(LABELS.length, out.size()).clear();
			}
		}
		return out;
	}

	/** What a left click on this item in this menu does. Public for the tests. */
	public static State state(Menu menu, Item item) {
		return switch (menu) {
			// gray dye: an empty set, red dye: locked
			case SETS -> item.id().equals("pink_dye") ? State.READY : item.id().equals("lime_dye") ? State.WORN : State.NOTHING;
			case LOADOUTS -> has(item, "click to equip") ? State.READY : State.NOTHING;
			case PETS -> has(item, "click to despawn") ? State.WORN : has(item, "click to summon") ? State.READY : State.NOTHING;
		};
	}

	private static boolean has(Item item, String text) {
		for (String line : item.lore()) if (line.toLowerCase(java.util.Locale.ROOT).contains(text)) return true;
		return false;
	}

	private static Item item(AbstractContainerScreen<?> screen, int slot) {
		AbstractContainerMenu menu = screen.getMenu();
		if (slot < 0 || slot >= menu.slots.size() - 36) return Item.NONE; // the last 36 are your inventory
		ItemStack s = menu.slots.get(slot).getItem();
		if (s.isEmpty()) return Item.NONE;
		return new Item(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), SkyblockItems.name(s), SkyblockItems.lore(s));
	}

	/** The key in the top right corner of each slot it clicks; the one you have on is green. */
	private static void draw(AbstractContainerScreen<?> screen, List<Integer> slots, Menu menu, GuiGraphicsExtractor g, Font font) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (int i = 0; i < slots.size() && i < LABELS.length; i++) {
			State state = state(menu, item(screen, slots.get(i)));
			if (state == State.NOTHING) continue;
			Slot slot = screen.getMenu().slots.get(slots.get(i));
			int x = acc.sbrat$left() + slot.x + 17 - font.width(LABELS[i]), y = acc.sbrat$top() + slot.y - 1;
			g.text(font, LABELS[i], x, y, state == State.WORN ? Theme.GOOD : 0xFFFFFFFF, true);
		}
	}
}
