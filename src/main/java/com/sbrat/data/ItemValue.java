package com.sbrat.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Estimated value of one specific item: the lowest BIN of a plain copy, plus what's been put into it —
 * enchantment books, Recombobulator, Hot / Fuming Potato Books, Art of War / Peace, gemstones, master
 * stars, ability scrolls, and other applied upgrades — each at its current bazaar / auction price.
 *
 * A plain "lowest BIN" ignores all of that, which is why a maxed item and a bare one show the same price.
 * Not included: reforges and skins.
 */
public final class ItemValue {
	/** One kind of upgrade. {@code details}: what's in it, when it's several things (each enchant, each gemstone). */
	public record Part(String label, double value, List<Part> details) {
		public Part(String label, double value) {
			this(label, value, List.of());
		}
	}

	public record Estimate(double base, List<Part> parts) {
		public double extras() {
			double s = 0;
			for (Part p : parts) s += p.value();
			return s;
		}

		public double total() {
			return (Double.isNaN(base) ? 0 : base) + extras();
		}
	}

	private static final Set<String> GEM_TYPES = Set.of("RUBY", "AMBER", "SAPPHIRE", "JADE", "AMETHYST", "TOPAZ",
			"JASPER", "OPAL", "AQUAMARINE", "CITRINE", "ONYX", "PERIDOT");
	private static final String[] MASTER_STAR_IDS = {"FIRST_MASTER_STAR", "SECOND_MASTER_STAR", "THIRD_MASTER_STAR",
			"FOURTH_MASTER_STAR", "FIFTH_MASTER_STAR"};

	/** Simple "count of an item applied" upgrades: custom-data key -> item ID. */
	private static final String[][] COUNTED = {
			{"art_of_war_count", "THE_ART_OF_WAR", "0.6"},
			{"farming_for_dummies_count", "FARMING_FOR_DUMMIES", "0.5"},
			{"jalapeno_count", "JALAPENO_BOOK", "0.8"},
			{"wood_singularity_count", "WOOD_SINGULARITY", "0.5"},
			{"mana_disintegrator_count", "MANA_DISINTEGRATOR", "0.8"},
			{"tuned_transmission", "TRANSMISSION_TUNER", "0.7"},
	};

	/**
	 * What an upgrade adds once it's applied, as a share of its own price (an applied upgrade rarely sells for
	 * its full cost). These are the rates SkyBlock networth tools use.
	 */
	public static final double ENCHANTS = 0.85, RECOMB = 0.8, HOT_POTATO = 1.0, FUMING_POTATO = 0.6, ART_OF_PEACE = 0.8,
			MASTER_STARS = 1.0, STARS = 0.75, GEMSTONES = 1.0, SCROLLS = 1.0, DYE = 0.9, POWER_SCROLL = 0.5;

	/** Price source, swappable for the self-test. */
	public interface PriceSource {
		double price(String itemId);
	}

	/** Enchants that level up by using the item: the bazaar only sells the first level. */
	private static final Set<String> GROWING = Set.of("expertise", "compact", "cultivating", "champion", "hecatomb", "toxophilite", "absorb");

	private static final PriceSource LIVE = id -> {
		double v = Prices.value(id);
		return Double.isNaN(v) ? 0 : v;
	};

	private ItemValue() {}

	public static Estimate estimate(CompoundTag data, String priceId) {
		return estimate(data, priceId, LIVE, Prices.lowestBin(priceId), ItemRepo.starCosts(data.getStringOr("id", priceId)));
	}

	public static Estimate estimate(CompoundTag data, String priceId, PriceSource prices, double base) {
		return estimate(data, priceId, prices, base, List.of());
	}

