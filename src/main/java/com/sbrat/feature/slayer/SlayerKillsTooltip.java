package com.sbrat.feature.slayer;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer menu tooltips: how many kills of each tier you still need for your next slayer level, e.g.
 * "Kills to LVL 8: 8,000 T1 · 1,600 T2 · 400 T3 · 80 T4 · 27 T5". On a tier item ("Revenant Horror IV") only that
 * tier's count is shown.
 *
 * <p>The XP left comes from the menu's own "Zombie XP to LVL 8:" / "431,000/1,000,000" lore, and otherwise from the
 * last "Zombie Slayer LVL 7 - Next LVL in 12,345 XP!" chat line. Counts use the base XP per kill, without the
 * Aatrox perk.
 */
public final class SlayerKillsTooltip {
	/** "Zombie XP to LVL 8:" on one line, then "431,000/1,000,000" on the next. */
	public static final Pattern XP_TO_LVL = Pattern.compile("^(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) XP to LVL (\\d+):?$");
	public static final Pattern FRACTION = Pattern.compile("([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
	public static final Pattern TIER_ITEM = Pattern.compile("^(Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster"
			+ "|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend|Bloodfiend)(?:\\s+(V|IV|III|II|I))?$");
	private static final int[] XP = {5, 25, 100, 500, 1500};
	private static final int[] VAMPIRE_XP = {10, 25, 60, 120, 150};

	/** What we know per slayer ("zombie"): {next level, XP left}. XP left 0 means maxed. */
	private static final Map<String, int[]> known = new ConcurrentHashMap<>();

	private SlayerKillsTooltip() {}

	public static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().slayer.killsToLevel || !SkyblockState.inSkyblock()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
			String title = Text.strip(screen.getTitle()).trim();
			// learn from every progress item in the menu, so tier items in the same menu can use it
			for (Slot s : screen.getMenu().slots) {
				ItemStack it = s.getItem();
				if (!it.isEmpty()) learn(SkyblockItems.lore(it));
			}
			List<String> lore = SkyblockItems.lore(stack);
			Progress own = progress(lore);
			if (own != null) {
				lines.addAll(lines(own.type(), own.nextLevel(), own.left(), 0));
				return;
			}
			if (!title.equals("Slayer") && !TIER_ITEM.matcher(title).matches()) return;
			Matcher item = TIER_ITEM.matcher(SkyblockItems.name(stack).trim());
			if (!item.matches()) return;
			String type = type(item.group(1));
			int[] k = known.get(type);
			if (k == null) return;
			int tier = item.group(2) == null ? 0 : Numbers.roman(item.group(2));
			lines.addAll(lines(type, k[0], k[1], tier));
		});
	}

	/** The last "Next LVL in" chat line for a slayer ("Zombie"). Called by {@link Slayers}. */
	public static void fromChat(String slayer, int level, int left) {
		known.put(slayer.toLowerCase(Locale.ROOT), new int[]{left > 0 ? level + 1 : level, Math.max(0, left)});
	}

	public record Progress(String type, int nextLevel, int left) {}

	/** "XP to LVL" progress from lore, or null. "Reached max level!" counts as maxed only with a slayer name. Public for the self-test. */
	public static Progress progress(List<String> lore) {
		for (int i = 0; i < lore.size(); i++) {
			Matcher m = XP_TO_LVL.matcher(lore.get(i).trim());
			if (!m.matches()) continue;
			for (int j = i + 1; j < Math.min(lore.size(), i + 3); j++) {
				Matcher f = FRACTION.matcher(lore.get(j));
				if (!f.find()) continue;
				double have = Numbers.parse(f.group(1)), need = Numbers.parse(f.group(2));
				if (!(need > 0) || Double.isNaN(have)) break;
				return new Progress(m.group(1).toLowerCase(Locale.ROOT), Integer.parseInt(m.group(2)), (int) Math.max(0, Math.ceil(need - have)));
			}
		}
		return null;
	}

	private static void learn(List<String> lore) {
		Progress p = progress(lore);
		if (p != null) known.put(p.type(), new int[]{p.nextLevel(), p.left()});
	}

	/** "zombie" from "Revenant Horror". */
	public static String type(String boss) {
		return switch (boss) {
			case "Revenant Horror", "Atoned Horror" -> "zombie";
			case "Tarantula Broodfather", "Conjoined Brood" -> "spider";
			case "Sven Packmaster" -> "wolf";
			case "Voidgloom Seraph" -> "enderman";
			case "Inferno Demonlord" -> "blaze";
			default -> "vampire";
		};
	}

	/** Highest boss tier for a slayer. */
	public static int maxTier(String type) {
		return switch (type) {
			case "wolf", "enderman", "blaze" -> 4;
			default -> 5;
		};
	}

	/** Kills of one tier needed for {@code left} XP. Public for the self-test. */
	public static int kills(String type, int tier, int left) {
		int per = (type.equals("vampire") ? VAMPIRE_XP : XP)[tier - 1];
		return (int) Math.ceil(left / (double) per);
	}

	/** The text after "Kills to LVL n: ", e.g. "8,000 T1 · 1,600 T2". Tier 0 lists every tier. Public for the self-test. */
	public static String counts(String type, int left, int tier) {
		List<String> parts = new ArrayList<>();
		int from = tier > 0 ? tier : 1, to = tier > 0 ? tier : maxTier(type);
		for (int t = from; t <= Math.min(to, maxTier(type)); t++) parts.add(Numbers.full(kills(type, t, left)) + " T" + t);
		return String.join(" · ", parts);
	}

	private static List<Component> lines(String type, int nextLevel, int left, int tier) {
		List<Component> out = new ArrayList<>();
		if (left <= 0) {
			out.add(Component.literal("Slayer level maxed").withStyle(ChatFormatting.GREEN));
			return out;
		}
		String c = counts(type, left, tier);
		if (c.isEmpty()) return out;
		MutableComponent line = Component.literal("Kills to LVL " + nextLevel + ": ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(c).withStyle(ChatFormatting.LIGHT_PURPLE));
		out.add(Component.empty());
		out.add(line);
		return out;
	}
}
