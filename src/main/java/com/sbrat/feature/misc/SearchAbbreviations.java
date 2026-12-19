package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.SignEditScreenAccessor;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

import java.util.Locale;
import java.util.Map;

/**
 * Short names for items when you search the Auction House or Bazaar: type "aotv" and it searches for "Aspect
 * of the Void". Works on Hypixel's search sign (the line is swapped when you press Done, with a preview above
 * the sign while you type) and in /ahs and /bz. Only a whole search is swapped, so "aotv" changes but
 * "aotv skin" doesn't. Your own entries (Misc › Commands) come first; "ench …" becomes "Enchanted …". In the
 * Bazaar, a reforge name becomes its reforge stone ("Ancient" -> "Precursor Gear").
 */
public final class SearchAbbreviations {
	private SearchAbbreviations() {}

	/** Lower-case short name -> the item's name in game (checked against Hypixel's item list). */
	public static final Map<String, String> BUILT_IN = Map.ofEntries(
			Map.entry("aotv", "Aspect of the Void"),
			Map.entry("aote", "Aspect of the End"),
			Map.entry("aotd", "Aspect of the Dragons"),
			Map.entry("aotj", "Aspect of the Jerry"),
			Map.entry("aots", "Halberd of the Shredded"),
			Map.entry("hots", "Halberd of the Shredded"),
			Map.entry("axe of the shredded", "Halberd of the Shredded"),
			Map.entry("gs", "Giant's Sword"),
			Map.entry("giants sword", "Giant's Sword"),
			Map.entry("sf", "Shadow Fury"),
			Map.entry("fot", "Flower of Truth"),
			Map.entry("fzs", "Florid Zombie Sword"),
			Map.entry("ld", "Livid Dagger"),
			Map.entry("wcs", "Wither Cloak Sword"),
			Map.entry("necron blade", "Necron's Blade"),
			Map.entry("necron handle", "Necron's Handle"),
			Map.entry("bat wand", "Spirit Sceptre"),
			Map.entry("bonzo staff", "Bonzo's Staff"),
			Map.entry("bonzo mask", "Bonzo's Mask"),
			Map.entry("midas sword", "Midas' Sword"),
			Map.entry("jerry gun", "Jerry-chine Gun"),
			// nicknames that would otherwise match lots of other items ("hype" also finds Hyper Catalyst, Hyper Cleaver…)
			Map.entry("hype", "Hyperion"),
			Map.entry("rag", "Ragnarock"),
			Map.entry("sup", "Superior Dragon"),
			Map.entry("daed", "Daedalus Blade"),
			Map.entry("daed axe", "Daedalus Blade"),
			Map.entry("daedalus axe", "Daedalus Blade"),
			Map.entry("rag axe", "Ragnarock"),
			Map.entry("ragnarock axe", "Ragnarock"),
			Map.entry("raider axe", "Raider Sword"),
			Map.entry("fd", "Final Destination"),
			Map.entry("sa", "Shadow Assassin"),
			Map.entry("rots", "Rod of the Sea"),
			Map.entry("rol", "Rod of Legends"),
			Map.entry("roc", "Rod of Champions"),
			Map.entry("grapple", "Grappling Hook"),
			Map.entry("hpb", "Hot Potato Book"),
			Map.entry("fpb", "Fuming Potato Book"),
			Map.entry("recomb", "Recombobulator 3000"),
			Map.entry("aow", "The Art of War"),
			Map.entry("aop", "The Art of Peace"),
			Map.entry("ffd", "Farming for Dummies"),
			Map.entry("godpot", "God Potion"),
			Map.entry("gdrag", "Golden Dragon"),
			Map.entry("edrag", "Ender Dragon"));

