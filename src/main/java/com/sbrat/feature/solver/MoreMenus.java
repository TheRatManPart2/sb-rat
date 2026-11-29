package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.Numbers;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chocolate Factory (best rabbit to upgrade, stray rabbits) and Crop Milestones (the tier on each crop). */
public final class MoreMenus {
	private static final Pattern CPS_GAIN = Pattern.compile("\\+([\\d,]+) Chocolate per second");
	private static final Pattern COST = Pattern.compile("Cost ([\\d,]+) Chocolate");
	private static final Pattern CHOCOLATE = Pattern.compile("^([\\d,]+) Chocolate$");

	private MoreMenus() {}

	/** {chocolate per second gained, cost} for upgrading one rabbit, from its lore; null if it can't be read. Public for the self-test. */
	public static double[] rabbitUpgrade(List<String> lore) {
		String all = String.join(" ", lore);
		Matcher g = CPS_GAIN.matcher(all);
		if (!g.find()) return null;
		double now = Numbers.parse(g.group(1));
		double gain = now;
		int after = g.end();
		if (g.find()) { // hired: "+current" then "+next"
			gain = Numbers.parse(g.group(1)) - now;
			after = g.end();
		}
		Matcher c = COST.matcher(all);
		if (!c.find(after) && !c.find(0)) return null;
		double cost = Numbers.parse(c.group(1));
		return gain > 0 && cost > 0 ? new double[]{gain, cost} : null;
	}

	/** The Chocolate Factory: best value rabbit upgrade (green if you can afford it, yellow if not) and stray rabbits to click. */
	public static final class ChocolateFactory extends ContainerSolver {
		public ChocolateFactory() { super("Chocolate Factory", "^Chocolate Factory$"); }

		@Override public boolean enabled() { return SkyToolsConfig.get().misc.chocolateFactory; }

		@Override
		public void draw(Board board, Overlay out) {
			Matcher have = CHOCOLATE.matcher(board.name(13));
			double chocolate = have.matches() ? Numbers.parse(have.group(1)) : Double.NaN;
			int best = -1;
			double bestRatio = Double.MAX_VALUE, bestCost = 0;
			for (int i = 28; i <= 34; i++) {
				double[] up = rabbitUpgrade(board.get(i).lore());
				if (up == null) continue;
				double ratio = up[1] / up[0];
				if (ratio < bestRatio) {
					bestRatio = ratio;
					best = i;
					bestCost = up[1];
				}
			}
			if (best >= 0) out.mark(best, !Double.isNaN(chocolate) && chocolate >= bestCost ? 0x9055FF55 : 0x70FFFF55);
			for (int i = 0; i <= 26; i++) {
				String n = board.name(i);
				if (n.equals("CLICK ME!") || n.startsWith("Golden Rabbit - ")) out.mark(i, 0xA055FF55);
			}
		}
	}

	/**
	 * Anvil: with one item in the anvil, the items in your inventory it can combine with light up (same item; for
	 * enchanted books, the same enchants). Two books that won't combine mark the result red.
	 */
	public static final class Anvil extends ContainerSolver {
		public Anvil() { super("Anvil", "^Anvil$"); }

		@Override public boolean enabled() { return SkyToolsConfig.get().items.anvilHelper; }

		@Override
		public void draw(Board board, Overlay out) {
			Cell left = board.get(29), right = board.get(33);
			if (!left.isEmpty() && !right.isEmpty()) {
				String a = combineKey(left.stack()), b = combineKey(right.stack());
				if (a.startsWith("ENCHANTED_BOOK") && b.startsWith("ENCHANTED_BOOK") && !a.equals(b)) out.mark(13, RED);
				return;
			}
			if (left.isEmpty() == right.isEmpty()) return;
			String key = combineKey((left.isEmpty() ? right : left).stack());
			if (key.isEmpty()) return;
			for (int i = board.size(); i < board.total(); i++) {
				Cell c = board.any(i);
				if (!c.isEmpty() && key.equals(combineKey(c.stack()))) out.mark(i, GREEN);
			}
		}

