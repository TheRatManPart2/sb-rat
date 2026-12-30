package com.sbrat.feature.pv;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sbrat.data.Prices;
import com.sbrat.util.SkyblockItems;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * One SkyBlock profile of one player, parsed from Hypixel's /v2/skyblock/profiles response.
 * Inventories stay as legacy item compounds until the screen turns them into stacks.
 */
public final class ProfileData {
	public static final List<String> SKILL_ORDER = List.of("FARMING", "MINING", "COMBAT", "FORAGING", "FISHING",
			"ENCHANTING", "ALCHEMY", "TAMING", "CARPENTRY", "HUNTING", "RUNECRAFTING", "SOCIAL");
	/** Skills that count towards the skill average. */
	public static final List<String> AVERAGE_SKILLS = List.of("FARMING", "MINING", "COMBAT", "FORAGING", "FISHING",
			"ENCHANTING", "ALCHEMY", "TAMING", "CARPENTRY");
	public static final List<String> SLAYERS = List.of("zombie", "spider", "wolf", "enderman", "blaze", "vampire");
	public static final List<String> CLASSES = List.of("healer", "mage", "berserk", "archer", "tank");

	public record Pet(String type, String tier, double exp, boolean active, String heldItem, int candy) {}

	public String profileId = "";
	public String cuteName = "";
	public String gameMode = "";
	public boolean selected;
	public int memberCount = 1;
	public boolean apiInventoryEnabled;

	public double purse;
	public double bank = Double.NaN;
	public double skyblockXp;
	public int fairySouls;
	public int magicalPower = -1;
	public String selectedPower = "";
	public long firstJoin;

	public final Map<String, Double> skillXp = new LinkedHashMap<>();
	public double catacombsXp;
	public final Map<String, Double> classXp = new LinkedHashMap<>();
	public String selectedClass = "";
	public final Map<String, Integer> floorCompletions = new TreeMap<>();
	public final Map<String, Integer> masterCompletions = new TreeMap<>();
	public double secrets = -1;
	public final Map<String, Double> slayerXp = new LinkedHashMap<>();
	public final Map<String, int[]> slayerKills = new LinkedHashMap<>();
	public final Map<String, Double> essence = new LinkedHashMap<>();
	public final List<Pet> pets = new ArrayList<>();

	// Inventories (legacy NBT item compounds; empty compound = empty slot)
	public List<CompoundTag> inventory = List.of();
	public List<CompoundTag> armor = List.of();
	public List<CompoundTag> equipment = List.of();
	public List<CompoundTag> enderChest = List.of();
	public List<CompoundTag> wardrobe = List.of();
	public int wardrobeEquipped = -1;
	public List<CompoundTag> vault = List.of();
	public List<CompoundTag> accessories = List.of();
	public final Map<Integer, List<CompoundTag>> backpacks = new TreeMap<>();
	public final Map<Integer, CompoundTag> backpackIcons = new TreeMap<>();
	public final Map<String, Long> sacks = new LinkedHashMap<>();

	public static List<ProfileData> parseAll(JsonObject root, String uuid) {
		List<ProfileData> out = new ArrayList<>();
		if (!root.has("profiles") || root.get("profiles").isJsonNull()) return out;
		for (JsonElement el : root.getAsJsonArray("profiles")) {
			JsonObject p = el.getAsJsonObject();
			JsonObject members = obj(p, "members");
			if (members == null || !members.has(uuid)) continue;
			out.add(parse(p, members.getAsJsonObject(uuid), members.size()));
		}
		return out;
	}

