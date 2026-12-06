package com.sbrat.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Estimated value of one specific item: the lowest BIN of a plain copy, plus what's been put into it —
 * enchantment books, Recombobulator, Hot / Fuming Potato Books, Art of War / Peace, gemstones, master
 * stars, ability scrolls, and other applied upgrades — each at its current bazaar / auction price.
 *
 * A plain "lowest BIN" ignores all of that, which is why a maxed item and a bare one show the same price.
 * Not included (no public price data): essence for regular dungeon stars, reforges, skins.
 */
public final class ItemValue {
	public record Part(String label, double value) {}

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
			MASTER_STARS = 1.0, GEMSTONES = 1.0, SCROLLS = 1.0, DYE = 0.9, POWER_SCROLL = 0.5;

	/** Price source, swappable for the self-test. */
	public interface PriceSource {
		double price(String itemId);
	}

	private static final PriceSource LIVE = id -> {
		double v = Prices.value(id);
		return Double.isNaN(v) ? 0 : v;
	};

	private ItemValue() {}

	public static Estimate estimate(CompoundTag data, String priceId) {
		return estimate(data, priceId, LIVE, Prices.lowestBin(priceId));
	}

	public static Estimate estimate(CompoundTag data, String priceId, PriceSource prices, double base) {
		List<Part> parts = new ArrayList<>();

		// Enchantment books: ENCHANTMENT_<NAME>_<LEVEL> on the bazaar.
		CompoundTag ench = data.getCompoundOrEmpty("enchantments");
		double enchants = 0;
		for (String name : ench.keySet()) {
			int level = ench.getIntOr(name, 0);
			if (level > 0) enchants += prices.price("ENCHANTMENT_" + name.toUpperCase(Locale.ROOT) + "_" + level);
		}
		add(parts, "Enchants", enchants * ENCHANTS);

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

		// Master stars: dungeon item stars above 5.
		int stars = Math.max(data.getIntOr("upgrade_level", 0), data.getIntOr("dungeon_item_level", 0));
		double master = 0;
		for (int i = 0; i < Math.min(5, stars - 5); i++) master += prices.price(MASTER_STAR_IDS[i]);
		add(parts, "Master stars", master * MASTER_STARS);

		// Gemstones: slot -> quality, typed slots ("JASPER_0") or universal ones ("COMBAT_0" + "COMBAT_0_gem").
		CompoundTag gems = data.getCompoundOrEmpty("gems");
		double gemValue = 0;
		for (String slot : gems.keySet()) {
			if (slot.endsWith("_gem") || slot.equals("unlocked_slots")) continue;
			String quality = gems.getStringOr(slot, "");
			if (quality.isEmpty()) quality = gems.getCompoundOrEmpty(slot).getStringOr("quality", "");
			if (quality.isEmpty()) continue;
			String base1 = slot.contains("_") ? slot.substring(0, slot.lastIndexOf('_')) : slot;
			String type = GEM_TYPES.contains(base1) ? base1 : gems.getStringOr(slot + "_gem", "");
			if (!type.isEmpty()) gemValue += prices.price(quality.toUpperCase(Locale.ROOT) + "_" + type.toUpperCase(Locale.ROOT) + "_GEM");
		}
		add(parts, "Gemstones", gemValue * GEMSTONES);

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
