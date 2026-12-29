package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Inventory buttons: keys around every inventory that run a command (SkyBlock Menu, Bazaar, Storage, Pets…). Each has
 * its own spot, color, icon and text. Right-click one (or Settings › Items › Edit buttons) to change them.
 * {@link QuickNavKey} draws them and {@link QuickNavIcons} finds their icons.
 */
public final class QuickNav {
	public static final int MAX = 40;
	/** A button's text can be this long; it's cut where the button ends. */
	public static final int MAX_TEXT = 24;
	/** Buttons in a row above or below the inventory, and the rows on each side. */
	public static final int ROW = 9, ROWS = 2;
	/** Buttons in a column beside the inventory, and the columns on each side. */
	public static final int COLUMN = 7, COLUMNS = 3;
	public static final int MAX_WIDE = 3;
	private static final int GAP = 2;

	public static final List<String> PLACES = List.of("Below", "Above", "Left", "Right");
	public static final List<String> SIZES = List.of("Small", "Normal", "Large");

	/**
	 * Where a button is: beside which edge of the inventory, how far down and how far right. Above and below, row 0 is
	 * next to the inventory; on its sides, column 0 is.
	 */
	public record Spot(String side, int row, int col) {
		boolean valid(int wide) {
			if (row < 0 || col < 0) return false;
			return switch (side) {
				case "Below", "Above" -> row < ROWS && col + wide <= ROW;
				case "Left", "Right" -> row < COLUMN && col + wide <= COLUMNS;
				default -> false;
			};
		}

		/** The places a button this wide takes up. */
		List<Spot> cells(int wide) {
			List<Spot> out = new ArrayList<>(wide);
			for (int i = 0; i < wide; i++) out.add(new Spot(side, row, col + i));
			return out;
		}
	}

	/**
	 * @param item  a Minecraft item id, "sb:" and a SkyBlock ID, or "none"
	 * @param text  written on the button, empty for none; & makes colors
	 * @param color one of {@link QuickNavKey#COLORS}
	 * @param wide  how many places it takes up, 1 to {@link #MAX_WIDE}
	 * @param spot  null until {@link #place} picks one
	 */
	public record Tab(String label, String command, String item, String text, String color, int wide, Spot spot) {
		Tab at(Spot spot) {
			return new Tab(label, command, item, text, color, wide, spot);
		}

		/** How it's saved: "Name | command | icon", then only the parts that aren't the usual. */
		public String line() {
			StringBuilder out = new StringBuilder(clean(label) + " | " + clean(command) + " | " + clean(item) + " | color=" + color);
			if (!clean(text).isEmpty()) out.append(" | text=").append(clean(text));
			if (wide > 1) out.append(" | wide=").append(wide);
			if (spot != null) out.append(" | at=").append(spot.side()).append(' ').append(spot.row()).append(' ').append(spot.col());
			return out.toString();
		}
	}

	private static String clean(String s) {
		return s.replace("|", " ").trim().replaceAll("\\s+", " ");
	}

	private static Tab made(String label, String command, String item, String color) {
		return new Tab(label, command, item, "", color, 1, null);
	}