	private static ProfileData parse(JsonObject p, JsonObject m, int memberCount) {
		ProfileData d = new ProfileData();
		d.profileId = str(p, "profile_id");
		d.cuteName = str(p, "cute_name");
		d.gameMode = str(p, "game_mode");
		d.selected = p.has("selected") && p.get("selected").getAsBoolean();
		d.memberCount = memberCount;
		JsonObject banking = obj(p, "banking");
		if (banking != null) d.bank = num(banking, "balance");

		JsonObject currencies = obj(m, "currencies");
		if (currencies != null) {
			d.purse = num(currencies, "coin_purse");
			JsonObject ess = obj(currencies, "essence");
			if (ess != null) {
				for (Map.Entry<String, JsonElement> e : ess.entrySet()) {
					if (e.getValue().isJsonObject()) d.essence.put(e.getKey(), num(e.getValue().getAsJsonObject(), "current"));
				}
			}
		}
		JsonObject leveling = obj(m, "leveling");
		if (leveling != null) d.skyblockXp = num(leveling, "experience");
		JsonObject fairy = obj(m, "fairy_soul");
		if (fairy != null) d.fairySouls = (int) num(fairy, "total_collected");
		JsonObject profile = obj(m, "profile");
		if (profile != null) d.firstJoin = (long) num(profile, "first_join");
		JsonObject accessoryBag = obj(m, "accessory_bag_storage");
		if (accessoryBag != null) {
			if (accessoryBag.has("highest_magical_power")) d.magicalPower = (int) num(accessoryBag, "highest_magical_power");
			d.selectedPower = str(accessoryBag, "selected_power");
		}

		JsonObject experience = obj(obj(m, "player_data"), "experience");
		for (String skill : SKILL_ORDER) {
			d.skillXp.put(skill, experience != null ? num(experience, "SKILL_" + skill) : 0);
		}

		JsonObject dungeons = obj(m, "dungeons");
		if (dungeons != null) {
			JsonObject types = obj(dungeons, "dungeon_types");
			JsonObject cata = obj(types, "catacombs");
			if (cata != null) {
				d.catacombsXp = num(cata, "experience");
				readCompletions(obj(cata, "tier_completions"), d.floorCompletions);
			}
			readCompletions(obj(obj(types, "master_catacombs"), "tier_completions"), d.masterCompletions);
			JsonObject classes = obj(dungeons, "player_classes");
			for (String c : CLASSES) {
				JsonObject co = obj(classes, c);
				d.classXp.put(c, co != null ? num(co, "experience") : 0);
			}
			d.selectedClass = str(dungeons, "selected_dungeon_class");
			if (dungeons.has("secrets")) d.secrets = num(dungeons, "secrets");
		}

		JsonObject bosses = obj(obj(m, "slayer"), "slayer_bosses");
		for (String boss : SLAYERS) {
			JsonObject b = obj(bosses, boss);
			d.slayerXp.put(boss, b != null ? num(b, "xp") : 0);
			int[] kills = new int[5];
			if (b != null) for (int t = 0; t < 5; t++) kills[t] = (int) num(b, "boss_kills_tier_" + t);
			d.slayerKills.put(boss, kills);
		}

		JsonObject petsData = obj(m, "pets_data");
		if (petsData != null && petsData.has("pets")) {
			for (JsonElement el : petsData.getAsJsonArray("pets")) {
				JsonObject pet = el.getAsJsonObject();
				d.pets.add(new Pet(str(pet, "type"), str(pet, "tier"), num(pet, "exp"),
						pet.has("active") && pet.get("active").getAsBoolean(), str(pet, "heldItem"), (int) num(pet, "candyUsed")));
			}
			d.pets.sort((a, b) -> {
				if (a.active() != b.active()) return a.active() ? -1 : 1;
				int r = Integer.compare(rarityIndex(b.tier()), rarityIndex(a.tier()));
				return r != 0 ? r : Double.compare(b.exp(), a.exp());
			});
		}

		JsonObject inv = obj(m, "inventory");
		d.apiInventoryEnabled = inv != null && inv.has("inv_contents");
		if (inv != null) {
			d.inventory = blob(inv, "inv_contents");
			d.armor = blob(inv, "inv_armor");
			d.equipment = blob(inv, "equipment_contents");
			d.enderChest = blob(inv, "ender_chest_contents");
			d.wardrobe = blob(inv, "wardrobe_contents");
			d.vault = blob(inv, "personal_vault_contents");
			if (inv.has("wardrobe_equipped_slot")) d.wardrobeEquipped = (int) num(inv, "wardrobe_equipped_slot");
			JsonObject bags = obj(inv, "bag_contents");
			if (bags != null) d.accessories = blob(bags, "talisman_bag");
			JsonObject packs = obj(inv, "backpack_contents");
			if (packs != null) {
				for (Map.Entry<String, JsonElement> e : packs.entrySet()) {
					d.backpacks.put(Integer.parseInt(e.getKey()), blobOf(e.getValue()));
				}
			}
			JsonObject icons = obj(inv, "backpack_icons");
			if (icons != null) {
				for (Map.Entry<String, JsonElement> e : icons.entrySet()) {
					List<CompoundTag> icon = blobOf(e.getValue());
					if (!icon.isEmpty()) d.backpackIcons.put(Integer.parseInt(e.getKey()), icon.get(0));
				}
			}
			JsonObject sacks = obj(inv, "sacks_counts");
			if (sacks != null) {
				for (Map.Entry<String, JsonElement> e : sacks.entrySet()) {
					long n = e.getValue().getAsLong();
					if (n > 0) d.sacks.put(e.getKey(), n);
				}
			}
		}
		return d;
	}

