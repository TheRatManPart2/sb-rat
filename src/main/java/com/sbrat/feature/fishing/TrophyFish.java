package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.util.Locraw;
import com.sbrat.util.Profile;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trophy fish tracker: every trophy fish you catch, by fish and tier, kept per profile between sessions. A HUD on
 * the Crimson Isle shows the counts and which fish you're still missing, and a Gold or Diamond catch gets a title.
 */
public final class TrophyFish extends HudWidget {
	public static final String[] TIERS = {"Bronze", "Silver", "Gold", "Diamond"};
	private static final int[] TIER_RGB = {0xCD7F32, 0xFFFFFF, 0xFFAA00, 0x55FFFF};

	/** All trophy fish and their rarity (0 common .. 4 legendary), in Odger's menu order. */
	public static final Map<String, Integer> FISH = new java.util.LinkedHashMap<>();

	static {
		String[][] list = {
				{"Sulphur Skitter", "0"}, {"Obfuscated 1", "0"}, {"Steaming-Hot Flounder", "0"}, {"Gusher", "0"}, {"Blobfish", "0"},
				{"Slugfish", "1"}, {"Obfuscated 2", "1"}, {"Flyfish", "1"}, {"Lava Horse", "2"}, {"Mana Ray", "2"},
				{"Obfuscated 3", "2"}, {"Vanille", "2"}, {"Volcanic Stonefish", "2"}, {"Skeleton Fish", "3"}, {"Moldfin", "3"},
				{"Soul Fish", "3"}, {"Karate Fish", "3"}, {"Golden Fish", "4"}};
		for (String[] f : list) FISH.put(f[0], Integer.parseInt(f[1]));
	}

	/** How to catch each fish. */
	private static final Map<String, String> HOW = Map.ofEntries(
			Map.entry("Sulphur Skitter", "Stand within 4 blocks of a Sulphur block"),
			Map.entry("Obfuscated 1", "Use Corrupted Bait, or kill corrupted sea creatures"),
			Map.entry("Steaming-Hot Flounder", "Bobber within 2 blocks of a Blazing Volcano geyser"),
			Map.entry("Gusher", "Blazing Volcano, 7 to 16 minutes after an eruption"),
			Map.entry("Blobfish", "Anywhere on the Crimson Isle"),
			Map.entry("Slugfish", "Leave your bobber out for 20 seconds or more"),
			Map.entry("Obfuscated 2", "Use Obfuscated 1 as bait"),
			Map.entry("Flyfish", "Blazing Volcano, 8 blocks or more above the lava"),
			Map.entry("Lava Horse", "Anywhere on the Crimson Isle"),
			Map.entry("Mana Ray", "Have 1,200 mana or more (more mana, better odds)"),
			Map.entry("Obfuscated 3", "Use Obfuscated 2 as bait"),
			Map.entry("Vanille", "Use a Starter Lava Rod with no enchantments"),
			Map.entry("Volcanic Stonefish", "Blazing Volcano"),
			Map.entry("Skeleton Fish", "Burning Desert or Dragontail"),
			Map.entry("Moldfin", "Mystic Marsh"),
			Map.entry("Soul Fish", "Stronghold"),
			Map.entry("Karate Fish", "Dojo"),
			Map.entry("Golden Fish", "Shows up after 8 to 12 minutes of fishing"));

	/** This class's name for a fish however chat writes it ("Lavahorse", "Obfuscated-1"), or the name as it is. Public for the tests. */
	public static String canonical(String name) {
		String key = letters(name);
		for (String f : FISH.keySet()) if (letters(f).equals(key)) return f;
		return name;
	}