	/** Buttons to pick from in the editor. One color for each kind, so a set of them still looks tidy. */
	public static final List<Tab> READY_MADE = List.of(
			made("SkyBlock Menu", "sbmenu", "nether_star", "Purple"),
			made("Bazaar", "bz", "emerald", "Yellow"),
			made("Auction House", "ah", "gold_block", "Yellow"),
			made("Storage", "storage", "chest", "Brown"),
			made("Pets", "pets", "sb:BEE;4", "Green"),
			made("Loadouts", "loadout", "armor_stand", "Green"),
			made("Sacks", "sacks", "bundle", "Brown"),
			made("Skills", "skills", "diamond_sword", "Green"),
			made("Collections", "collection", "painting", "Green"),
			made("Wardrobe", "wardrobe", "leather_chestplate", "Green"),
			made("Ender Chest", "ec", "ender_chest", "Brown"),
			made("Crafting", "craft", "crafting_table", "Brown"),
			made("Accessories", "accessorybag", "redstone_block", "Brown"),
			made("Quiver", "quiver", "arrow", "Brown"),
			made("Potion Bag", "potionbag", "potion", "Brown"),
			made("Fishing Bag", "fishingbag", "fishing_rod", "Brown"),
			made("Trades", "trades", "gold_nugget", "Yellow"),
			made("Calendar", "calendar", "clock", "Purple"),
			made("Heart of the Mountain", "hotm", "iron_pickaxe", "Green"),
			made("Hub", "warp hub", "compass", "Blue"),
			made("Your island", "is", "grass_block", "Blue"),
			made("Garden", "warp garden", "wheat", "Blue"),
			made("Dungeon Hub", "warp dungeon_hub", "wither_skeleton_skull", "Blue"),
			made("Dwarven Mines", "warp mines", "prismarine", "Blue"),
			made("Forge", "warp forge", "lava_bucket", "Blue"),
			made("Crystal Hollows", "warp crystals", "amethyst_cluster", "Blue"),
			made("Crimson Isle", "warp nether", "netherrack", "Blue"),
			made("The End", "warp end", "end_stone", "Blue"));

	public static final List<String> DEFAULTS = READY_MADE.subList(0, 9).stream().map(Tab::line).toList();

	/** The defaults before buttons had colors; ones that were never edited get the new look. */
	private static final List<String> OLD_DEFAULTS = List.of(
			"SkyBlock Menu | sbmenu | nether_star", "Bazaar | bz | emerald", "Auction House | ah | gold_ingot",
			"Storage | storage | chest", "Pets | pets | bone", "Loadouts | loadout | armor_stand",
			"Sacks | sacks | bundle", "Skills | skills | diamond_sword", "Collections | collection | painting");

	private QuickNav() {}

	/** Swaps every unedited old default for the new one. Public for the self-test. */
	public static void upgrade(List<String> lines) {
		lines.replaceAll(l -> {
			int i = OLD_DEFAULTS.indexOf(l);
			return i < 0 ? l : DEFAULTS.get(i);
		});
	}

	/** A saved line ({@link Tab#line}) -> button, or null. Only a name and a command are needed. Public for the self-test. */
	public static Tab parse(String line) {
		if (line == null) return null;
		String[] p = line.split("\\|");
		if (p.length < 2) return null;
		String label = p[0].trim(), cmd = p[1].trim();
		while (cmd.startsWith("/")) cmd = cmd.substring(1).trim();
		if (label.isEmpty() || cmd.isEmpty()) return null;
		String item = p.length > 2 ? QuickNavIcons.clean(p[2]) : "paper";
		String text = "", color = "", at = "";
		int wide = 1;
		for (int i = 3; i < p.length; i++) {
			String part = p[i].trim();
			int eq = part.indexOf('=');
			if (eq < 0) continue;
			String value = part.substring(eq + 1).trim();
			switch (part.substring(0, eq)) {
				case "text" -> text = value;
				case "color" -> color = value;
				case "wide" -> wide = Math.max(1, Math.min(MAX_WIDE, number(value)));
				case "at" -> at = value;
				default -> {} // from a newer version
			}
		}
		if (!QuickNavKey.COLORS.contains(color)) color = usualColor(cmd);
		String[] s = at.split(" ");
		Spot spot = s.length == 3 ? new Spot(s[0], number(s[1]), number(s[2])) : null;
		if (spot != null && !spot.valid(wide)) spot = null;
		return new Tab(label, cmd, item, text, color, wide, spot);
	}

