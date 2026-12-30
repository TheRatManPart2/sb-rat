package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Locraw;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.EntityHitResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minion profit: which minion makes the most coins per hour at today's bazaar / NPC prices (/sbr minions),
 * what the one you've got open makes, and the total for the minions you've placed (/sbr minions mine).
 *
 * <p>Action times come from the NEU repository's minion items; drops per harvest are the wiki's averages.
 * A minion spends one action placing and one harvesting, so it harvests every 2 × action time. Each drop is
 * valued at the best of: NPC sell, bazaar insta-sell, or the bazaar price of its enchanted form ÷ how many it
 * takes (what a Super Compactor would make). Fuel and upgrades are one "speed bonus %" setting.
 */
public final class Minions {
	/** {@code forms}/{@code ratios}: compacted versions and how many raw items one takes. */
	public record Drop(String id, double perHarvest, String[] forms, double[] ratios) {
		Drop(String id, double perHarvest, Object... compacted) {
			this(id, perHarvest, ids(compacted), ratios(compacted));
		}

		private static String[] ids(Object[] c) {
			String[] out = new String[c.length / 2];
			for (int i = 0; i < out.length; i++) out[i] = (String) c[i * 2];
			return out;
		}

		private static double[] ratios(Object[] c) {
			double[] out = new double[c.length / 2];
			for (int i = 0; i < out.length; i++) out[i] = ((Number) c[i * 2 + 1]).doubleValue();
			return out;
		}
	}

	/** {@code seconds[i]}: time between actions at tier i + 1. */
	public record Minion(String key, String name, double[] seconds, List<Drop> drops) {
		public int maxTier() { return seconds.length; }
	}

	/** What one drop is worth each, and in which form you'd sell it. */
	public record Sale(String id, double each) {}

	/** One minion's earnings at a tier. */
	public record Profit(Minion minion, int tier, double perHour, List<String> breakdown) {}

	private static final Map<String, Minion> BY_KEY = new LinkedHashMap<>();
	private static final Map<String, Minion> BY_NAME = new LinkedHashMap<>();
	/** "Cobblestone Minion XI" */
	private static final Pattern TITLE = Pattern.compile("^(.+ Minion) ([IVX]+)$");

	private Minions() {}

	private static void add(String key, String name, double[] seconds, Drop... drops) {
		Minion m = new Minion(key, name, seconds, List.of(drops));
		BY_KEY.put(key, m);
		BY_NAME.put(name.toLowerCase(Locale.ROOT), m);
	}

	public static Minion byKey(String key) { return BY_KEY.get(key); }

	/** The minion a menu title like "Snow Minion XI" is for, or null. Public for the self-test. */
	public static Minion fromTitle(String title) {
		Matcher m = TITLE.matcher(title.trim());
		return m.matches() ? BY_NAME.get(m.group(1).toLowerCase(Locale.ROOT)) : null;
	}

	/** The tier in a menu title, or -1. */
	public static int tierFromTitle(String title) {
		Matcher m = TITLE.matcher(title.trim());
		return m.matches() ? Numbers.roman(m.group(2)) : -1;
	}

	/** Harvests per hour at a tier with a speed bonus (percent). Public for the self-test. */
	public static double harvestsPerHour(Minion m, int tier, double bonusPercent) {
		int t = Math.max(1, Math.min(tier, m.maxTier()));
		double seconds = m.seconds()[t - 1];
		if (seconds <= 0) return 0;
		return 3600.0 / (2 * seconds / (1 + bonusPercent / 100.0));
	}

	/** The best way to sell one of {@code d}'s items right now. */
	public static Sale bestSale(Drop d) {
		String bestId = d.id();
		double best = Math.max(Prices.npc(d.id()), bazaarSell(d.id()));
		for (int i = 0; i < d.forms().length; i++) {
			double each = bazaarSell(d.forms()[i]) / d.ratios()[i];
			// only switch for a real gain: a thin enchanted market isn't worth it for a rounding difference
			if (each > best * 1.02) {
				best = each;
				bestId = d.forms()[i];
			}
		}
		return new Sale(bestId, best);
	}

	private static double bazaarSell(String id) {
		Prices.Bazaar bz = Prices.bazaar(id);
		return bz == null || bz.instaSell() <= 0 ? 0 : bz.instaSell();
	}