	private static String letters(String s) {
		return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	/** The chat tooltip for a trophy fish: how it's caught and how many you have of each tier. Public for the tests. */
	public static List<Component> tooltip(String name, String tierWord) {
		String fish = canonical(name);
		return tooltip(fish, tierOf(tierWord), counts().get(fish));
	}

	static List<Component> tooltip(String fish, int tier, int[] counts) {
		List<Component> out = new ArrayList<>();
		Integer rarity = FISH.get(fish);
		MutableComponent head = Component.literal(fish).withStyle(s -> s.withColor(Fishing.rarityRgb(rarity == null ? 0 : rarity)));
		if (tier >= 0) head.append(Component.literal(" " + TIERS[tier].toUpperCase(java.util.Locale.ROOT)).withStyle(s -> s.withColor(TIER_RGB[tier]).withBold(true)));
		out.add(head);
		out.add(Component.literal((rarity == null ? "" : Fishing.RARITY[rarity] + " ") + "trophy fish").withStyle(ChatFormatting.DARK_GRAY));
		String how = HOW.get(fish);
		if (how != null) {
			out.add(Component.empty());
			out.add(Component.literal("How: ").withStyle(ChatFormatting.GRAY).append(Component.literal(how).withStyle(ChatFormatting.WHITE)));
		}
		out.add(Component.empty());
		out.add(Component.literal("Caught on this profile:").withStyle(ChatFormatting.GRAY));
		for (int i = 0; i < TIERS.length; i++) {
			int n = counts == null || i >= counts.length ? 0 : counts[i], idx = i;
			out.add(Component.literal(" " + TIERS[i] + ": ").withStyle(s -> s.withColor(TIER_RGB[idx]))
					.append(Component.literal(String.valueOf(n)).withStyle(n == 0 ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE)));
		}
		return out;
	}

	public TrophyFish() {
		super("trophy_fish", "Trophy fish", 4, 140);
	}

	public static void init() {
		HudManager.add(new TrophyFish());
	}

	/** 0-3 for BRONZE..DIAMOND, -1 for anything else. Public for the self-test. */
	public static int tierOf(String word) {
		for (int i = 0; i < TIERS.length; i++) if (TIERS[i].equalsIgnoreCase(word)) return i;
		return -1;
	}

	/** This profile's counts: fish name -> {bronze, silver, gold, diamond}. */
	private static Map<String, int[]> counts() {
		String profile = Profile.name();
		return SkyToolsConfig.get().fishing.trophyCounts.computeIfAbsent(profile.isEmpty() ? "default" : profile, k -> new HashMap<>());
	}

	/** Called by {@link Fishing} for "TROPHY FISH! You caught Sulphur Skitter BRONZE!" */
	static void onCatch(String name, String tierWord) {
		String fish = canonical(name);
		int tier = tierOf(tierWord);
		if (tier < 0) return;
		int[] c = counts().computeIfAbsent(fish, k -> new int[4]);
		if (c.length < 4) c = counts().compute(fish, (k, old) -> java.util.Arrays.copyOf(old, 4));
		c[tier]++;
		SkyToolsConfig.save();
		SkyToolsConfig.Fishing cfg = SkyToolsConfig.get().fishing;
		if (cfg.trophyAlert && tier >= cfg.trophyAlertTier) {
			Notify.title(Component.literal(TIERS[tier].toUpperCase(java.util.Locale.ROOT) + " " + fish).withStyle(st -> st.withColor(TIER_RGB[tier]).withBold(true)),
					Component.literal(c[tier] == 1 ? "Your first one tracked!" : ordinal(c[tier]) + " " + TIERS[tier].toLowerCase(java.util.Locale.ROOT) + " tracked")
							.withStyle(ChatFormatting.GRAY), 50);
			Notify.ping();
		}
	}

	/** /sbr reset trophy: forgets this profile's trophy fish. */
	public static void reset() {
		counts().clear();
		SkyToolsConfig.save();
	}

	/** "1st", "2nd", "3rd", "11th"... Public for the self-test. */
	public static String ordinal(int n) {
		int t = n % 100;
		String s = t >= 11 && t <= 13 ? "th" : switch (n % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; };
		return n + s;
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().fishing.trophyHud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && (Locraw.mode().equalsIgnoreCase("crimson_isle") || SkyblockState.areaIs("Crimson Isle"));
	}

	@Override
	public List<Component> lines() {
		return build(counts());
	}

	@Override
	public List<Component> exampleLines() {
		Map<String, int[]> m = new HashMap<>();
		m.put("Sulphur Skitter", new int[]{41, 12, 3, 0});
		m.put("Lava Horse", new int[]{8, 2, 0, 0});
		m.put("Golden Fish", new int[]{1, 0, 0, 0});
		return build(m);
	}

	static List<Component> build(Map<String, int[]> counts) {
		List<Component> out = new ArrayList<>();
		out.add(title("Trophy Fish", ChatFormatting.GOLD));
		int total = 0, missing = 0;
		int[] tierTotal = new int[4];
		for (Map.Entry<String, Integer> f : FISH.entrySet()) {
			int[] c = counts.get(f.getKey());
			int sum = 0;
			if (c != null) for (int i = 0; i < Math.min(4, c.length); i++) {
				sum += c[i];
				tierTotal[i] += c[i];
			}
			if (sum == 0) {
				missing++;
				continue;
			}
			total += sum;
			MutableComponent l = Component.literal(f.getKey() + "  ").withStyle(s -> s.withColor(Fishing.rarityRgb(f.getValue())));
			for (int i = 0; i < 4; i++) {
				int n = i < c.length ? c[i] : 0;
				int idx = i;
				l.append(Component.literal((i == 0 ? "" : " ") + n).withStyle(st -> st.withColor(n == 0 ? 0x555555 : TIER_RGB[idx])));
			}
			out.add(l);
		}
		if (total == 0) {
			out.add(Component.literal("No trophy fish yet, go lava fishing!").withStyle(ChatFormatting.DARK_GRAY));
			return out;
		}
		MutableComponent t = Component.literal("Total " + total + ": ").withStyle(ChatFormatting.GRAY);
		for (int i = 0; i < 4; i++) {
			int idx = i;
			t.append(Component.literal((i == 0 ? "" : " ") + tierTotal[i]).withStyle(st -> st.withColor(TIER_RGB[idx])));
		}
		out.add(t);
		if (missing > 0) out.add(Component.literal("Never caught: " + missing + " fish").withStyle(ChatFormatting.DARK_GRAY));
		return out;
	}
}
