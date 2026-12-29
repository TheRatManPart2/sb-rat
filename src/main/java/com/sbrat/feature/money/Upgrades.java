package com.sbrat.feature.money;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.AccessoryBook;
import com.sbrat.data.CraftBook;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.data.Recipes;
import com.sbrat.feature.item.Accessories;
import com.sbrat.feature.item.Accessories.Owned;
import com.sbrat.feature.pv.Leveling;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileData;
import com.sbrat.util.Profile;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * What to buy next: accessories and Recombobulators by coins per Accessory Power, and the next level of the two skills
 * you can level with coins, Alchemy and Carpentry. Your bag comes from its menu ({@link Accessories}), your skills
 * (and your bag, until you've opened it) from your profile.
 */
public final class Upgrades {
	/** An accessory you could get. {@code craft} is how to make it when that's cheaper than buying it, else null. */
	public record Buy(AccessoryBook.Accessory accessory, double cost, int gain, Owned replaces, CraftBook.Way craft) {
		public double perPower() { return cost / gain; }
	}

	/** Recombobulating {@code ids}, which all have the same rarity: each one costs {@code cost} and gives {@code gain}. */
	public record Recomb(String from, String to, List<String> ids, double cost, int gain) {
		public double perPower() { return cost / gain; }
	}

	/**
	 * The next level of a skill.
	 *
	 * @param level  your level now, -1 if it isn't known (then it's for 100,000 XP)
	 * @param item   what to brew, or craft
	 * @param amount how many of it
	 * @param cost   what that costs you; below 0 when selling what you crafted makes a profit
	 */
	public record Skill(String name, int level, double xp, String item, long amount, double cost) {}

	/**
	 * Alchemy XP for each bottle brewed with an ingredient (from the SkyBlock wiki); a brewing stand makes 3 bottles from
	 * one. Only the ones worth your time: the next best gives 600.
	 */
	private static final Map<String, Integer> BREWING = Map.of("ENCHANTED_SUGAR_CANE", 15_000, "ENCHANTED_BLAZE_ROD", 23_000,
			"ENCHANTED_FERMENTED_SPIDER_EYE", 15_000, "ENCHANTED_GOLD_BLOCK", 15_000, "ENCHANTED_COOKED_MUTTON", 15_000, "ENCHANTED_COOKIE", 12_000);
	private static final int BOTTLES = 3;
	/** Nobody wants to craft more than this for one level. */
	private static final int MAX_CRAFTS = 640;
	/** Carpentry XP is this share of what an NPC pays for the parts. */
	private static final double CARPENTRY = 0.03;
	private static final double UNKNOWN_LEVEL_XP = 100_000;

	private static volatile ProfileData mine;
	private static volatile String problem = "";
	private static long askedAt;
	/** The profile {@link #mine} was loaded for. */
	private static volatile String askedFor = "";

	private Upgrades() {}

	// ---- your profile ----

	/** Loads your profile if that hasn't happened in the last 10 minutes, or you switched to another one. */
	public static void loadProfile() {
		var player = Minecraft.getInstance().player;
		long now = System.currentTimeMillis();
		if (player == null) return;
		String profile = Profile.name();
		boolean switched = !profile.isEmpty() && !profile.equalsIgnoreCase(askedFor);
		if (askedAt != 0 && now - askedAt < 10 * 60_000L && !switched) return;
		if (switched && !askedFor.isEmpty()) mine = null; // the other profile's skills and bag
		askedAt = now;
		askedFor = profile;
		ProfileApi.load(player.getGameProfile().name()).whenComplete((r, e) -> {
			ProfileData found = null;
			if (r != null) {
				for (ProfileData p : r.profiles()) if (found == null || p.cuteName.equalsIgnoreCase(profile) || profile.isEmpty() && p.selected) found = p;
			}
			if (!profile.equals(askedFor)) return; // switched again while this loaded
			if (found != null) mine = found; // a failed download keeps what we already had
			problem = found != null ? "" : "Couldn't load your profile";
		});
	}

	/** Why there are no skill levels, or empty. */
	public static String problem() {
		return problem;
	}

	/** Your bag: from its menu, or from your profile while you haven't opened it. */
	public static List<Owned> bag() {
		List<Owned> seen = Accessories.owned();
		ProfileData p = mine;
		if (!seen.isEmpty() || p == null) return seen;
		List<Owned> out = new ArrayList<>();
		for (CompoundTag item : p.accessories) {
			CompoundTag extra = item.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
			String id = extra.getStringOr("id", "");
			if (!id.isEmpty()) out.add(Owned.plain(id, extra.getIntOr("rarity_upgrades", 0) > 0));
		}
		return out;
	}

	// ---- accessories ----

	/** Every accessory there is: SB-Rat's list and newer ones from Hypixel's. */
	private static Collection<AccessoryBook.Accessory> everyAccessory() {
		Map<String, AccessoryBook.Accessory> all = new LinkedHashMap<>(AccessoryBook.all());
		for (ItemRepo.Info i : ItemRepo.all()) {
			if (!"ACCESSORY".equals(i.category()) || all.containsKey(i.id())) continue;
			AccessoryBook.Accessory a = Accessories.info(i.id());
			if (a != null) all.put(i.id(), a);
		}
		return all.values();
	}

	/** The accessories you don't have that you could buy or craft, cheapest first: the cheapest one of each family. */
	public static List<Buy> missing(Collection<Owned> owned) {
		return cheapestOfFamily(offers(Accessories.missing(everyAccessory(), owned), owned, Recipes::buyPrice, CraftBook::of), Comparator.comparingDouble(Buy::cost));
	}

	/** The accessories that give the most Accessory Power for the coins, best first, one per family. */
	public static List<Buy> bestPower(Collection<Owned> owned) {
		List<Buy> offers = new ArrayList<>(offers(Accessories.missing(everyAccessory(), owned), owned, Recipes::buyPrice, CraftBook::of));
		offers.removeIf(b -> b.gain() <= 0);
		return cheapestOfFamily(offers, Comparator.comparingDouble(Buy::perPower));
	}

	private static List<Buy> cheapestOfFamily(List<Buy> offers, Comparator<Buy> order) {
		Map<String, Buy> first = new HashMap<>();
		for (Buy b : offers) first.merge(b.accessory().family(), b, (x, y) -> order.compare(y, x) < 0 ? y : x);
		return first.values().stream().sorted(order.thenComparing(b -> b.accessory().id())).toList();
	}

	/**
	 * What each accessory costs and adds. Crafting one can use up the accessory it replaces, so that part is free.
	 * Ones that can't be bought or crafted from things for sale are left out. Public for the tests.
	 */
	public static List<Buy> offers(Collection<AccessoryBook.Accessory> wanted, Collection<Owned> owned, ToDoubleFunction<String> price,
			java.util.function.Function<String, List<CraftBook.Way>> recipes) {
		Map<String, Owned> best = Accessories.best(owned);
		java.util.Set<String> have = new java.util.HashSet<>();
		for (Owned o : owned) have.add(o.id());
		List<Buy> out = new ArrayList<>();
		for (AccessoryBook.Accessory a : wanted) {
			Owned old = best.get(a.family());
			ToDoubleFunction<String> part = id -> have.contains(id) && Accessories.info(id) != null && Accessories.info(id).family().equals(a.family()) ? 0 : price.applyAsDouble(id);
			double buy = a.bound() ? Double.NaN : price.applyAsDouble(a.id());
			CraftBook.Way way = CraftFlips.cheapest(recipes.apply(a.id()), part);
			double craft = way == null ? Double.NaN : CraftFlips.cost(way, part);
			boolean crafted = !Double.isNaN(craft) && !(buy <= craft);
			double cost = crafted ? craft : buy;
			if (Double.isNaN(cost)) continue;
			out.add(new Buy(a, cost, Math.max(0, a.power() - (old == null ? 0 : old.power())), old, crafted ? way : null));
		}
		return out;
	}

	/** Recombobulating what you have, best first. Only the best of each family counts. Public for the tests. */
	public static List<Recomb> recombs(Collection<Owned> owned, double price) {
		if (Double.isNaN(price)) return List.of();
		Map<List<Object>, List<String>> groups = new LinkedHashMap<>();
		for (Owned o : Accessories.best(owned).values()) {
			String to = AccessoryBook.recombobulated(o.rarity());
			if (o.recombobulated() || to.equals(o.rarity())) continue;
			int gain = AccessoryBook.power(o.id(), to) - AccessoryBook.power(o.id(), o.rarity());
			groups.computeIfAbsent(List.of(o.rarity(), to, gain), k -> new ArrayList<>()).add(o.id());
		}
		List<Recomb> out = new ArrayList<>();
		groups.forEach((k, ids) -> out.add(new Recomb((String) k.get(0), (String) k.get(1), ids.stream().sorted().toList(), price, (int) k.get(2))));
		out.sort(Comparator.comparingDouble(Recomb::perPower));
		return out;
	}

	// ---- skills ----

	/** The cheapest way to the next level of Alchemy and Carpentry; a maxed skill is left out. */
	public static List<Skill> skills() {
		List<Skill> out = new ArrayList<>();
		for (String name : List.of("Alchemy", "Carpentry")) {
			ProfileData p = mine;
			Leveling.Level level = p == null ? null : Leveling.skill(name.toUpperCase(java.util.Locale.ROOT), p.skillXp.getOrDefault(name.toUpperCase(java.util.Locale.ROOT), 0.0));
			boolean known = level != null && level.maxLevel() > 0;
			if (known && level.maxed()) continue;
			double xp = known ? level.xpForNext() - level.xpIntoLevel() : UNKNOWN_LEVEL_XP;
			int now = known ? level.level() : -1;
			Skill s = name.equals("Alchemy") ? alchemy(now, xp, Recipes::buyPrice)
					: carpentry(now, xp, CraftBook.all().values(), Prices::npc, id -> Prices.bazaar(ExtraItems.marketId(id)),
							SkyToolsConfig.get().misc.bazaarTaxPercent / 100);
			if (s != null) out.add(s);
		}
		return out;
	}

	/** The cheapest ingredient to brew for {@code xp} Alchemy XP. Public for the tests. */
	public static Skill alchemy(int level, double xp, ToDoubleFunction<String> price) {
		Skill best = null;
		for (Map.Entry<String, Integer> e : BREWING.entrySet()) {
			double each = price.applyAsDouble(e.getKey());
			if (!(each > 0)) continue;
			long n = Math.max(1, (long) Math.ceil(xp / (e.getValue() * BOTTLES)));
			if (best == null || each * n < best.cost()) best = new Skill("Alchemy", level, xp, e.getKey(), n, each * n);
		}
		return best;
	}

	/**
	 * The cheapest thing to craft for {@code xp} Carpentry XP when you buy the parts on the bazaar and sell what you made
	 * there right away. Both have to be traded enough in a day. Public for the tests.
	 */
	public static Skill carpentry(int level, double xp, Collection<List<CraftBook.Way>> recipes, ToDoubleFunction<String> npc,
			java.util.function.Function<String, Prices.Bazaar> bazaar, double tax) {
		Skill best = null;
		for (List<CraftBook.Way> ways : recipes) {
			for (CraftBook.Way w : ways) {
				if (w.forge() || w.vanilla()) continue;
				Prices.Bazaar made = bazaar.apply(w.id());
				if (made == null || made.instaSell() <= 0) continue;
				double each = 0, worth = 0;
				for (Map.Entry<String, Integer> part : w.parts().entrySet()) worth += npc.applyAsDouble(part.getKey()) * part.getValue();
				if (worth <= 0) continue;
				long crafts = Math.max(1, (long) Math.ceil(xp / (worth * CARPENTRY)));
				if (crafts > MAX_CRAFTS || crafts * w.makes() > made.sellWeek() / 7) continue;
				for (Map.Entry<String, Integer> part : w.parts().entrySet()) {
					Prices.Bazaar bz = bazaar.apply(part.getKey());
					if (bz == null || bz.instaBuy() <= 0 || crafts * part.getValue() > bz.buyWeek() / 7) {
						each = Double.NaN;
						break;
					}
					each += bz.instaBuy() * part.getValue();
				}
				if (Double.isNaN(each)) continue;
				double cost = (each - made.instaSell() * (1 - tax) * w.makes()) * crafts;
				if (best == null || cost < best.cost()) best = new Skill("Carpentry", level, xp, w.id(), crafts * w.makes(), cost);
			}
		}
		return best;
	}
}