	public static Profit profit(Minion m, int tier) {
		double bonus = SkyToolsConfig.get().minions.speedBonus;
		double harvests = harvestsPerHour(m, tier, bonus);
		double total = 0;
		List<String> lines = new ArrayList<>();
		for (Drop d : m.drops()) {
			Sale s = bestSale(d);
			double perHour = harvests * d.perHarvest() * s.each();
			total += perHour;
			String how = s.id().equals(d.id()) ? (bazaarSell(d.id()) >= Prices.npc(d.id()) && bazaarSell(d.id()) > 0 ? "bazaar" : "NPC")
					: "as " + ItemRepo.displayName(s.id());
			lines.add(ItemRepo.displayName(d.id()) + ": " + Numbers.coins(perHour) + "/h (" + how + ")");
		}
		return new Profit(m, Math.max(1, Math.min(tier, m.maxTier())), total, lines);
	}

	/** Every minion ranked at {@code tier} (0 = each one's top tier), best first. */
	public static List<Profit> ranked(int tier) {
		List<Profit> out = new ArrayList<>();
		for (Minion m : BY_KEY.values()) {
			if (tier > m.maxTier()) continue;
			out.add(profit(m, tier <= 0 ? m.maxTier() : tier));
		}
		out.sort((a, b) -> Double.compare(b.perHour(), a.perHour()));
		return out;
	}

	// ---- chat ----

	public static void showBest(int tier, int count) {
		if (Prices.bazaarCount() == 0) {
			Notify.chat("Bazaar prices haven't loaded yet. Give it a minute, or try /sbr refresh.");
			return;
		}
		List<Profit> list = ranked(tier);
		double bonus = SkyToolsConfig.get().minions.speedBonus;
		Notify.chat(Component.literal("Best minions" + (tier > 0 ? " at tier " + roman(tier) : " (top tier each)")
				+ (bonus > 0 ? ", +" + Numbers.full(bonus) + "% speed" : "") + ":").withStyle(ChatFormatting.YELLOW));
		for (int i = 0; i < Math.min(count, list.size()); i++) Notify.chat(row((i + 1) + ". ", list.get(i)));
		Notify.chat(Component.literal("Per minion, no fuel or upgrades unless you set a speed bonus in Settings › Prices › Minions. "
				+ "Hover a line for where the coins come from.").withStyle(ChatFormatting.DARK_GRAY));
	}