		/** What has to match to combine: the item id, plus the enchants for a book. */
		static String combineKey(net.minecraft.world.item.ItemStack stack) {
			String id = com.sbrat.util.SkyblockItems.skyblockId(stack);
			if (!id.equals("ENCHANTED_BOOK")) return id;
			java.util.Map<String, Integer> ench = new java.util.TreeMap<>();
			net.minecraft.nbt.CompoundTag tag = com.sbrat.util.SkyblockItems.customData(stack).getCompoundOrEmpty("enchantments");
			for (String k : tag.keySet()) ench.put(k, tag.getIntOr(k, 0));
			return combineKey(id, ench);
		}

		/** "ENCHANTED_BOOK{sharpness=5}" style key. Public for the self-test. */
		public static String combineKey(String id, java.util.Map<String, Integer> enchants) {
			return id.isEmpty() ? "" : id.equals("ENCHANTED_BOOK") ? id + new java.util.TreeMap<>(enchants) : id;
		}
	}

	/** Museum pages: categories with everything donated are marked green, items still to donate yellow. */
	public static final class MuseumPages extends ContainerSolver {
		public MuseumPages() { super("Museum", "^.*Museum.*$"); }

		@Override public boolean enabled() { return SkyToolsConfig.get().items.museumTooltip; }

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < Math.min(54, board.size()); i++) {
				Cell c = board.get(i);
				if (c.isEmpty()) continue;
				if (c.path().equals("gray_dye") && com.sbrat.feature.item.Museum.validSlot(i)) out.tint(i, 0x60FFFF55);
				else if (c.lore().stream().anyMatch(l -> l.trim().equals("Items Donated: 100%"))) out.mark(i, GREEN);
			}
		}
	}

	/** Crop Milestones: the milestone tier as a number on each crop (gold when maxed). */
	public static final class CropMilestones extends ContainerSolver {
		public CropMilestones() { super("Crop milestones", "^Crop Milestones.*$"); }

		@Override public boolean enabled() { return SkyToolsConfig.get().farming.cropMilestoneNumbers; }

		@Override
		public void draw(Board board, Overlay out) {
			for (int i = 0; i < Math.min(54, board.size()); i++) {
				Cell c = board.get(i);
				String n = c.name();
				int space = n.lastIndexOf(' ');
				if (space < 0 || !n.substring(space + 1).matches("\\d{1,2}")) continue;
				boolean maxed = c.lore().stream().anyMatch(l -> l.contains("Max tier reached!"));
				out.label(i, n.substring(space + 1), maxed ? 0xFFFFAA00 : 0xFFFFFFFF);
				long left = milestoneLeft(c.lore());
				if (left >= 0) com.sbrat.feature.farming.Garden.recordMilestone(n.substring(0, space), left);
			}
		}

		private static final java.util.regex.Pattern PROGRESS = java.util.regex.Pattern.compile("([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\s*$");

		/** Crops still needed for the next tier, from a milestone's lore ("Progress to Tier 15" then "… 21.2k/50k"), or -1. Public for the self-test. */
		public static long milestoneLeft(java.util.List<String> lore) {
			boolean progress = false;
			for (String raw : lore) {
				String l = raw.trim();
				if (l.startsWith("Progress to Tier")) { progress = true; continue; }
				if (!progress) continue;
				java.util.regex.Matcher m = PROGRESS.matcher(l);
				if (m.find()) {
					double have = com.sbrat.util.Numbers.parse(m.group(1)), need = com.sbrat.util.Numbers.parse(m.group(2));
					if (Double.isNaN(have) || Double.isNaN(need)) return -1;
					return Math.max(0, Math.round(need - have));
				}
			}
			return -1;
		}
	}
}