	/** @param starCosts what each star costs (see {@link ItemRepo#starCosts}) */
	public static Estimate estimate(CompoundTag data, String priceId, PriceSource prices, double base, List<Map<String, Integer>> starCosts) {
		List<Part> parts = new ArrayList<>();

		// Enchantment books: ENCHANTMENT_<NAME>_<LEVEL> on the bazaar.
		CompoundTag ench = data.getCompoundOrEmpty("enchantments");
		List<Part> enchants = new ArrayList<>();
		// On a book they aren't applied yet, so they keep their full price; a book with only one is priced as that enchant already.
		double share = priceId.equals("ENCHANTED_BOOK") ? 1 : ENCHANTS;
		for (String name : priceId.startsWith("ENCHANTMENT_") ? Set.<String>of() : ench.keySet()) {
			int level = ench.getIntOr(name, 0);
			if (level <= 0) continue;
			String key = name.toLowerCase(Locale.ROOT);
			add(enchants, pretty(key.startsWith("ultimate_") && !key.equals("ultimate_wise") && !key.equals("ultimate_jerry") ? key.substring(9) : key) + " " + level,
					prices.price("ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + (GROWING.contains(key) ? 1 : level)) * share);
		}
		addAll(parts, "Enchants", enchants);

		if (data.getIntOr("rarity_upgrades", 0) > 0) add(parts, "Recombobulator", prices.price("RECOMBOBULATOR_3000") * RECOMB);

		int potato = data.getIntOr("hot_potato_count", 0);
		if (potato > 0) {
			add(parts, "Potato books", Math.min(potato, 10) * prices.price("HOT_POTATO_BOOK") * HOT_POTATO
					+ Math.max(0, potato - 10) * prices.price("FUMING_POTATO_BOOK") * FUMING_POTATO);
		}
		if (data.getIntOr("artOfPeaceApplied", 0) > 0) add(parts, "Art of Peace", prices.price("THE_ART_OF_PEACE") * ART_OF_PEACE);
		for (String[] c : COUNTED) {
			int n = data.getIntOr(c[0], 0);
			if (n > 0) add(parts, pretty(c[1]), n * prices.price(c[1]) * Double.parseDouble(c[2]));
		}

		// Stars: essence (and items) for each, then master stars above 5. Crimson Isle gear has more than 5 normal ones.
		int stars = Math.max(data.getIntOr("upgrade_level", 0), data.getIntOr("dungeon_item_level", 0));
		double normal = 0;
		for (Map<String, Integer> cost : starCosts.subList(0, Math.clamp(stars, 0, starCosts.size()))) {
			for (Map.Entry<String, Integer> c : cost.entrySet()) normal += c.getValue() * prices.price(c.getKey());
		}
		add(parts, "Stars", normal * STARS);
		double master = 0;
		for (int i = 0; i < Math.min(5, starCosts.size() > 5 ? 0 : stars - 5); i++) master += prices.price(MASTER_STAR_IDS[i]);
		add(parts, "Master stars", master * MASTER_STARS);

		// Gemstones: slot -> quality, typed slots ("JASPER_0") or universal ones ("COMBAT_0" + "COMBAT_0_gem").
		CompoundTag gems = data.getCompoundOrEmpty("gems");
		List<Part> gemstones = new ArrayList<>();
		for (String slot : gems.keySet()) {
			if (slot.endsWith("_gem") || slot.equals("unlocked_slots")) continue;
			String quality = gems.getStringOr(slot, "");
			if (quality.isEmpty()) quality = gems.getCompoundOrEmpty(slot).getStringOr("quality", "");
			if (quality.isEmpty()) continue;
			String base1 = slot.contains("_") ? slot.substring(0, slot.lastIndexOf('_')) : slot;
			String type = GEM_TYPES.contains(base1) ? base1 : gems.getStringOr(slot + "_gem", "");
			if (!type.isEmpty()) add(gemstones, pretty(quality + " " + type), prices.price(quality.toUpperCase(Locale.ROOT) + "_" + type.toUpperCase(Locale.ROOT) + "_GEM") * GEMSTONES);
		}
		addAll(parts, "Gemstones", gemstones);

		// Ability scrolls (Hyperion etc.), applied dye, power scroll.
		ListTag scrolls = data.getListOrEmpty("ability_scroll");
		double scrollValue = 0;
		for (int i = 0; i < scrolls.size(); i++) {
			String id = scrolls.getStringOr(i, "");
			if (!id.isEmpty()) scrollValue += prices.price(id);
		}
		add(parts, "Ability scrolls", scrollValue * SCROLLS);
		String dye = data.getStringOr("dye_item", "");
		if (!dye.isEmpty()) add(parts, "Dye", prices.price(dye) * DYE);
		String power = data.getStringOr("power_ability_scroll", "");
		if (!power.isEmpty()) add(parts, "Power scroll", prices.price(power) * POWER_SCROLL);

		return new Estimate(base, List.copyOf(parts));
	}

	private static void add(List<Part> parts, String label, double value) {
		if (value > 0 && Double.isFinite(value)) parts.add(new Part(label, value));
	}

	/** Adds several things as one part, the most valuable first. */
	private static void addAll(List<Part> parts, String label, List<Part> details) {
		details.sort(Comparator.comparingDouble(Part::value).reversed());
		double sum = 0;
		for (Part p : details) sum += p.value();
		if (sum > 0) parts.add(new Part(label, sum, List.copyOf(details)));
	}

	private static String pretty(String id) {
		String s = id.toLowerCase(Locale.ROOT).replace('_', ' ');
		StringBuilder out = new StringBuilder();
		for (String w : s.split(" ")) {
			if (w.isEmpty()) continue;
			if (!out.isEmpty()) out.append(' ');
			out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return out.toString();
	}
}