	/** /sbr minions mine: the minions you've opened on your island, and what they make together. */
	public static void showMine() {
		Map<String, String> placed = SkyToolsConfig.get().minions.placed;
		if (placed.isEmpty()) {
			Notify.chat("SB-Rat doesn't know your minions yet. Open each one's menu on your island once and they'll be listed here.");
			return;
		}
		if (Prices.bazaarCount() == 0) {
			Notify.chat("Bazaar prices haven't loaded yet. Give it a minute, or try /sbr refresh.");
			return;
		}
		List<Profit> list = new ArrayList<>();
		for (String v : placed.values()) {
			String[] p = v.split(":");
			Minion m = p.length == 2 ? BY_KEY.get(p[0]) : null;
			if (m == null) continue;
			try {
				list.add(profit(m, Integer.parseInt(p[1])));
			} catch (NumberFormatException ignored) {
			}
		}
		list.sort((a, b) -> Double.compare(b.perHour(), a.perHour()));
		double total = 0;
		for (Profit p : list) total += p.perHour();
		Notify.chat(Component.literal(list.size() == 1 ? "Your minion makes about " : "Your " + list.size() + " minions make about ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(Numbers.coins(total) + "/h").withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" (" + Numbers.coins(total * 24) + " a day)").withStyle(ChatFormatting.GRAY)));
		for (Profit p : list) Notify.chat(row("  ", p));
		// the biggest win: swap your worst minion for the best one at the same tier
		if (!list.isEmpty()) {
			Profit worst = list.get(list.size() - 1);
			List<Profit> best = ranked(worst.tier());
			if (!best.isEmpty() && best.get(0).minion() != worst.minion() && best.get(0).perHour() > worst.perHour() * 1.1) {
				Profit b = best.get(0);
				Notify.chat(Component.literal("Tip: a " + b.minion().name() + " " + roman(worst.tier()) + " would make "
						+ Numbers.coins(b.perHour() - worst.perHour()) + "/h more than your " + worst.minion().name() + ".").withStyle(ChatFormatting.GREEN));
			}
		}
		Notify.chat(Component.literal("Picked up a minion? /sbr minions forget clears the list.").withStyle(ChatFormatting.DARK_GRAY));
	}

	public static void forget() {
		SkyToolsConfig.get().minions.placed.clear();
		SkyToolsConfig.save();
		Notify.chat("Forgot your minions. Open their menus again to list them.");
	}

	private static MutableComponent row(String prefix, Profit p) {
		String hover = p.minion().name() + " " + roman(p.tier()) + "\n" + String.join("\n", p.breakdown())
				+ "\nA harvest every " + Numbers.full(Math.round(3600 / harvestsPerHour(p.minion(), p.tier(), SkyToolsConfig.get().minions.speedBonus) * 10) / 10.0) + "s"
				+ "\nClick to see its crafting recipe";
		String recipe = p.minion().key() + "_GENERATOR_" + p.tier();
		return Component.literal(prefix).withStyle(ChatFormatting.DARK_GRAY)
				.append(Component.literal(p.minion().name() + " " + roman(p.tier())).withStyle(s -> s.withColor(ChatFormatting.WHITE)
						.withClickEvent(new ClickEvent.RunCommand("/sbrat crafting " + ItemRepo.displayName(recipe)))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover)))))
				.append(Component.literal(" " + Numbers.coins(p.perHour()) + "/h").withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" · " + Numbers.coins(p.perHour() * 24) + "/day").withStyle(ChatFormatting.GRAY));
	}

	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};

	private static String roman(int tier) {
		return tier > 0 && tier < ROMAN.length ? ROMAN[tier] : Integer.toString(tier);
	}

	// ---- minion menu ----

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof InventoryScreen) return;
			String title = screen.getTitle().getString();
			Minion m = fromTitle(title);
			int tier = tierFromTitle(title);
			if (m == null || tier < 1) return;
			remember(mc, m, tier);
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mouseX, mouseY, delta) -> draw(container, g, m, tier));
		});
	}

	/** Remembers a minion on your island by where it stands, so /sbr minions mine can add them up. */
	private static void remember(Minecraft mc, Minion m, int tier) {
		if (!SkyblockState.inSkyblock() || !Locraw.mode().equalsIgnoreCase("dynamic")) return;
		BlockPos pos = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity().blockPosition() : null;
		if (pos == null) return; // opened some other way: we don't know which minion it is
		String key = pos.getX() + "," + pos.getY() + "," + pos.getZ();
		String value = m.key() + ":" + tier;
		Map<String, String> placed = SkyToolsConfig.get().minions.placed;
		if (value.equals(placed.get(key))) return;
		placed.put(key, value);
		SkyToolsConfig.save();
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Minion m, int tier) {
		if (!SkyToolsConfig.get().minions.menuProfit || !SkyblockState.inSkyblock() || Prices.bazaarCount() == 0) return;
		Profit p = profit(m, tier);
		List<String> lines = new ArrayList<>();
		lines.add("§6Makes §e" + Numbers.coins(p.perHour()) + "/h");
		lines.add("§7" + Numbers.coins(p.perHour() * 24) + " a day");
		if (tier < m.maxTier()) {
			Profit next = profit(m, tier + 1);
			lines.add("§8Tier " + roman(tier + 1) + ": §a+" + Numbers.coins(next.perHour() - p.perHour()) + "/h");
		}
		Font font = Minecraft.getInstance().font;
		int width = 0;
		for (String l : lines) width = Math.max(width, font.width(l));
		var acc = (com.sbrat.mixin.ContainerScreenAccessor) screen;
		int left = acc.sbrat$left();
		// left of the menu, under the top so the chest value box (right side) and the search bar (above) stay clear
		int x = Math.max(2, left - width - 12);
		int y = acc.sbrat$top() + acc.sbrat$imageHeight() - lines.size() * 10 - 6;
		int ph = lines.size() * 10 + 6;
		com.sbrat.core.Theme.hudBox(g, x - 4, y - 3, width + 8, ph);
		for (String l : lines) {
			com.sbrat.core.RichText.draw(g, Component.literal(l), x, y, 0xFFFFFFFF, false);
			y += 10;
		}
	}

	// ---- data ----
	// Generated from the NEU repository (action times, compacted forms) and the wiki's average drops.
	// Not listed: minions whose drops are too random to price well (Fishing, Inferno, Vampire, Voidling, Sven, Copper).
	static {
		add("ACACIA", "Acacia Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG_2", 1, "ENCHANTED_ACACIA_LOG", 160));
		add("BIRCH", "Birch Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG:2", 1, "ENCHANTED_BIRCH_LOG", 160));
		add("BLAZE", "Blaze Minion", new double[]{33, 33, 31, 31, 28.5, 28.5, 25, 25, 21, 21, 16.5, 15},
				new Drop("BLAZE_ROD", 1, "ENCHANTED_BLAZE_POWDER", 160, "ENCHANTED_BLAZE_ROD", 25600));
		add("CACTUS", "Cactus Minion", new double[]{27, 27, 25, 25, 23, 23, 21, 21, 18, 18, 15, 12},
				new Drop("CACTUS", 1, "ENCHANTED_CACTUS_GREEN", 160, "ENCHANTED_CACTUS", 25600));
		add("CARROT", "Carrot Minion", new double[]{20, 20, 18, 18, 16, 16, 14, 14, 12, 12, 10, 8},
				new Drop("CARROT_ITEM", 3, "ENCHANTED_CARROT", 160));
		add("CAVESPIDER", "Cave Spider Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13},
				new Drop("SPIDER_EYE", 1, "ENCHANTED_SPIDER_EYE", 160),
				new Drop("STRING", 0.5, "ENCHANTED_STRING", 160));
		add("CHICKEN", "Chicken Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 18, 18, 15, 12},
				new Drop("RAW_CHICKEN", 1, "ENCHANTED_RAW_CHICKEN", 160),
				new Drop("FEATHER", 1, "ENCHANTED_FEATHER", 160),
				new Drop("EGG", 1, "ENCHANTED_EGG", 144));
		add("CLAY", "Clay Minion", new double[]{32, 32, 30, 30, 27.5, 27.5, 24, 24, 20, 20, 16, 14},
				new Drop("CLAY_BALL", 4, "ENCHANTED_CLAY_BALL", 160, "ENCHANTED_CLAY_BLOCK", 25600));
		add("COAL", "Coal Minion", new double[]{15, 15, 13, 13, 12, 12, 10, 10, 9, 9, 7, 6},
				new Drop("COAL", 1, "ENCHANTED_COAL", 160, "ENCHANTED_COAL_BLOCK", 25600));
		add("COBBLESTONE", "Cobblestone Minion", new double[]{14, 14, 12, 12, 10, 10, 9, 9, 8, 8, 7, 6},
				new Drop("COBBLESTONE", 1, "ENCHANTED_COBBLESTONE", 160));
		add("COCOA", "Cocoa Beans Minion", new double[]{27, 27, 25, 25, 23, 23, 21, 21, 18, 18, 15, 12},
				new Drop("INK_SACK:3", 3, "ENCHANTED_COCOA", 160));
		add("COD", "Cod Minion", new double[]{38, 38, 34, 34, 30, 30, 26, 26, 22, 22, 18, 15},
				new Drop("RAW_FISH", 1, "ENCHANTED_RAW_FISH", 160, "ENCHANTED_COOKED_FISH", 25600));
		add("COW", "Cow Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13, 10},
				new Drop("RAW_BEEF", 1, "ENCHANTED_RAW_BEEF", 160),
				new Drop("LEATHER", 1, "ENCHANTED_LEATHER", 160));
		add("CREEPER", "Creeper Minion", new double[]{27, 27, 25, 25, 23, 23, 21, 21, 18, 18, 14},
				new Drop("SULPHUR", 1, "ENCHANTED_GUNPOWDER", 160));
		add("DARK_OAK", "Dark Oak Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG_2:1", 1, "ENCHANTED_DARK_OAK_LOG", 160));
		add("DIAMOND", "Diamond Minion", new double[]{29, 29, 27, 27, 25, 25, 22, 22, 19, 19, 15, 12},
				new Drop("DIAMOND", 1, "ENCHANTED_DIAMOND", 160, "ENCHANTED_DIAMOND_BLOCK", 25600));
		add("EMERALD", "Emerald Minion", new double[]{28, 28, 26, 26, 24, 24, 21, 21, 18, 18, 14, 12},
				new Drop("EMERALD", 1, "ENCHANTED_EMERALD", 160, "ENCHANTED_EMERALD_BLOCK", 25600));
		add("ENDERMAN", "Enderman Minion", new double[]{32, 32, 30, 30, 28, 28, 25, 25, 22, 22, 18},
				new Drop("ENDER_PEARL", 1, "ENCHANTED_ENDER_PEARL", 20));
		add("ENDER_STONE", "End Stone Minion", new double[]{26, 26, 24, 24, 22, 22, 19, 19, 16, 16, 13},
				new Drop("ENDER_STONE", 1, "ENCHANTED_ENDSTONE", 160));
		add("FLOWER", "Flower Minion", new double[]{30, 29, 28, 27, 26, 25, 24, 23, 22, 20, 18, 15},
				new Drop("YELLOW_FLOWER", 1, "ENCHANTED_DANDELION", 160));
		add("GHAST", "Ghast Minion", new double[]{50, 50, 47, 47, 44, 44, 41, 41, 38, 38, 32, 30},
				new Drop("GHAST_TEAR", 1, "ENCHANTED_GHAST_TEAR", 5));
		add("GLOWSTONE", "Glowstone Minion", new double[]{25, 25, 23, 23, 21, 21, 19, 19, 16, 16, 13, 11},
				new Drop("GLOWSTONE_DUST", 3, "ENCHANTED_GLOWSTONE_DUST", 160, "ENCHANTED_GLOWSTONE", 25600));
		add("GOLD", "Gold Minion", new double[]{22, 22, 20, 20, 18, 18, 16, 16, 14, 14, 11, 9},
				new Drop("GOLD_INGOT", 1, "ENCHANTED_GOLD", 160, "ENCHANTED_GOLD_BLOCK", 25600));
		add("GRAVEL", "Gravel Minion", new double[]{26, 26, 24, 24, 22, 22, 19, 19, 16, 16, 13},
				new Drop("GRAVEL", 0.9),
				new Drop("FLINT", 0.1, "ENCHANTED_FLINT", 160));
		add("HARD_STONE", "Hard Stone Minion", new double[]{14, 14, 12, 12, 10, 10, 9, 9, 8, 8, 7, 6},
				new Drop("HARD_STONE", 1, "ENCHANTED_HARD_STONE", 576));
		add("ICE", "Ice Minion", new double[]{14, 14, 12, 12, 10, 10, 9, 9, 8, 8, 7, 6},
				new Drop("ICE", 1, "ENCHANTED_ICE", 160, "ENCHANTED_PACKED_ICE", 25600));
		add("IRON", "Iron Minion", new double[]{17, 17, 15, 15, 14, 14, 12, 12, 10, 10, 8, 7},
				new Drop("IRON_INGOT", 1, "ENCHANTED_IRON", 160, "ENCHANTED_IRON_BLOCK", 25600));
		add("JUNGLE", "Jungle Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG:3", 1, "ENCHANTED_JUNGLE_LOG", 160));
		add("LAPIS", "Lapis Minion", new double[]{29, 29, 27, 27, 25, 25, 23, 23, 21, 21, 18, 16},
				new Drop("INK_SACK:4", 6, "ENCHANTED_LAPIS_LAZULI", 160, "ENCHANTED_LAPIS_LAZULI_BLOCK", 25600));
		add("LILY_PAD", "Lily Pad Minion", new double[]{37.5, 37.5, 33.5, 33.5, 29.5, 29.5, 25.5, 25.5, 21.5, 21.5, 17.5, 15},
				new Drop("WATER_LILY", 1, "ENCHANTED_WATER_LILY", 160));
		add("MAGMA_CUBE", "Magma Cube Minion", new double[]{32, 32, 30, 30, 28, 28, 25, 25, 22, 22, 18, 16},
				new Drop("MAGMA_CREAM", 1, "ENCHANTED_MAGMA_CREAM", 160));
		add("MELON", "Melon Minion", new double[]{24, 24, 22.5, 22.5, 21, 21, 18.5, 18.5, 16, 16, 13, 10},
				new Drop("MELON", 5, "ENCHANTED_MELON", 160, "ENCHANTED_MELON_BLOCK", 25600));
		add("MITHRIL", "Mithril Minion", new double[]{80, 80, 75, 75, 70, 70, 65, 65, 60, 60, 55, 50},
				new Drop("MITHRIL_ORE", 1, "ENCHANTED_MITHRIL", 160));
		add("MUSHROOM", "Mushroom Minion", new double[]{30, 30, 28, 28, 26, 26, 23, 23, 20, 20, 16, 12},
				new Drop("RED_MUSHROOM", 0.5, "ENCHANTED_RED_MUSHROOM", 160, "ENCHANTED_HUGE_MUSHROOM_2", 25600),
				new Drop("BROWN_MUSHROOM", 0.5, "ENCHANTED_BROWN_MUSHROOM", 160, "ENCHANTED_HUGE_MUSHROOM_1", 25600));
		add("MYCELIUM", "Mycelium Minion", new double[]{26, 25, 24, 23, 22, 21, 20, 19, 18, 16, 13, 11},
				new Drop("MYCEL", 1, "ENCHANTED_MYCELIUM", 160, "ENCHANTED_MYCELIUM_CUBE", 25600));
		add("NETHER_WARTS", "Nether Wart Minion", new double[]{50, 50, 47, 47, 44, 44, 41, 41, 38, 38, 32, 27},
				new Drop("NETHER_STALK", 3, "ENCHANTED_NETHER_STALK", 160));
		add("OAK", "Oak Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG", 1, "ENCHANTED_OAK_LOG", 160));
		add("OBSIDIAN", "Obsidian Minion", new double[]{45, 45, 42, 42, 39, 39, 35, 35, 30, 30, 24, 21},
				new Drop("OBSIDIAN", 1, "ENCHANTED_OBSIDIAN", 160));
		add("PIG", "Pig Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13, 10},
				new Drop("PORK", 1, "ENCHANTED_PORK", 160, "ENCHANTED_GRILLED_PORK", 25600));
		add("POTATO", "Potato Minion", new double[]{20, 20, 18, 18, 16, 16, 14, 14, 12, 12, 10, 8},
				new Drop("POTATO_ITEM", 3, "ENCHANTED_POTATO", 160, "ENCHANTED_BAKED_POTATO", 25600));
		add("PUFFERFISH", "Pufferfish Minion", new double[]{38, 38, 34, 34, 30, 30, 26, 26, 22, 22, 18},
				new Drop("RAW_FISH:3", 1, "ENCHANTED_PUFFERFISH", 160, "ENCHANTED_COOKED_PUFFERFISH", 25600));
		add("PUMPKIN", "Pumpkin Minion", new double[]{32, 32, 30, 30, 27, 27, 24, 24, 20, 20, 16, 12},
				new Drop("PUMPKIN", 1, "ENCHANTED_PUMPKIN", 160));
		add("QUARTZ", "Quartz Minion", new double[]{22.5, 22.5, 21, 21, 19, 19, 17, 17, 14.5, 14.5, 11.5, 10},
				new Drop("QUARTZ", 1, "ENCHANTED_QUARTZ", 160, "ENCHANTED_QUARTZ_BLOCK", 25600));
		add("RABBIT", "Rabbit Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13, 10},
				new Drop("RABBIT", 1, "ENCHANTED_RABBIT", 160, "ENCHANTED_COOKED_RABBIT", 25600),
				new Drop("RABBIT_HIDE", 0.5, "ENCHANTED_RABBIT_HIDE", 160),
				new Drop("RABBIT_FOOT", 0.5, "ENCHANTED_RABBIT_FOOT", 160));
		add("REDSTONE", "Redstone Minion", new double[]{29, 29, 27, 27, 25, 25, 23, 23, 21, 21, 18, 16},
				new Drop("REDSTONE", 4.5, "ENCHANTED_REDSTONE", 160, "ENCHANTED_REDSTONE_BLOCK", 25600));
		add("RED_SAND", "Red Sand Minion", new double[]{26, 25, 24, 23, 22, 21, 20, 19, 18, 16, 13, 11},
				new Drop("SAND:1", 1, "ENCHANTED_RED_SAND", 160, "ENCHANTED_RED_SAND_CUBE", 25600));
		add("REVENANT", "Revenant Minion", new double[]{29, 29, 26, 26, 23, 23, 19, 19, 14.5, 14.5, 10, 8},
				new Drop("ROTTEN_FLESH", 2, "ENCHANTED_ROTTEN_FLESH", 160),
				new Drop("DIAMOND", 0.2, "ENCHANTED_DIAMOND", 160, "ENCHANTED_DIAMOND_BLOCK", 25600));
		add("SALMON", "Salmon Minion", new double[]{38, 38, 34, 34, 30, 30, 26, 26, 22, 22, 18},
				new Drop("RAW_FISH:1", 1, "ENCHANTED_RAW_SALMON", 160, "ENCHANTED_COOKED_SALMON", 25600));
		add("SAND", "Sand Minion", new double[]{26, 26, 24, 24, 22, 22, 19, 19, 16, 16, 13},
				new Drop("SAND", 1, "ENCHANTED_SAND", 160, "ENCHANTED_GLASS", 25600));
		add("SHEEP", "Sheep Minion", new double[]{24, 24, 22, 22, 20, 20, 18, 18, 16, 16, 12, 9},
				new Drop("MUTTON", 1, "ENCHANTED_MUTTON", 160, "ENCHANTED_COOKED_MUTTON", 25600),
				new Drop("WOOL", 1, "ENCHANTED_WOOL", 160));
		add("SKELETON", "Skeleton Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13},
				new Drop("BONE", 1, "ENCHANTED_BONE", 160, "ENCHANTED_BONE_BLOCK", 25600));
		add("SLIME", "Slime Minion", new double[]{26, 26, 24, 24, 22, 22, 19, 19, 16, 16, 12},
				new Drop("SLIME_BALL", 1.5, "ENCHANTED_SLIME_BALL", 160, "ENCHANTED_SLIME_BLOCK", 25600));
		add("SNOW", "Snow Minion", new double[]{13, 13, 12, 12, 11, 11, 9.5, 9.5, 8, 8, 6.5, 5.8},
				new Drop("SNOW_BALL", 4));
		add("SPIDER", "Spider Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13},
				new Drop("STRING", 1, "ENCHANTED_STRING", 160),
				new Drop("SPIDER_EYE", 0.5, "ENCHANTED_SPIDER_EYE", 160));
		add("SPONGE", "Sponge Minion", new double[]{75, 75, 67, 67, 59, 59, 51, 51, 43, 43, 35},
				new Drop("SPONGE", 1, "ENCHANTED_SPONGE", 160, "ENCHANTED_WET_SPONGE", 25600));
		add("SPRUCE", "Spruce Minion", new double[]{48, 48, 45, 45, 42, 42, 38, 38, 33, 33, 27, 23},
				new Drop("LOG:1", 1, "ENCHANTED_SPRUCE_LOG", 160));
		add("SQUID", "Squid Minion", new double[]{38, 38, 34, 34, 30, 30, 26, 26, 22, 22, 18},
				new Drop("INK_SACK", 1, "ENCHANTED_INK_SACK", 80, "ENCHANTED_INK_PUDDLE", 12800));
		add("SUGAR_CANE", "Sugar Cane Minion", new double[]{22, 22, 20, 20, 18, 18, 16, 16, 14.5, 14.5, 12, 9},
				new Drop("SUGAR_CANE", 1, "ENCHANTED_PAPER", 192, "ENCHANTED_SUGAR", 160, "ENCHANTED_SUGAR_CANE", 25600));
		add("SUNFLOWER", "Sunflower Minion", new double[]{24, 23, 22, 21, 20, 19, 18, 17, 16, 15, 14, 13},
				new Drop("DOUBLE_PLANT", 1, "ENCHANTED_SUNFLOWER", 160));
		add("TARANTULA", "Tarantula Minion", new double[]{29, 29, 26, 26, 23, 23, 19, 19, 14.5, 14.5, 10, 8},
				new Drop("STRING", 2, "ENCHANTED_STRING", 160),
				new Drop("SPIDER_EYE", 1, "ENCHANTED_SPIDER_EYE", 160),
				new Drop("IRON_INGOT", 0.2, "ENCHANTED_IRON", 160, "ENCHANTED_IRON_BLOCK", 25600));
		add("TROPICAL_FISH", "Tropical Fish Minion", new double[]{38, 38, 34, 34, 30, 30, 26, 26, 22, 22, 18},
				new Drop("RAW_FISH:2", 1, "ENCHANTED_CLOWNFISH", 160, "ENCHANTED_COOKED_TROPICAL_FISH", 25600));
		add("WHEAT", "Wheat Minion", new double[]{15, 15, 13, 13, 11, 11, 10, 10, 9, 9, 8, 7},
				new Drop("WHEAT", 1, "ENCHANTED_BREAD", 60, "ENCHANTED_WHEAT", 160, "ENCHANTED_HAY_BALE", 25600),
				new Drop("SEEDS", 1.5, "ENCHANTED_SEEDS", 160));
		add("ZOMBIE", "Zombie Minion", new double[]{26, 26, 24, 24, 22, 22, 20, 20, 17, 17, 13},
				new Drop("ROTTEN_FLESH", 1, "ENCHANTED_ROTTEN_FLESH", 160));
	}
}
