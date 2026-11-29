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