	private static int number(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static String usualColor(String command) {
		for (Tab t : READY_MADE) if (t.command().equalsIgnoreCase(command)) return t.color();
		return "Dark";
	}

	/**
	 * Gives every button a spot of its own: the one it asks for if that's free, otherwise the next free one, starting
	 * at {@code side}. Buttons nobody moved yet sit in the middle of their row. Public for the self-test.
	 */
	public static List<Tab> place(List<Tab> tabs, String side) {
		Set<Spot> taken = new HashSet<>();
		Tab[] out = new Tab[tabs.size()];
		int asked = 0, total = 0;
		for (int i = 0; i < out.length; i++) {
			Tab t = tabs.get(i);
			total += t.wide();
			if (t.spot() == null || !t.spot().valid(t.wide()) || !free(taken, t.spot().cells(t.wide()))) continue;
			asked++;
			taken.addAll(t.spot().cells(t.wide()));
			out[i] = t;
		}
		boolean row = side.equals("Below") || side.equals("Above");
		int start = row && asked == 0 && total < ROW ? (ROW - total) / 2 : 0;
		for (int i = 0; i < out.length; i++) {
			if (out[i] != null) continue;
			Tab t = tabs.get(i);
			Spot spot = nextFree(taken, side, t.wide(), start);
			if (spot == null) continue; // no room anywhere
			taken.addAll(spot.cells(t.wide()));
			out[i] = t.at(spot);
		}
		List<Tab> placed = new ArrayList<>();
		for (Tab t : out) if (t != null) placed.add(t);
		return placed;
	}

	static boolean free(Set<Spot> taken, List<Spot> cells) {
		for (Spot c : cells) if (taken.contains(c)) return false;
		return true;
	}

	/** The next free spot, or null if everything is full. */
	static Spot nextFree(Set<Spot> taken, String side, int wide, int start) {
		List<String> sides = new ArrayList<>(List.of(side));
		for (String s : PLACES) if (!s.equals(side)) sides.add(s);
		for (String s : sides) {
			boolean row = s.equals("Below") || s.equals("Above");
			for (int a = 0; a < (row ? ROWS : COLUMNS); a++) {
				for (int b = row && a == 0 && s.equals(side) ? start : 0; b < (row ? ROW : COLUMN); b++) {
					Spot spot = row ? new Spot(s, a, b) : new Spot(s, b, a);
					if (spot.valid(wide) && free(taken, spot.cells(wide))) return spot;
				}
			}
		}
		return null;
	}

	private static List<String> readLines = List.of();
	private static String readSide = "";
	private static List<Tab> read = List.of();

	/** Your buttons, each with a spot. */
	static List<Tab> tabs() {
		var c = SkyToolsConfig.get().items;
		if (!readLines.equals(c.quickNavTabs) || !readSide.equals(c.quickNavPlacement)) {
			List<Tab> out = new ArrayList<>();
			for (String l : c.quickNavTabs) {
				Tab t = parse(l);
				if (t != null && out.size() < MAX) out.add(t);
			}
			readLines = new ArrayList<>(c.quickNavTabs);
			readSide = c.quickNavPlacement;
			read = place(out, readSide);
		}
		return read;
	}

	/** Puts every button on one side of the inventory, in order (the "Button position" setting). */
	public static void moveAll(SkyToolsConfig.Items c, String side) {
		c.quickNavPlacement = side;
		c.quickNavTabs.replaceAll(l -> {
			Tab t = parse(l);
			return t == null ? l : t.at(null).line();
		});
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (visible()) draw(container, g, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!visible() || event.button() != Keys.MOUSE_BUTTON_LEFT && event.button() != Keys.MOUSE_BUTTON_RIGHT) return true;
				Tab t = tabAt(container, event.x(), event.y());
				if (t == null) return true;
				var p = mc.player;
				if (event.button() == Keys.MOUSE_BUTTON_RIGHT) { // right-click: edit the buttons
					int index = tabs().indexOf(t);
					if (p != null) p.closeContainer();
					com.sbrat.Commands.openLater(parent -> new QuickNavEditScreen(null, index));
					return false;
				}
				if (p != null) {
					pressed = t;
					pressedAt = System.currentTimeMillis();
					p.connection.sendCommand(t.command());
					mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1f));
				}
				return false;
			});
		});
	}

	/** The button you just clicked stays down for a moment. */
	private static final long PRESS_MS = 150;
	private static Tab pressed;
	private static long pressedAt;

	static boolean visible() {
		return SkyToolsConfig.get().items.quickNav && SkyblockState.inSkyblock();
	}

	static int size() {
		return switch (SkyToolsConfig.get().items.quickNavSize) {
			case "Small" -> 18;
			case "Large" -> 24;
			default -> 20;
		};
	}

	/**
	 * Where a button goes: {x, y, width, height}, for an inventory at (left, top) of this size. The search bar can be
	 * right above or below the inventory, so rows start behind it. Public for the self-test.
	 */
	public static int[] rect(Spot spot, int wide, int size, int left, int top, int imageW, int imageH, boolean searchAbove, boolean searchBelow) {
		int step = size + GAP, w = wide * step - GAP;
		int rowX = left + (imageW - (ROW * step - GAP)) / 2 + spot.col() * step;
		return switch (spot.side()) {
			case "Above" -> new int[]{rowX, top - 3 - size - spot.row() * step - (searchAbove ? 18 : 0), w, size};
			case "Left" -> new int[]{left - 3 - spot.col() * step - w, top + spot.row() * step, w, size};
			case "Right" -> new int[]{left + imageW + 3 + spot.col() * step, top + spot.row() * step, w, size};
			default -> new int[]{rowX, top + imageH + 3 + spot.row() * step + (searchBelow ? 18 : 0), w, size};
		};
	}

	/** Where a button is on this screen, or null if it doesn't fit there. */
	private static int[] rect(AbstractContainerScreen<?> screen, Tab t) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		boolean search = SkyToolsConfig.get().items.inventorySearch, roomAbove = acc.sbrat$top() >= 20;
		int[] r = rect(t.spot(), t.wide(), size(), acc.sbrat$left(), acc.sbrat$top(), acc.sbrat$imageWidth(), acc.sbrat$imageHeight(),
				search && roomAbove, search && !roomAbove);
		return r[0] < 0 || r[1] < 0 || r[0] + r[2] > screen.width || r[1] + r[3] > screen.height ? null : r;
	}

	/** How much room the buttons take on the "Left" or "Right" of an inventory (the chest value box goes past them). */
	public static int reach(String side) {
		if (!visible()) return 0;
		int columns = 0;
		for (Tab t : tabs()) if (t.spot().side().equals(side)) columns = Math.max(columns, t.spot().col() + t.wide());
		return columns * (size() + GAP);
	}

	private static Tab tabAt(AbstractContainerScreen<?> screen, double mx, double my) {
		for (Tab t : tabs()) {
			int[] r = rect(screen, t);
			if (r != null && com.sbrat.core.Ui.in(r, mx, my)) return t;
		}
		return null;
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		// your own inventory is called "Crafting", but no button opens it
		String title = screen instanceof InventoryScreen ? "" : Text.strip(screen.getTitle()).toLowerCase(Locale.ROOT);
		Tab hovered = tabAt(screen, mx, my);
		boolean down = System.currentTimeMillis() - pressedAt < PRESS_MS;
		for (Tab t : tabs()) {
			int[] r = rect(screen, t);
			if (r != null) QuickNavKey.draw(g, t, r, t == hovered, title.contains(t.label().toLowerCase(Locale.ROOT)), down && t.equals(pressed));
		}
		if (hovered != null) g.setTooltipForNextFrame(Minecraft.getInstance().font, List.of(
				Component.literal(hovered.label()).getVisualOrderText(),
				Component.literal("/" + hovered.command()).withStyle(net.minecraft.ChatFormatting.GRAY).getVisualOrderText(),
				Component.literal("Right-click to edit").withStyle(net.minecraft.ChatFormatting.DARK_GRAY).getVisualOrderText()), mx, my);
	}
}
