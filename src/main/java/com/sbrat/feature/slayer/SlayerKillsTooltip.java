package com.sbrat.feature.slayer;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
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
 * tier's count is shown. Holding Shift lists each tier on its own line with what those quests cost, using the fees
 * on the menu's tier items (so Aatrox discounts count) or the usual coin fees until they've been seen.
 *
 * <p>The XP left comes from the menu's own "Zombie XP to LVL 8:" / "431,000/1,000,000" lore, and otherwise from the
 * last "Zombie Slayer LVL 7 - Next LVL in 12,345 XP!" chat line. Counts use the base XP per kill, without the
 * Aatrox perk.
 */
public final class SlayerKillsTooltip {
	/** "Zombie XP to LVL 8:" on one line, then "431,000/1,000,000" on the next. */
	public static final Pattern XP_TO_LVL = Pattern.compile("^(Zombie|Spider|Wolf|Enderman|Blaze|Vampire) XP to LVL (\\d+):?$");
	public static final Pattern FRACTION = Pattern.compile("([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
	public static final Pattern TIER_ITEM = Pattern.compile("^(Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Packmaster Soul"
			+ "|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend|Bloodfiend)(?:\\s+(V|IV|III|II|I))?$");
	private static final int[] XP = {5, 25, 100, 500, 1500};
	private static final int[] VAMPIRE_XP = {10, 25, 60, 120, 150};
	/** Usual quest start fees in coins, used until the menu's own tier items have been seen. */
	private static final long[] COST = {2_000, 7_500, 20_000, 50_000, 100_000};
	private static final long[] BLAZE_COST = {10_000, 25_000, 60_000, 150_000};
	/** "2,000 Coins" / "Cost: 7,500 Coins" in a tier item's lore. */
	public static final Pattern COST_LINE = Pattern.compile("^(?:Cost:?\\s*)?([\\d,.]+[kKmM]?) (Coins|Motes)$");

	/** Fee per tier as shown in Maddox's menu (so discounts count), per slayer ("zombie"). */
	private static final Map<String, Fee[]> fees = new ConcurrentHashMap<>();

	public record Fee(long amount, String currency) {}

	/** What we know per slayer ("zombie"): {next level, XP left}. XP left 0 means maxed. */
	private static final Map<String, int[]> known = new ConcurrentHashMap<>();

	/** The lines added last, what they were for, and whether Shift would show more. */
	private static List<Component> made = List.of();
	private static ItemStack madeFor = ItemStack.EMPTY;
	private static boolean madeWithShift, madeMore;
	private static int madeAt = -1;

	private SlayerKillsTooltip() {}

	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().slayer.killsToLevel || !SkyblockState.inSkyblock()) return;
			if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
			// a tooltip is built every frame, but this only changes between ticks
			boolean shift = Minecraft.getInstance().hasShiftDown();
			int now = com.sbrat.util.ClientTicks.now();
			if (madeAt != now || madeFor != stack || madeWithShift != shift) {
				made = List.of(); // stays empty if something in this menu can't be read
				madeMore = false;
				madeAt = now;
				madeFor = stack;
				madeWithShift = shift;
				List<Component> fresh = new ArrayList<>();
				madeMore = append(screen, stack, shift, fresh);
				made = fresh;
			}
			lines.addAll(made);
			if (madeMore) com.sbrat.feature.tooltip.ShiftHint.more(stack);
		});
	}

	/** Adds the kills you still need; true if holding Shift would show more. */
	private static boolean append(AbstractContainerScreen<?> screen, ItemStack stack, boolean shift, List<Component> lines) {
		String title = Text.strip(screen.getTitle()).trim();
		boolean slayerMenu = title.equals("Slayer") || TIER_ITEM.matcher(title).matches();
		// learn from every progress item in a slayer menu, so tier items in the same menu can use it
		// (only there: this runs every tick a tooltip is up)
		if (slayerMenu) {
			for (Slot s : screen.getMenu().slots) {
				ItemStack it = s.getItem();
				if (it.isEmpty()) continue;
				List<String> l = SkyblockItems.lore(it);
				learn(l);
				learnFee(SkyblockItems.name(it).trim(), l);
			}
		}
		List<String> lore = SkyblockItems.lore(stack);
		Progress own = progress(lore);
		if (own != null) {
			lines.addAll(lines(own.type(), own.nextLevel(), own.left(), 0, shift));
			return !shift && own.left() > 0;
		}
		if (!slayerMenu) return false;
		Matcher item = TIER_ITEM.matcher(SkyblockItems.name(stack).trim());
		if (!item.matches()) return false;
		String type = type(item.group(1));
		int[] k = known.get(type);
		if (k == null) return false;
		int tier = item.group(2) == null ? 0 : Numbers.roman(item.group(2));
		lines.addAll(lines(type, k[0], k[1], tier, shift));
		return !shift && k[1] > 0;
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

	/** Remembers a tier item's start fee ("Revenant Horror IV" with "Cost" / "50,000 Coins" in its lore). */
	private static void learnFee(String name, List<String> lore) {
		Matcher item = TIER_ITEM.matcher(name);
		if (!item.matches() || item.group(2) == null) return;
		Fee f = fee(lore);
		if (f == null) return;
		int tier = Numbers.roman(item.group(2));
		if (tier < 1 || tier > 5) return;
		fees.computeIfAbsent(type(item.group(1)), t -> new Fee[5])[tier - 1] = f;
	}

	/** The start fee in a tier item's lore: a "Cost" line, then "2,000 Coins" (or both on one line). Public for the self-test. */
	public static Fee fee(List<String> lore) {
		for (int i = 0; i < lore.size(); i++) {
			String line = lore.get(i).trim();
			if (!line.startsWith("Cost")) continue;
			for (int j = i; j < Math.min(lore.size(), i + 3); j++) {
				Matcher m = COST_LINE.matcher(lore.get(j).trim());
				if (!m.matches()) continue;
				double v = Numbers.parse(m.group(1));
				if (Double.isNaN(v) || v <= 0) break;
				return new Fee((long) v, m.group(2).toLowerCase(Locale.ROOT));
			}
		}
		return null;
	}

	/** Fee for one tier: what the menu showed, else the usual coin fee (none known for Vampire, which costs motes). */
	public static Fee feeFor(String type, int tier) {
		Fee[] seen = fees.get(type);
		if (seen != null && seen[tier - 1] != null) return seen[tier - 1];
		long usual = usualCost(type, tier);
		if (usual == 0) return null;
		return new Fee(com.sbrat.data.Election.hasPerk("Slashed Pricing") ? usual / 2 : usual, "coins");
	}

	/** Coins a quest costs without discounts, 0 if there's no such tier or it isn't paid in coins. */
	private static long usualCost(String type, int tier) {
		if (type.equals("vampire") || tier < 1 || tier > maxTier(type)) return 0;
		return (type.equals("blaze") ? BLAZE_COST : COST)[tier - 1];
	}

	/** What a quest really took from your purse or bank, if that's near its usual price (discounts go to about half). Public for the tests. */
	public static void learnPaid(String type, int tier, double coins) {
		long usual = usualCost(type, tier);
		if (usual == 0 || coins < usual * 0.4 || coins > usual * 1.01) return;
		fees.computeIfAbsent(type, t -> new Fee[5])[tier - 1] = new Fee(Math.round(coins), "coins");
	}

	/** XP left until this slayer's next level, 0 if it's maxed, -1 if unknown. */
	static int left(String type) {
		int[] k = known.get(type);
		return k == null ? -1 : k[1];
	}

	/** What the quests for {@code left} XP cost at one tier: "1.25M coins", or "" if the price isn't known. Public for the tests. */
	public static String costToLevel(String type, int tier, int left, double perBoss) {
		if (tier < 1 || tier > maxTier(type) || left <= 0 || !(perBoss > 0)) return "";
		Fee f = feeFor(type, tier);
		return f == null ? "" : costText(f, (int) Math.ceil(left / perBoss));
	}

	/** "zombie" from "Revenant Horror". */
	public static String type(String boss) {
		return switch (boss) {
			case "Revenant Horror", "Atoned Horror" -> "zombie";
			case "Tarantula Broodfather", "Conjoined Brood" -> "spider";
			case "Sven Packmaster", "Packmaster Soul" -> "wolf";
			case "Voidgloom Seraph" -> "enderman";
			case "Inferno Demonlord" -> "blaze";
			default -> "vampire";
		};
	}

	/** Highest boss tier for a slayer. Enderman and Blaze still have no tier 5 (checked December 29, 2026). */
	public static int maxTier(String type) {
		return switch (type) {
			case "enderman", "blaze" -> 4;
			default -> 5;
		};
	}

	/** Slayer XP one boss gives without bonuses, 0 for a tier there's no such thing as. */
	static int xp(String type, int tier) {
		return tier < 1 || tier > maxTier(type) ? 0 : (type.equals("vampire") ? VAMPIRE_XP : XP)[tier - 1];
	}

	/** Kills of one tier needed for {@code left} XP. Public for the self-test. */
	public static int kills(String type, int tier, int left) {
		return (int) Math.ceil(left / (double) xp(type, tier));
	}

	/** The text after "Kills to LVL n: ", e.g. "8,000 T1 · 1,600 T2". Tier 0 lists every tier. Public for the self-test. */
	public static String counts(String type, int left, int tier) {
		List<String> parts = new ArrayList<>();
		int from = tier > 0 ? tier : 1, to = tier > 0 ? tier : maxTier(type);
		for (int t = from; t <= Math.min(to, maxTier(type)); t++) parts.add(Numbers.full(kills(type, t, left)) + " T" + t);
		return String.join(" · ", parts);
	}

	private static List<Component> lines(String type, int nextLevel, int left, int tier, boolean shift) {
		List<Component> out = new ArrayList<>();
		if (left <= 0) {
			out.add(Component.literal("Slayer level maxed").withStyle(ChatFormatting.GREEN));
			return out;
		}
		String c = counts(type, left, tier);
		if (c.isEmpty()) return out;
		out.add(Component.empty());
		if (!shift) {
			out.add(Component.literal("Kills to LVL " + nextLevel + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(c).withStyle(ChatFormatting.LIGHT_PURPLE)));
			return out;
		}
		// Shift: one line per tier with kills and what the quests cost
		out.add(Component.literal("Cost to LVL " + nextLevel + ":").withStyle(ChatFormatting.GRAY));
		int from = tier > 0 ? tier : 1, to = tier > 0 ? tier : maxTier(type);
		for (int t = from; t <= Math.min(to, maxTier(type)); t++) {
			int k = kills(type, t, left);
			MutableComponent row = Component.literal(" T" + t + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(Numbers.full(k) + " kills").withStyle(ChatFormatting.LIGHT_PURPLE));
			Fee f = feeFor(type, t);
			if (f != null) {
				row.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
						.append(Component.literal(costText(f, k)).withStyle(f.currency().equals("motes") ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD));
			}
			out.add(row);
		}
		return out;
	}

	/** "8M coins" for k quests at fee f. Public for the self-test. */
	public static String costText(Fee f, int k) {
		return Numbers.coins((double) f.amount() * k) + " " + f.currency();
	}
}