	private static final String SEARCH_MARKER = "^^^^^^^^^^^^^^^";

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
				lastMenuTitle = screen.getTitle().getString();
				return;
			}
			if (!(screen instanceof AbstractSignEditScreen sign)) return;
			com.sbrat.core.ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				String[] lines = ((SignEditScreenAccessor) sign).sbrat$messages();
				if (!active() || !isSearchSign(lines)) return;
				String to = signSearch(lines[0]);
				if (to == null) return;
				String stone = ReforgeStones.stoneFor(lines[0]);
				String text = "Searches for: " + to + (to.equals(stone) ? " (" + lines[0].trim() + " reforge stone)" : "");
				int tw = mc.font.width(text);
				int x = (s.width - tw) / 2, y = 30;
				Theme.panel(g, x - 6, y - 4, tw + 12, 16, 0xF0151F18);
				Theme.outline(g, x - 6, y - 4, tw + 12, 16, Theme.withAlpha(Theme.GOOD, 0x99));
				g.text(mc.font, text, x, y, Theme.GOOD, false);
			});
		});
	}

	static boolean active() {
		return SkyToolsConfig.get().misc.searchAbbreviations && SkyblockState.inSkyblock();
	}

	/**
	 * Hypixel's Auction House and Bazaar search signs: what you type goes on the first line, the second is a row
	 * of ^ and the third says "Enter query". Public for the self-test.
	 */
	public static boolean isSearchSign(String[] lines) {
		if (lines == null || lines.length < 3 || lines[1] == null || lines[2] == null) return false;
		String prompt = lines[2].trim();
		return lines[1].trim().equals(SEARCH_MARKER) && (prompt.endsWith("query") || prompt.endsWith("your"));
	}

	/** Called by the sign screen just before it sends the sign's text. */
	public static void beforeSignSent(String[] lines) {
		if (!active() || !isSearchSign(lines)) return;
		String to = signSearch(lines[0]);
		if (to != null) lines[0] = to;
	}

	/** The menu open before the sign (the Bazaar's titles start with "Bazaar"), to tell its search from the AH's. */
	private static volatile String lastMenuTitle = "";

	/**
	 * What the search sign should send instead of what was typed, or null to leave it: a short name becomes the
	 * item, and in the Bazaar a reforge name becomes its reforge stone ("Ancient" -> "Precursor Gear").
	 */
	private static String signSearch(String line) {
		String to = expandOrNull(line);
		if (to != null) return to;
		return isBazaarMenu(lastMenuTitle) ? MarketCommands.bazaarStoneFor(line) : null;
	}

	/** Whether a menu title is one of the Bazaar's ("Bazaar ➜ Mining"). Public for the self-test. */
	public static boolean isBazaarMenu(String title) {
		return title != null && title.replaceAll("§.", "").trim().startsWith("Bazaar");
	}

	/** The search with its short name swapped for the item name (unchanged if it isn't one). Public for the self-test. */
	public static String expand(String search) {
		String to = expandOrNull(search);
		return to == null ? search : to;
	}

	/** Like {@link #expand} for /ahs and /bz: only while the setting is on. */
	public static String expandCommand(String search) {
		return SkyToolsConfig.get().misc.searchAbbreviations ? expand(search) : search;
	}

	/** The item name a search stands for, or null if it's not a short name. */
	public static String expandOrNull(String search) {
		if (search == null) return null;
		String key = search.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
		if (key.isEmpty()) return null;
		String own = custom(key);
		if (own != null) return own;
		String built = BUILT_IN.get(key);
		if (built != null) return built;
		if (key.startsWith("ench ") && key.length() > 5) return "Enchanted " + search.trim().substring(5).trim();
		return null;
	}

	/** Your own "short = item name" lines from the settings. */
	private static String custom(String key) {
		var list = SkyToolsConfig.get().misc.searchAbbreviationsCustom;
		if (list == null) return null;
		for (String line : list) {
			if (line == null) continue;
			int eq = line.indexOf('=');
			if (eq <= 0) continue;
			String from = line.substring(0, eq).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
			String to = line.substring(eq + 1).trim();
			if (from.equals(key) && !to.isEmpty()) return to;
		}
		return null;
	}
}
