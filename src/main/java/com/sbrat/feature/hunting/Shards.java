package com.sbrat.feature.hunting;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.Http;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Attribute shards: what the shards in your Hunting Box are worth, how many shards the next level and the max level
 * of an attribute still need (and what they cost at bazaar prices), or that it's already maxed. Shard names, rarities and level costs come from the
 * NotEnoughUpdates repo.
 */
public final class Shards {
	private static final URI DATA = URI.create("https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/attribute_shards.json");
	public static final Pattern MENU = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?(?:Hunting Box|Attribute Menu)$");
	public static final Pattern OWNED = Pattern.compile("^Owned: ([\\d,]+) Shards?$");
	public static final Pattern SYPHON = Pattern.compile("^Syphon (\\d+) shards? to (?:level up|unlock)!$");
	public static final Pattern NAME_TIER = Pattern.compile("^(.+?)(?: ([IVXL]+))?$");
	public static final Pattern LORE_NAME = Pattern.compile("^(.+?)(?: ([IVXL]+))? \\(\\w+\\)$");

	public record Shard(String bazaarId, String name, String ability, String rarity) {}
	public record Data(Map<String, Shard> byName, Map<String, Shard> byAbility, Map<String, int[]> levels) {}

	private static volatile Data data = new Data(Map.of(), Map.of(), Map.of());
	private static volatile boolean loading;
	/** When the last download started: a failed or empty one is tried again after {@link #RETRY_MS}, not every tooltip frame. */
	private static volatile long lastTry;
	private static final long RETRY_MS = 5 * 60 * 1000L;

