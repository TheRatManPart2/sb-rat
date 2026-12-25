package com.sbrat.feature.profit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which items belong to which activity, and the chat lines that say what you got. Item IDs here are price IDs
 * (see SkyblockItems.priceId). The lists are written by tools/make_profit_drops.py.
 */
public final class ProfitDrops {
	/** "You received 7x Enchanted Potato for killing a Locust!" */
	public static final Pattern PEST_KILL = Pattern.compile("^You received ([\\d,]+)x (.+) for killing an? (.+)!$");
	/** "RARE DROP! Mutant Nether Wart (+1,344☘)": Farming Fortune, where mob drops have Magic Find. */
	public static final Pattern PEST_DROP = Pattern.compile("^(RARE|PET) DROP! (?:an? )?(.+?) \\(\\+[\\d,.]+ ?[^\\w\\s%]{0,2}\\)$");
	private static final Pattern SACK_ITEM = Pattern.compile("(?m)^\\s*\\+([\\d,]+) (.+?) \\([^()\\n]*\\)\\s*$");
	private static final Pattern SHARD_CAUGHT = Pattern.compile("^You caught (?:an? |x([\\d,]+) )(.+?) Shards?!$");
	private static final Pattern SHARD_TREASURE = Pattern.compile("^(?:[^\\w\\s\\[] ?)?(?:GOOD|GREAT|OUTSTANDING) CATCH! You caught (?:an? )?(?:a )?(.+?) Shards?(?: x([\\d,]+))?!$");
	private static final Pattern SHARD_SHARED = Pattern.compile("^LOOT SHARE!? You received (?:an? |([\\d,]+)x? )(.+?) Shards? (?:for|from) .+!$");

	public record Got(String name, int amount) {}

	private static Map<String, Set<String>> slayer = Map.of();
	private static Set<String> fishing = Set.of(), diana = Set.of();
	private static Map<String, int[]> fillets = Map.of();

	static {
		try (InputStream in = ProfitDrops.class.getResourceAsStream("/assets/sbrat/data/profit_drops.json")) {
			if (in != null) read(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (IOException | RuntimeException e) {
			com.sbrat.SkyTools.LOGGER.warn("Couldn't read the profit tracker's drop lists", e);
		}
	}

	private ProfitDrops() {}

	private static void read(JsonObject o) {
		Map<String, Set<String>> bosses = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("slayer").entrySet()) bosses.put(e.getKey(), ids(e.getValue()));
		Map<String, int[]> magma = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("fillets").entrySet()) {
			magma.put(e.getKey(), e.getValue().getAsJsonArray().asList().stream().mapToInt(JsonElement::getAsInt).toArray());
		}
		slayer = bosses;
		fishing = ids(o.get("fishing"));
		diana = ids(o.get("diana"));
		fillets = magma;
	}

	private static Set<String> ids(JsonElement list) {
		Set<String> out = new HashSet<>();
		for (JsonElement e : list.getAsJsonArray()) out.add(e.getAsString());
		return out;
	}

	/** Whether this slayer ("zombie", "wolf"...) drops the item. */
	public static boolean slayer(String family, String id) {
		return slayer.getOrDefault(family, Set.of()).contains(id);
	}

	public static boolean fishing(String id) {
		return fishing.contains(id);
	}

	public static boolean diana(String id) {
		return diana.contains(id);
	}

	/** How many Magma Fish a trophy fish ("LAVA_HORSE_GOLD") fillets into, or 0 for anything else. */
	public static int fillet(String id) {
		int cut = id.lastIndexOf('_');
		if (cut < 0) return 0;
		int tier = List.of("BRONZE", "SILVER", "GOLD", "DIAMOND").indexOf(id.substring(cut + 1));
		int[] f = tier < 0 ? null : fillets.get(id.substring(0, cut).replace("_", "").toLowerCase(Locale.ROOT));
		return f == null ? 0 : f[tier];
	}

	/** The items added, from the hover text of a "[Sacks] +123 items" line ("  +64 Raw Fish (Fishing Sack)"). */
	public static Map<String, Integer> sackItems(String hover) {
		Map<String, Integer> out = new LinkedHashMap<>();
		Matcher m = SACK_ITEM.matcher(hover);
		while (m.find()) out.merge(m.group(2).trim(), number(m.group(1)), Integer::sum);
		return out;
	}

	/** A shard that went straight to your Hunting Box, or null when the line isn't about one. */
	public static Got shard(String plain) {
		Matcher m = SHARD_CAUGHT.matcher(plain);
		if (m.matches()) return new Got(m.group(2), m.group(1) == null ? 1 : number(m.group(1)));
		m = SHARD_SHARED.matcher(plain);
		if (m.matches()) return new Got(m.group(2), m.group(1) == null ? 1 : number(m.group(1)));
		m = SHARD_TREASURE.matcher(plain);
		return m.matches() ? new Got(m.group(1), m.group(2) == null ? 1 : number(m.group(2))) : null;
	}

	static int number(String digits) {
		try {
			return Integer.parseInt(digits.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** A name for IDs that aren't in the item list: "ENCHANTMENT_SMITE_6" is "Smite 6", "GHOUL;4" is "Ghoul Pet". */
	public static String readable(String id) {
		String s = id;
		boolean pet = s.matches(".+;\\d");
		if (pet) s = s.substring(0, s.length() - 2);
		s = s.replaceFirst("^ENCHANTMENT_(?:ULTIMATE_)?", "");
		if (s.startsWith("RUNE_")) s = s.substring(5).replaceFirst("_(\\d+)$", "_RUNE_$1");
		if (s.startsWith("SHARD_")) s = s.substring(6) + "_SHARD";
		StringBuilder out = new StringBuilder();
		for (String word : s.split("[_:]+")) {
			if (word.isEmpty()) continue;
			if (!out.isEmpty()) out.append(' ');
			out.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
		}
		return pet ? out + " Pet" : out.toString();
	}
}
