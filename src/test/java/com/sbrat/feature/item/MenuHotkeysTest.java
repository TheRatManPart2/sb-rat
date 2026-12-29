package com.sbrat.feature.item;

import com.sbrat.feature.item.MenuHotkeys.Item;
import com.sbrat.feature.item.MenuHotkeys.Menu;
import com.sbrat.feature.item.MenuHotkeys.State;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MenuHotkeysTest {
	private static final Item NOTHING = new Item("", "", List.of());

	@Test
	void titles() {
		for (String t : List.of("(1/3) Armor Sets", "(1/2) Equipment Sets", "Wardrobe (1/2)")) assertEquals(Menu.SETS, Menu.of(t));
		assertEquals(Menu.LOADOUTS, Menu.of("(1/3) Loadouts"));
		for (String t : List.of("Pets", "(6/6) Pets", "Pets (1/3)", "Pets: \"e\" (1/2)", "(1/2) Pets: \"wolf\"")) assertEquals(Menu.PETS, Menu.of(t));
		for (String t : List.of("Exp Sharing", "Pet Care", "Auction House", "Loadout Settings", "")) assertNull(Menu.of(t));
	}

	@Test
	void setsAndLoadoutsAreInFixedPlaces() {
		assertEquals(List.of(36, 37, 38, 39, 40, 41, 42, 43, 44), MenuHotkeys.slots(Menu.SETS, i -> NOTHING));
		assertEquals(List.of(14, 15, 16, 23, 24, 25, 32, 33, 34, 41, 42, 43), MenuHotkeys.slots(Menu.LOADOUTS, i -> NOTHING));
	}

	@Test
	void favoritePetsGetTheFirstNumbers() {
		Map<Integer, Item> menu = new HashMap<>();
		menu.put(4, new Item("bone", "Pets", List.of()));
		menu.put(10, new Item("player_head", "[Lvl 1] Rat", List.of()));
		menu.put(11, new Item("player_head", "[Lvl 100] Wolf", List.of()));
		menu.put(19, new Item("player_head", "⭐ [Lvl 100] Enderman", List.of()));
		assertEquals(List.of(19, 10, 11), MenuHotkeys.slots(Menu.PETS, i -> menu.getOrDefault(i, NOTHING)));
		for (int i = 10; i < 44; i++) menu.put(i, new Item("player_head", "[Lvl 1] Rat", List.of()));
		assertEquals(12, MenuHotkeys.slots(Menu.PETS, i -> menu.getOrDefault(i, NOTHING)).size());
	}

	@Test
	void onlyWhatPutsSomethingOnIsClicked() {
		assertEquals(State.READY, MenuHotkeys.state(Menu.SETS, new Item("pink_dye", "Slot 1: Ready", List.of())));
		assertEquals(State.WORN, MenuHotkeys.state(Menu.SETS, new Item("lime_dye", "Slot 4: Equipped", List.of())));
		assertEquals(State.NOTHING, MenuHotkeys.state(Menu.SETS, new Item("gray_dye", "Slot 5: Empty", List.of())));
		assertEquals(State.NOTHING, MenuHotkeys.state(Menu.SETS, new Item("red_dye", "Slot 9: Locked", List.of())));
		assertEquals(State.READY, MenuHotkeys.state(Menu.LOADOUTS, new Item("diamond", "Mining", List.of("Left-click to equip!"))));
		assertEquals(State.NOTHING, MenuHotkeys.state(Menu.LOADOUTS, new Item("gray_dye", "Loadout 3", List.of("You must customize this loadout"))));
		assertEquals(State.READY, MenuHotkeys.state(Menu.PETS, new Item("player_head", "[Lvl 1] Rat", List.of("Left-click to summon!", "Right-click to convert to an item!"))));
		assertEquals(State.WORN, MenuHotkeys.state(Menu.PETS, new Item("player_head", "[Lvl 1] Rat", List.of("Click to despawn!"))));
		assertEquals(State.NOTHING, MenuHotkeys.state(Menu.PETS, new Item("player_head", "[Lvl 1] Rat", List.of("Click to convert to an item!"))));
	}
}