	private static void readCompletions(JsonObject o, Map<String, Integer> into) {
		if (o == null) return;
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			if (!e.getKey().equals("total")) into.put(e.getKey(), e.getValue().getAsInt());
		}
	}

	private static List<CompoundTag> blob(JsonObject parent, String key) {
		return parent.has(key) ? blobOf(parent.get(key)) : List.of();
	}

	private static List<CompoundTag> blobOf(JsonElement el) {
		if (el == null || !el.isJsonObject()) return List.of();
		JsonObject o = el.getAsJsonObject();
		return o.has("data") ? LegacyItems.decode(o.get("data").getAsString()) : List.of();
	}

	static JsonObject obj(JsonObject parent, String key) {
		if (parent == null || !parent.has(key) || !parent.get(key).isJsonObject()) return null;
		return parent.getAsJsonObject(key);
	}

	static String str(JsonObject o, String key) {
		return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
	}

	static double num(JsonObject o, String key) {
		return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : 0;
	}

	public static int rarityIndex(String tier) {
		return SkyblockItems.RARITIES.indexOf(tier.toUpperCase(Locale.ROOT));
	}

	public static String prettyName(String id) {
		StringBuilder sb = new StringBuilder();
		for (String part : id.toLowerCase(Locale.ROOT).split("_")) {
			if (part.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	// ---- derived numbers ----

	public double skillAverage() {
		double sum = 0;
		for (String s : AVERAGE_SKILLS) sum += Leveling.skill(s, skillXp.getOrDefault(s, 0.0)).precise();
		return sum / AVERAGE_SKILLS.size();
	}

	private static double itemValue(CompoundTag legacy) {
		if (legacy.isEmpty()) return 0;
		CompoundTag extra = legacy.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
		String priceId = SkyblockItems.priceId(extra);
		if (priceId.isEmpty()) return 0;
		double each = Prices.value(priceId);
		return Double.isNaN(each) ? 0 : each * Math.max(1, legacy.getByteOr("Count", (byte) 1));
	}

	public double itemsValue() {
		double v = 0;
		for (List<CompoundTag> list : List.of(inventory, armor, equipment, enderChest, wardrobe, vault, accessories)) {
			for (CompoundTag t : list) v += itemValue(t);
		}
		for (List<CompoundTag> list : backpacks.values()) for (CompoundTag t : list) v += itemValue(t);
		return v;
	}

	public double sacksValue() {
		double v = 0;
		for (Map.Entry<String, Long> e : sacks.entrySet()) {
			Prices.Bazaar bz = Prices.bazaar(e.getKey());
			double each = bz != null ? bz.instaSell() : Prices.npc(e.getKey());
			v += each * e.getValue();
		}
		return v;
	}

	public double petsValue() {
		double v = 0;
		for (Pet pet : pets) {
			int idx = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC").indexOf(pet.tier());
			if (idx < 0) continue;
			double bin = Prices.lowestBin(pet.type() + ";" + idx);
			if (!Double.isNaN(bin)) v += bin;
		}
		return v;
	}

	/** Rough net worth from base item prices (no stars, recombs, enchant values). */
	public double estimatedNetWorth() {
		return purse + (Double.isNaN(bank) ? 0 : bank) + itemsValue() + sacksValue() + petsValue();
	}
}
