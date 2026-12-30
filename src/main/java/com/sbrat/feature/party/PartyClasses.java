package com.sbrat.feature.party;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.data.ApiKey;
import com.sbrat.feature.dungeon.F7Roles;
import com.sbrat.feature.pv.Backend;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileData;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which dungeon class each party member plays, so the party panel can flag two people on the same class.
 * Sources, best first: the dungeon tab list ("[42] Steve (Mage 42)"), Party Finder chat ("Steve joined the
 * dungeon group! (Mage Level 42)"), and the class selected on their SkyBlock profile (looked up only when you
 * open the party panel, through the same cached lookup as the profile viewer).
 */
public final class PartyClasses {
	public static final List<String> CLASSES = List.of("Archer", "Berserk", "Healer", "Mage", "Tank");

	/** Where a class came from. */
	public enum Source { PROFILE, PARTY_FINDER, TAB }

	public record Known(String cls, int level, Source source, long at) {}

	public static final Pattern PF_JOIN = Pattern.compile(
			"^Party Finder > (\\w{1,16}) joined the dungeon group! \\((Archer|Berserk|Healer|Mage|Tank) Level (\\d+)\\)$");
	public static final Pattern PF_SET = Pattern.compile(
			"^Party Finder > (\\w{1,16}) set (?:their|your) class to (Archer|Berserk|Healer|Mage|Tank) Level (\\d+)!?$");

	/** A class goes stale after this (people switch class between runs). */
	private static final long STALE_MS = 2 * 60 * 60_000L;

	private static final Map<String, Known> known = new ConcurrentHashMap<>();
	private static final Set<String> looking = ConcurrentHashMap.newKeySet();

	private PartyClasses() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> read(plain));
	}

	/** Reads one chat line. Public for the self-test. Returns the name it learned a class for, or null. */
	public static String read(String plain) {
		String t = plain.trim();
		Matcher m = PF_JOIN.matcher(t);
		if (!m.matches()) m = PF_SET.matcher(t);
		if (!m.matches()) return null;
		String name = m.group(1).equals("You") ? me() : m.group(1);
		if (name.isEmpty()) return null;
		put(name, m.group(2), parse(m.group(3)), Source.PARTY_FINDER);
		if (m.pattern() == PF_JOIN) warnIfDupe(name, m.group(2));
		return name;
	}

	private static void warnIfDupe(String joined, String cls) {
		if (!SkyToolsConfig.get().dungeons.dupeClassWarning) return;
		List<String> others = new ArrayList<>();
		for (Party.Member p : Party.members()) {
			if (p.name().equalsIgnoreCase(joined)) continue;
			if (cls.equals(classOf(p.name()))) others.add(p.name());
		}
		if (others.isEmpty()) return;
		Notify.chat(Component.literal("Duplicate class: " + joined + " joined as " + cls + ", but "
				+ String.join(", ", others) + (others.size() == 1 ? " is" : " are") + " already " + cls + ".")
				.withStyle(ChatFormatting.GOLD));
	}

	/**
	 * Remembers a class. The newest one wins, except that a profile lookup (what they had selected last) never replaces
	 * something we saw. In a dungeon {@link #known} reads the tab list again each time. Public for the self-test.
	 */
	public static void put(String name, String cls, int level, Source source) {
		String key = name.toLowerCase(Locale.ROOT);
		long now = System.currentTimeMillis();
		known.compute(key, (k, old) -> source == Source.PROFILE && old != null && old.source() != Source.PROFILE && fresh(old, now)
				? old : new Known(cls, level, source, now));
	}

	private static boolean fresh(Known k, long now) {
		return now - k.at() < STALE_MS;
	}

	/** The member's class ("Mage"), or "" if unknown. Checks the dungeon tab list first. */
	public static String classOf(String name) {
		Known k = known(name);
		return k == null ? "" : k.cls();
	}

	public static Known known(String name) {
		if (SkyblockState.inDungeon()) {
			String tab = F7Roles.classOf(SkyblockState.tabLines(), name);
			if (!tab.isEmpty()) put(name, tab, 0, Source.TAB);
		}
		Known k = known.get(name.toLowerCase(Locale.ROOT));
		return k != null && fresh(k, System.currentTimeMillis()) ? k : null;
	}

	/**
	 * Classes that two or more of these players have, mapped to who has them, in party order.
	 * {@code classes} maps a name to its class ("" = unknown). Public for the self-test.
	 */
	public static Map<String, List<String>> duplicates(Map<String, String> classes) {
		Map<String, List<String>> by = new LinkedHashMap<>();
		for (var e : classes.entrySet()) {
			if (e.getValue() == null || e.getValue().isEmpty()) continue;
			by.computeIfAbsent(e.getValue(), c -> new ArrayList<>()).add(e.getKey());
		}
		by.values().removeIf(l -> l.size() < 2);
		return by;
	}

	/** Classes nobody in the party has yet (only meaningful once every class is known). Public for the self-test. */
	public static List<String> missing(Collection<String> classes) {
		Set<String> have = new HashSet<>(classes);
		List<String> out = new ArrayList<>();
		for (String c : CLASSES) if (!have.contains(c)) out.add(c);
		return out;
	}

	/** Current party: name → class ("" if unknown), in party order. */
	public static Map<String, String> partyClasses() {
		Map<String, String> out = new LinkedHashMap<>();
		for (Party.Member m : Party.members()) out.put(m.name(), classOf(m.name()));
		return out;
	}

	/**
	 * Looks up the selected class on each member's SkyBlock profile for anyone we don't know yet. Only called
	 * when the party panel opens; the profile lookup caches results for 10 minutes.
	 */
	public static void lookUpUnknown() {
		if (!Backend.configured() && !ApiKey.isSet()) return;
		for (Party.Member m : Party.members()) {
			String key = m.name().toLowerCase(Locale.ROOT);
			if (known(m.name()) != null || !looking.add(key)) continue;
			ProfileApi.load(m.name()).whenComplete((r, e) -> {
				looking.remove(key);
				if (r == null) return;
				for (ProfileData p : r.profiles()) {
					if (!p.selected || p.selectedClass.isEmpty()) continue;
					String cls = ProfileData.prettyName(p.selectedClass);
					if (!CLASSES.contains(cls)) return;
					put(m.name(), cls, 0, Source.PROFILE);
					return;
				}
			});
		}
	}

	private static int parse(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String me() {
		var p = Minecraft.getInstance().player;
		return p == null ? "" : p.getGameProfile().name();
	}

	/** Self-test only. */
	public static void resetForTest() {
		known.clear();
		looking.clear();
	}
}