	private Shards() {}

	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().hunting.shardPrices || !SkyblockState.inSkyblock()) return;
			Screen screen = Minecraft.getInstance().gui.screen();
			if (screen == null || !MENU.matcher(Text.strip(screen.getTitle()).trim()).matches()) return;
			load();
			lines.addAll(tooltip(stack));
		});
	}

	private static void load() {
		long now = System.currentTimeMillis();
		if (!data.byName().isEmpty() || loading || now - lastTry < RETRY_MS) return;
		loading = true;
		lastTry = now;
		Http.get(DATA).thenAccept(body -> data = parse(body)).exceptionally(e -> {
			SkyTools.LOGGER.warn("Couldn't load the attribute shard list: {}", e.toString());
			return null;
		}).whenComplete((a, b) -> loading = false);
	}

	/**
	 * The bazaar's ID for a shard by its name ("Grove"). A few are sold under another name (Loch Emperor is
	 * SHARD_SEA_EMPEROR); those are known once the list is downloaded.
	 */
	public static String bazaarId(String name) {
		load();
		Shard s = data.byName().get(name.trim().toLowerCase(Locale.ROOT));
		if (s != null && !s.bazaarId().isEmpty()) return s.bazaarId();
		return "SHARD_" + name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
	}

	/** Reads NEU's attribute_shards.json. Public for the self-test. */
	public static Data parse(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		Map<String, Shard> byName = new HashMap<>(), byAbility = new HashMap<>();
		if (o.has("attributes")) {
			for (JsonElement e : o.getAsJsonArray("attributes")) {
				JsonObject a = e.getAsJsonObject();
				if (!a.has("bazaarName") || !a.has("displayName")) continue;
				Shard s = new Shard(a.get("bazaarName").getAsString(), a.get("displayName").getAsString(),
						a.has("abilityName") ? a.get("abilityName").getAsString() : "", a.has("rarity") ? a.get("rarity").getAsString() : "COMMON");
				byName.put(s.name().toLowerCase(Locale.ROOT), s);
				if (!s.ability().isEmpty()) byAbility.put(s.ability().toLowerCase(Locale.ROOT), s);
			}
		}
		Map<String, int[]> levels = new HashMap<>();
		if (o.has("attribute_levelling")) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("attribute_levelling").entrySet()) {
				var arr = e.getValue().getAsJsonArray();
				int[] costs = new int[arr.size()];
				for (int i = 0; i < costs.length; i++) costs[i] = arr.get(i).getAsInt();
				levels.put(e.getKey(), costs);
			}
		}
		return new Data(Map.copyOf(byName), Map.copyOf(byAbility), Map.copyOf(levels));
	}

	/** The shard an item in these menus stands for: by its name ("Grove Shard", "Nature Elemental V") or a lore line ("Veil (Combat)"). */
	public static Shard find(String itemName, List<String> lore, Data d) {
		String name = itemName.trim().replaceAll(" Shards?$", "");
		Matcher m = NAME_TIER.matcher(name);
		String bare = m.matches() ? m.group(1) : name;
		for (String key : new String[]{name, bare}) {
			Shard s = d.byName().get(key.toLowerCase(Locale.ROOT));
			if (s == null) s = d.byAbility().get(key.toLowerCase(Locale.ROOT));
			if (s != null) return s;
		}
		for (String line : lore) {
			Matcher l = LORE_NAME.matcher(line.trim());
			if (!l.matches()) continue;
			Shard s = d.byAbility().get(l.group(1).toLowerCase(Locale.ROOT));
			if (s == null) s = d.byName().get(l.group(1).toLowerCase(Locale.ROOT));
			if (s != null) return s;
		}
		return null;
	}

	/** The attribute level shown in the item name or lore ("Berry Eater IX" = 9; none = 0). */
	public static int level(String itemName, List<String> lore) {
		for (String line : lore) {
			Matcher l = LORE_NAME.matcher(line.trim());
			if (l.matches() && l.group(2) != null) return Numbers.roman(l.group(2));
		}
		Matcher m = NAME_TIER.matcher(itemName.trim());
		return m.matches() && m.group(2) != null ? Numbers.roman(m.group(2)) : 0;
	}

	/**
	 * Shards still needed to reach the top level: what's left of the current level plus every level after it.
	 * Levels cost {@code costs[i]} shards to go from level i to i + 1. Public for the self-test.
	 */
	public static int toMax(int[] costs, int level, int toNext) {
		if (costs == null || level >= costs.length) return 0;
		int total = toNext > 0 ? toNext : costs[level];
		for (int i = level + 1; i < costs.length; i++) total += costs[i];
		return total;
	}

	static List<Component> tooltip(ItemStack stack) {
		Data d = data;
		if (d.byName().isEmpty()) return List.of();
		String name = SkyblockItems.name(stack);
		List<String> lore = SkyblockItems.lore(stack);
		Shard s = find(name, lore, d);
		if (s == null) return List.of();
		var bz = Prices.bazaar(s.bazaarId());
		double sell = bz != null ? bz.instaSell() : 0, buy = bz != null ? bz.instaBuy() : 0;
		List<Component> out = new java.util.ArrayList<>();
		int owned = 0, toNext = 0;
		for (String line : lore) {
			Matcher o = OWNED.matcher(line.trim());
			if (o.matches()) owned = (int) Numbers.parse(o.group(1));
			Matcher y = SYPHON.matcher(line.trim());
			if (y.matches()) toNext = Integer.parseInt(y.group(1));
		}
		if (owned > 0 && sell > 0) {
			out.add(Component.literal("Worth: " + owned + " × " + Numbers.coins(sell) + " = " + Numbers.coins(owned * sell)).withStyle(ChatFormatting.GOLD));
		}
		int level = level(name, lore);
		int[] costs = d.levels().get(s.rarity());
		if (costs == null) return out;
		if (level >= costs.length) {
			out.add(Component.literal("✔ Maxed").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			return out;
		}
		int next = toNext > 0 ? toNext : costs[level];
		int max = toMax(costs, level, toNext);
		out.add(Component.literal("Next level: " + plural(next) + (buy > 0 ? " ≈ " + Numbers.coins(next * buy) : "")).withStyle(ChatFormatting.AQUA));
		out.add(Component.literal("To max: " + plural(max) + " to syphon" + (buy > 0 ? " ≈ " + Numbers.coins(max * buy) : "")).withStyle(ChatFormatting.DARK_AQUA));
		int buyMore = stillToBuy(max, owned);
		if (owned > 0) {
			out.add(buyMore == 0
					? Component.literal("  You own enough to max it!").withStyle(ChatFormatting.GREEN)
					: Component.literal("  " + buyMore + " more after the " + owned + " you own" + (buy > 0 ? " ≈ " + Numbers.coins(buyMore * buy) : "")).withStyle(ChatFormatting.GRAY));
		}
		return out;
	}

	private static String plural(int n) {
		return n + " shard" + (n == 1 ? "" : "s");
	}

	/** Shards left to get after syphoning the ones you own. Public for the self-test. */
	public static int stillToBuy(int toMax, int owned) {
		return Math.max(0, toMax - Math.max(0, owned));
	}

	/** For the chest value box: a Hunting Box shard's bazaar id and owned count, or null. */
	public static Map.Entry<String, Integer> owned(ItemStack stack) {
		Data d = data;
		load();
		List<String> lore = SkyblockItems.lore(stack);
		int owned = 0;
		for (String line : lore) {
			Matcher o = OWNED.matcher(line.trim());
			if (o.matches()) owned = (int) Numbers.parse(o.group(1));
		}
		if (owned <= 0) return null;
		Shard s = find(SkyblockItems.name(stack), lore, d);
		String id = s != null ? s.bazaarId() : bazaarId(SkyblockItems.name(stack).replaceAll(" Shards?$", ""));
		return Map.entry(id, owned);
	}
}
