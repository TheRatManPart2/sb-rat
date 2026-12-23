package com.sbrat.feature.solver;

import com.sbrat.util.SkyblockItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A helper for one kind of Hypixel menu (an experiment, a terminal, Croesus...). It only looks at the
 * menu and draws highlights, numbers or remembered items over the slots — it never clicks anything.
 */
public abstract class ContainerSolver {
	public final String name;
	private final Pattern title;
	/** Capture groups of the title regex for the open menu (e.g. the letter in "What starts with: 'A'?"). */
	protected String[] groups = new String[0];

	protected ContainerSolver(String name, String titleRegex) {
		this.name = name;
		this.title = Pattern.compile(titleRegex);
	}

	public abstract boolean enabled();

	/** Whether this solver handles a menu with this (plain) title; remembers the capture groups. */
	public boolean matches(String plainTitle) {
		Matcher m = title.matcher(plainTitle);
		if (!m.matches()) return false;
		groups = new String[m.groupCount()];
		for (int i = 0; i < groups.length; i++) groups[i] = m.group(i + 1);
		return true;
	}

	/** A new menu of this kind opened (not a re-open of the same game). */
	public void start() {}

	/** Every client tick while the menu is open. */
	public void tick(Board board) {}

	/** The server changed one slot. */
	public void slotChanged(int slot, Cell cell) {}

	/** You clicked a slot (the click still goes through as normal). */
	public void clicked(int slot, int button, Board board) {}

	/** What to draw over the slots this frame. */
	public abstract void draw(Board board, Overlay out);

	/** The menu closed for good. */
	public void reset() {}

	// ---- helpers shared by solvers ----

	/**
	 * What solvers need to know about a slot: item id path ("red_stained_glass_pane"), plain name, count,
	 * enchantment glint and lore — plus the real stack for drawing it again later.
	 */
	public record Cell(String path, String name, int count, boolean foil, List<String> testLore, ItemStack stack) {
		public static final Cell EMPTY = new Cell("", "", 0, false, List.of(), ItemStack.EMPTY);

		public static Cell of(ItemStack s) {
			if (s == null || s.isEmpty()) return EMPTY;
			return new Cell(BuiltInRegistries.ITEM.getKey(s.getItem()).getPath(), SkyblockItems.name(s).trim(), s.getCount(),
					s.hasFoil(), List.of(), s);
		}

		/** A made-up slot (for the self-test). */
		public static Cell test(String path, String name, int count, boolean foil, List<String> lore) {
			return new Cell(path, name, count, foil, lore, ItemStack.EMPTY);
		}

		/** Lore lines (read only when asked: it's the slow part). */
		public List<String> lore() {
			return stack.isEmpty() ? testLore : SkyblockItems.lore(stack);
		}

		/** A copy that stays the same when the slot changes later (to remember a card or a number). */
		public Cell keep() {
			return stack.isEmpty() ? this : new Cell(path, name, count, foil, testLore, stack.copy());
		}

		public boolean isEmpty() {
			return path.isEmpty() || path.equals("air");
		}

		/** Same kind of item with the same name (e.g. two matching Superpairs cards). */
		public boolean same(Cell o) {
			return o != null && !isEmpty() && !o.isEmpty() && path.equals(o.path) && name.equals(o.name);
		}
	}

	/** Registry path of an item, e.g. "red_stained_glass_pane". */
	public static String path(Cell cell) {
		return cell == null ? "" : cell.path();
	}

	/** The dye color an item stands for ("light_blue", "red"...), or "" if it has none. */
	public static String color(Cell cell) {
		String p = path(cell);
		switch (p) {
			case "bone_meal": return "white";
			case "lapis_lazuli": return "blue";
			case "cocoa_beans": return "brown";
			case "ink_sac": return "black";
			default: break;
		}
		for (String suffix : new String[]{"_stained_glass_pane", "_stained_glass", "_terracotta", "_wool", "_dye",
				"_concrete_powder", "_concrete", "_carpet"}) {
			if (p.endsWith(suffix) && p.length() > suffix.length()) {
				String c = p.substring(0, p.length() - suffix.length());
				return c.equals("terracotta") ? "" : c;
			}
		}
		return "";
	}

	public static boolean isPane(Cell cell, String color) {
		return path(cell).equals(color + "_stained_glass_pane");
	}

	/** The open menu's own slots (not your inventory), by slot number. */
	public static final class Board {
		private final IntFunction<Cell> get;
		private final int size, total;

		public Board(int size, IntFunction<Cell> get) {
			this(size, size, get);
		}

		/** A board that can also read your inventory's slots (`size` .. `total`-1) after the menu's own. */
		public Board(int size, int total, IntFunction<Cell> get) {
			this.size = size;
			this.total = Math.max(size, total);
			this.get = get;
		}

		/** Every slot on screen, including your inventory below the menu. */
		public int total() { return total; }

		/** Any slot on screen, including your inventory (`size` and up); marks can go on these too. */
		public Cell any(int slot) {
			if (slot < 0 || slot >= total) return Cell.EMPTY;
			Cell c = get.apply(slot);
			return c == null ? Cell.EMPTY : c;
		}

		public static Board of(List<Cell> cells) {
			return new Board(cells.size(), cells::get);
		}

		/** An empty board of this many slots, for the self-test. */
		public static List<Cell> blank(int size) {
			return new java.util.ArrayList<>(java.util.Collections.nCopies(size, Cell.EMPTY));
		}

		public int size() { return size; }

		public Cell get(int slot) {
			if (slot < 0 || slot >= size) return Cell.EMPTY;
			Cell c = get.apply(slot);
			return c == null ? Cell.EMPTY : c;
		}

		public String name(int slot) {
			return get(slot).name();
		}
	}

	/** One highlight over a slot: a fill color (ARGB) and whether to draw a solid border. */
	public record Mark(int color, boolean border) {}

	/** Text over a slot. Small text shrinks to fit the slot, for labels on slots right next to each other. */
	public record Label(String text, int color, boolean small) {}

	/** What a solver wants drawn this frame. */
	public static final class Overlay {
		public final Map<Integer, Mark> marks = new LinkedHashMap<>();
		public final Map<Integer, Label> labels = new LinkedHashMap<>();
		public final Map<Integer, ItemStack> reveals = new LinkedHashMap<>();
		public String panelTitle = "";
		public List<ChestRanking.Line> panel = List.of();

		public void mark(int slot, int argb) { marks.put(slot, new Mark(argb, true)); }

		public void tint(int slot, int argb) { marks.put(slot, new Mark(argb, false)); }

		public void label(int slot, String text, int argb) { labels.put(slot, new Label(text, argb, false)); }

		public void smallLabel(int slot, String text, int argb) { labels.put(slot, new Label(text, argb, true)); }

		/** A titled list next to the menu; hovering a line lights up its slot. */
		public void panel(String title, List<ChestRanking.Line> lines) {
			panelTitle = title;
			panel = lines;
		}

		/** Show a remembered item in place of what's in the slot now. */
		public void reveal(int slot, ItemStack stack) { reveals.put(slot, stack); }

		public boolean isEmpty() { return marks.isEmpty() && labels.isEmpty() && reveals.isEmpty() && panel.isEmpty(); }
	}

	public static final int GREEN = 0xFF55FF55;
	public static final int YELLOW = 0xFFFFFF55;
	public static final int RED = 0xFFFF5555;
	public static final int AQUA = 0xFF55FFFF;
	public static final int PURPLE = 0xFFB070FF;
}
