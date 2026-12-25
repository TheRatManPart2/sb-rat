package com.sbrat.config.ui;

import com.sbrat.core.Icon;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The icon on each settings tile. A tile takes the first entry whose word is in its name, else in its section's title,
 * else its category's icon, so a new setting gets a fitting one without doing anything.
 */
final class TileIcons {
	private TileIcons() {}

	private record Word(String text, Icon icon) {}

	private static Word word(String text, Icon icon) { return new Word(text, icon); }

	/** Words are lower case. Order matters: the first match wins. */
	private static final List<Word> WORDS = List.of(
			// colors and shared words first, so "Goblin color" is about color and not goblins
			word("etherwarp", Icon.WARP), word("teleport maze", Icon.ROUTE), word("teleport", Icon.WARP), word(" color", Icon.PALETTE),
			word("colored", Icon.PALETTE), word("beam color", Icon.PALETTE), word("hud layout", Icon.LAYOUT), word("box backgrounds", Icon.SHAPES),
			word("skyblock id", Icon.TAG), word("skyblock level", Icon.LEVEL), word("custom scoreboard", Icon.LIST), word("sb-rat's own font", Icon.FONT),
			word("tile tooltips", Icon.TOOLTIP), word("scrollable", Icon.MOUSE),
			// prices
			word("tax", Icon.PERCENT), word("sell hint", Icon.CHART), word("bazaar order", Icon.LIST), word("bazaar details", Icon.CHART),
			word("bazaar", Icon.COINS), word("compare", Icon.SCALE), word("lowest bin", Icon.GAVEL), word("auction", Icon.GAVEL), word("npc sell", Icon.PERSON),
			word("price refresh", Icon.REFRESH), word("item value", Icon.GEM),
			word("missing enchants", Icon.ENCHANT), word("craft", Icon.CRAFT), word("stack total", Icon.SACK), word("coins per", Icon.COINS),
			word("speed bonus", Icon.SPEED), word("minion", Icon.ROBOT), word("chest profit", Icon.CHEST), word("chest loot listed", Icon.LIST), word("chest loot", Icon.COINS), word("essence", Icon.GEM), word("croesus", Icon.CHEST), word("sack value", Icon.CHEST),
			word("top items", Icon.LIST), word("press shift", Icon.INFO), word("flips", Icon.CHART),
			// items
			word("pet", Icon.PAW), word("enchanted book", Icon.ENCHANT), word("stars", Icon.STAR), word("menu levels", Icon.LEVEL), word("slot", Icon.SLOT),
			word("rarity", Icon.SPARKLE), word("potion", Icon.POTION), word("customis", Icon.WAND), word("cooldown", Icon.HOURGLASS),
			word("item lock", Icon.LOCK), word("placement", Icon.BLOCK), word("tooltip", Icon.TOOLTIP),
			word("calculator", Icon.TERMINAL), word("search", Icon.SEARCH), word("tab position", Icon.LAYOUT), word("tab size", Icon.LAYOUT),
			word("quick-nav", Icon.LAYOUT), word("inventory tabs", Icon.LAYOUT), word("edit tabs", Icon.PENCIL), word("tab list", Icon.LIST),
			word("tab widgets", Icon.LIST), word("anvil", Icon.ANVIL), word("museum", Icon.MUSEUM), word("accessor", Icon.RING), word("shift-drag", Icon.MOUSE),
			word("storage", Icon.CHEST),
			// chat
			word("spam", Icon.BAN), word("filter", Icon.BAN), word("stack repeated", Icon.COPY), word("fit messages", Icon.CHAT),
			word("chat history", Icon.BOOK), word("copy", Icon.COPY), word("channel", Icon.CHAT), word("chat peek", Icon.EYE), word("chat rules", Icon.CHAT),
			word("chat buttons", Icon.CHAT), word("!w ", Icon.WARP), word("!pt", Icon.CROWN), word("party", Icon.PARTY),
			word("alt+click", Icon.PERSON), word("lobby", Icon.DOOR), word("watchdog", Icon.SHIELD), word("warp", Icon.WARP), word("protect", Icon.LOCK),
			word("rare drop", Icon.GEM), word("drop tooltips", Icon.GEM), word("restart", Icon.POWER), word("rat pet", Icon.RAT), word("rat mods", Icon.RAT),
			word("sacks", Icon.SACK), word("boss dialogue", Icon.SKULL), word("fire sale", Icon.FIRE), word("welcome", Icon.CHAT),
			word("empty lines", Icon.LIST), word("sky mall", Icon.PICKAXE), word("friend", Icon.PERSON),
			// hud
			word("scoreboard", Icon.LIST), word("money", Icon.COINS), word("health", Icon.HEART), word("action bar", Icon.HEART),
			word("skill tracker", Icon.BARS), word("mayor", Icon.CROWN), word("calendar", Icon.CALENDAR), word("24-hour", Icon.CLOCK),
			word("clock", Icon.CLOCK), word("remind", Icon.BELL), word("yaw", Icon.COMPASS), word("custom text", Icon.FONT), word("hypixel.net", Icon.EYE_OFF),
			word("blank lines", Icon.LIST),
			// mining and islands
			word("commission", Icon.LIST), word("emissar", Icon.PIN), word("powder", Icon.GEM), word("goblin", Icon.MOB), word("titanium", Icon.INGOT),
			word("glacite", Icon.GEM), word("mineshaft", Icon.CART), word("corpse", Icon.CART), word("fossil", Icon.FOSSIL), word("crystal hollows", Icon.MAP),
			word("bedrock", Icon.BLOCK),
			word("treasure", Icon.CHEST), word("pickobulus", Icon.BOMB), word("metal detector", Icon.TARGET), word("compass", Icon.COMPASS),
			word("fairy", Icon.SPARKLE), word("soul", Icon.SPARKLE), word("gift", Icon.GIFT), word("frozen", Icon.SNOW), word("ender node", Icon.BLOCK),
			word("event ready", Icon.BELL), word("found", Icon.CHECK), word("reset", Icon.UNDO), word("mining", Icon.PICKAXE),
			// dungeons and solvers
			word("mini-map", Icon.MAP), word("map", Icon.MAP), word("secret", Icon.CHEST), word("door", Icon.DOOR), word("starred", Icon.STAR),
			word("route", Icon.ROUTE), word("this room", Icon.MAP), word("blood", Icon.DROP), word("livid", Icon.EYE), word("score", Icon.TROPHY),
			word("fire freeze", Icon.SNOW), word("run timers", Icon.CLOCK), word("run summary", Icon.CHAT),
			word("death", Icon.SKULL), word("class", Icon.HELMET), word("role", Icon.HELMET), word("salvage", Icon.REFRESH),
			word("chronomatron", Icon.NOTE), word("ultrasequencer", Icon.PUZZLE), word("superpairs", Icon.COPY), word("weirdos", Icon.PERSON),
			word("trivia", Icon.INFO), word("blaze", Icon.FIRE), word("creeper", Icon.MOB), word("tic tac", Icon.CRAFT), word(" ice ", Icon.SNOW),
			word("boulder", Icon.BLOCK), word("water board", Icon.DROP),
			word("terminals", Icon.TERMINAL), word("devices", Icon.SWITCH), word("puzzler", Icon.PUZZLE), word("fetchur", Icon.GIFT), word("relay", Icon.ROUTE),
			word("harp", Icon.NOTE), word("spirit leap", Icon.WARP),
			// skills
			word("profit tracker", Icon.COINS), word("profit items", Icon.LIST), word("slayer", Icon.SWORDS), word("carry", Icon.COINS), word("miniboss", Icon.SKULL), word("kill", Icon.SWORD), word("boss mechanics", Icon.BOLT),
			word("boss", Icon.SKULL), word("trophy", Icon.TROPHY), word("creature", Icon.FISH), word("cap warning", Icon.BELL), word("double hook", Icon.HOOK),
			word("bait", Icon.BUG),
			word("fish marks", Icon.FISH), word("fishing timer", Icon.CLOCK), word("fishing", Icon.HOOK), word("hook", Icon.HOOK), word("bite", Icon.HOOK),
			word("hotspot", Icon.TARGET), word("thunder", Icon.BOLT), word("catch", Icon.FISH), word("visitor", Icon.PERSON), word("pest", Icon.BUG),
			word("crop", Icon.WHEAT), word("jacob", Icon.TROPHY), word("farming", Icon.WHEAT), word("lasso", Icon.LASSO), word("critter", Icon.SPARKLE),
			word("trapper", Icon.PAW), word("hunt", Icon.LASSO), word("shard", Icon.GEM), word("line to", Icon.ARROW), word("moonglade", Icon.MOON),
			word("temple", Icon.GATE), word("foraging", Icon.TREE),
			// misc
			word("zoom", Icon.ZOOM), word("mouse", Icon.MOUSE), word("auto tip", Icon.COINS), word(" tip ", Icon.COINS), word("booster", Icon.COOKIE),
			word("cake", Icon.CAKE), word("beacon beam", Icon.PIN), word("waypoint", Icon.PIN), word("through walls", Icon.EYE),
			word("background mode", Icon.WINDOW), word("server", Icon.SERVER), word("chocolate", Icon.EGG), word("egg", Icon.EGG), word("hoppity", Icon.EGG),
			word("composter", Icon.LEAF), word("forge", Icon.ANVIL), word("kuudra", Icon.FIRE), word("faction", Icon.FLAG), word("dojo", Icon.TARGET),
			word("enigma", Icon.SPARKLE), word("effigy", Icon.MOB), word("mirrorverse", Icon.MIRROR), word("dance", Icon.NOTE), word("burrow", Icon.SHOVEL),
			word("inquisitor", Icon.CROWN), word("diana", Icon.SHOVEL), word("fruit", Icon.PUZZLE), word("carnival", Icon.TICKET),
			word("quest", Icon.BOOK), word("damage", Icon.EYE_OFF), word("quiver", Icon.ARROW), word(" esp", Icon.EYE), word("mobs", Icon.MOB),
			word("mob names", Icon.LIST), word("scam", Icon.SHIELD), word("play it safe", Icon.SHIELD), word("fabric", Icon.DOWNLOAD),
			word("install", Icon.DOWNLOAD), word("undo", Icon.UNDO), word("refresh", Icon.REFRESH), word("update", Icon.DOWNLOAD), word("event", Icon.ROCKET),
			word(" /", Icon.TERMINAL), word("command", Icon.TERMINAL), word("alias", Icon.TERMINAL), word("short names", Icon.TAG),
			word("website", Icon.GLOBE), word("discord", Icon.CHAT), word("forget", Icon.TRASH), word("extra mods", Icon.PUZZLE), word("addon", Icon.PUZZLE),
			word("theme", Icon.PALETTE), word("font", Icon.FONT), word("sparkling", Icon.SPARKLE), word("glow", Icon.SPARKLE), word("outline", Icon.SPARKLE),
			word("alert", Icon.BELL), word("warning", Icon.BELL), word("sound", Icon.SOUND), word("from", Icon.CHAT), word("plain numbers", Icon.TAG),
			word("keep", Icon.CLOCK), word("remove", Icon.TRASH), word("only", Icon.PIN));

	private static final Map<Setting, Icon> PICKED = new HashMap<>();

	private static Icon match(String text) {
		String t = " " + text.toLowerCase(Locale.ROOT) + " ";
		for (Word w : WORDS) if (t.contains(w.text)) return w.icon;
		return null;
	}

	static Icon of(Setting s, Icon categoryIcon) {
		return PICKED.computeIfAbsent(s, k -> {
			Icon byName = match(k.name);
			if (byName != null) return byName;
			Icon bySection = match(k.section);
			return bySection == null ? categoryIcon : bySection;
		});
	}
}
