package com.sbrat.config;

import com.sbrat.core.HudEditorScreen;
import dev.isxander.yacl3.api.ButtonOption;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.ListOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.OptionGroup;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import dev.isxander.yacl3.api.controller.IntegerSliderControllerBuilder;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import dev.isxander.yacl3.gui.YACLScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The settings screen (YACL). Organised into a General landing tab plus one tab per area, each with
 * described, collapsible groups — close in spirit to Skyblocker's layout.
 */
public final class ConfigScreens {
	private static final String REPO_URL = "https://github.com/itsme235again/sb-rat";

	private ConfigScreens() {}

	public static Screen create(Screen parent) {
		SkyToolsConfig c = SkyToolsConfig.get();
		SkyToolsConfig d = SkyToolsConfig.defaults();

		return YetAnotherConfigLib.createBuilder()
				.title(Component.literal("SB-Rat"))
				.category(general(parent))
				.category(economy(c, d))
				.category(items(c, d))
				.category(chat(c, d))
				.category(hud(c, d))
				.category(misc(c, d))
				.save(SkyToolsConfig::save)
				.build()
				.generateScreen(parent);
	}

	// ---- categories ----

	private static ConfigCategory general(Screen parent) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("General"))
				.tooltip(Component.literal("Welcome, and quick actions."))
				.option(LabelOption.create(Component.literal("§b§lSB-Rat §7— Hypixel SkyBlock quality-of-life")))
				.option(LabelOption.create(Component.literal(
						"§7Move and resize HUD boxes with §f/sbrat hud§7. See every command with §f/sbrat help§7.")))
				.option(LabelOption.create(Component.literal(
						"§7Pick a tab on the left to turn features on or off. Hover any option for what it does.")))
				.group(OptionGroup.createBuilder()
						.name(Component.literal("Quick actions"))
						.option(ButtonOption.createBuilder()
								.name(Component.literal("HUD editor"))
								.text(Component.literal("Open"))
								.action((Consumer<YACLScreen>) screen ->
										Minecraft.getInstance().setScreenAndShow(new HudEditorScreen(parent)))
								.build())
						.option(ButtonOption.createBuilder()
								.name(Component.literal("Website & help"))
								.text(Component.literal("Open"))
								.action((Consumer<YACLScreen>) screen -> ConfirmLinkScreen.confirmLinkNow(screen, REPO_URL))
								.build())
						.build())
				.option(LabelOption.create(Component.literal(
						"§8SB-Rat is not affiliated with Hypixel, and never reads or sends your account or session.")))
				.build();
	}

	private static ConfigCategory economy(SkyToolsConfig c, SkyToolsConfig d) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("Prices"))
				.tooltip(Component.literal("Where prices come from and how they're shown."))
				.group(groupD("Item tooltips", "Prices added to the tooltip of a SkyBlock item.",
						bool("Bazaar prices", "Insta-buy / insta-sell price from the bazaar.", d.items.tooltipBazaar, () -> c.items.tooltipBazaar, v -> c.items.tooltipBazaar = v),
						bool("Lowest BIN", "Cheapest Buy It Now on the auction house (Coflnet data).", d.items.tooltipLowestBin, () -> c.items.tooltipLowestBin, v -> c.items.tooltipLowestBin = v),
						bool("NPC sell price", "What an NPC pays for it.", d.items.tooltipNpc, () -> c.items.tooltipNpc, v -> c.items.tooltipNpc = v),
						bool("Stack total", "Also show the price for the whole stack.", d.items.tooltipStackTotal, () -> c.items.tooltipStackTotal, v -> c.items.tooltipStackTotal = v),
						bool("SkyBlock ID", "Show the internal item ID.", d.items.tooltipSkyblockId, () -> c.items.tooltipSkyblockId, v -> c.items.tooltipSkyblockId = v),
						bool("Auction price comparison", "In the auction house, show how a listing compares to the lowest BIN.", d.items.ahComparison, () -> c.items.ahComparison, v -> c.items.ahComparison = v),
						slider("Price refresh (minutes)", "How often bazaar and lowest BIN prices are downloaded.", 1, 30, 1, d.items.priceRefreshMinutes, () -> c.items.priceRefreshMinutes, v -> c.items.priceRefreshMinutes = v)))
				.group(groupD("Inventory value", "Totals shown over open chests, backpacks, sacks and the like.",
						bool("Chest / sack value", "Shows what the items in an open chest, backpack, ender chest or sack are worth.", d.items.chestValue, () -> c.items.chestValue, v -> c.items.chestValue = v),
						slider("Top items listed", "How many of the most valuable items to list.", 0, 15, 1, d.items.chestValueTopItems, () -> c.items.chestValueTopItems, v -> c.items.chestValueTopItems = v)))
				.build();
	}

	private static ConfigCategory items(SkyToolsConfig c, SkyToolsConfig d) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("Items"))
				.tooltip(Component.literal("Numbers and marks drawn on items, and item tools."))
				.group(groupD("Slot text", "Small numbers drawn in the corner of items.",
						bool("Pet level", "Shows pet level on pet items.", d.items.slotPetLevel, () -> c.items.slotPetLevel, v -> c.items.slotPetLevel = v),
						bool("Minion tier", "Shows the tier on minion items.", d.items.slotMinionTier, () -> c.items.slotMinionTier, v -> c.items.slotMinionTier = v),
						bool("Enchanted book level", "Shows the level on single-enchant books.", d.items.slotBookLevel, () -> c.items.slotBookLevel, v -> c.items.slotBookLevel = v),
						bool("Dungeon stars", "Shows star count on dungeon items.", d.items.slotDungeonStars, () -> c.items.slotDungeonStars, v -> c.items.slotDungeonStars = v),
						bool("Menu levels", "Skill, collection and slayer levels in SkyBlock menus.", d.items.slotMenuLevels, () -> c.items.slotMenuLevels, v -> c.items.slotMenuLevels = v)))
				.group(groupD("Visuals", "How items look in inventories.",
						bool("Rarity border", "Thin coloured border showing item rarity.", d.items.rarityBorder, () -> c.items.rarityBorder, v -> c.items.rarityBorder = v),
						bool("Ability cooldowns", "Shows remaining ability cooldown on hotbar items.", d.items.abilityCooldowns, () -> c.items.abilityCooldowns, v -> c.items.abilityCooldowns = v)))
				.group(groupD("Tools", "Helpers for searching and looking items up.",
						bool("Ctrl+F search", "Press Ctrl+F in an inventory to search; other items are dimmed.", d.items.inventorySearch, () -> c.items.inventorySearch, v -> c.items.inventorySearch = v),
						bool("Scrollable tooltips", "Scroll the mouse wheel over a tooltip taller than the screen to see the rest.", d.items.scrollableTooltips, () -> c.items.scrollableTooltips, v -> c.items.scrollableTooltips = v),
						bool("Official wiki", "Wiki lookup (F4 / /wiki) uses wiki.hypixel.net. Off: the fandom wiki.", d.items.wikiOfficial, () -> c.items.wikiOfficial, v -> c.items.wikiOfficial = v)))
				.build();
	}

	private static ConfigCategory chat(SkyToolsConfig c, SkyToolsConfig d) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("Chat"))
				.tooltip(Component.literal("Hide spam, add your own rules, and chat tweaks."))
				.group(groupD("Spam filter", "Hide common Hypixel spam. Only active on Hypixel.",
						bool("Enabled", "Master switch for all the filters below.", d.chat.filterEnabled, () -> c.chat.filterEnabled, v -> c.chat.filterEnabled = v),
						bool("Lobby joins", "\"X joined the lobby!\" and similar.", d.chat.hideLobbyJoins, () -> c.chat.hideLobbyJoins, v -> c.chat.hideLobbyJoins = v),
						bool("Watchdog announcements", "Watchdog / staff ban statistics.", d.chat.hideWatchdog, () -> c.chat.hideWatchdog, v -> c.chat.hideWatchdog = v),
						bool("Warping messages", "\"Warping...\", \"Sending to server...\" and friends.", d.chat.hideWarping, () -> c.chat.hideWarping, v -> c.chat.hideWarping = v),
						bool("Welcome messages", "\"Welcome to Hypixel SkyBlock!\" and update notes.", d.chat.hideWelcome, () -> c.chat.hideWelcome, v -> c.chat.hideWelcome = v),
						bool("Profile info", "\"You are playing on profile: ...\" and profile ID lines.", d.chat.hideProfileInfo, () -> c.chat.hideProfileInfo, v -> c.chat.hideProfileInfo = v),
						bool("Ability cooldown", "\"This ability is on cooldown for Xs.\"", d.chat.hideAbilityCooldown, () -> c.chat.hideAbilityCooldown, v -> c.chat.hideAbilityCooldown = v),
						bool("Blocks in the way", "\"There are blocks in the way!\" (AOTE / AOTV).", d.chat.hideBlocksInWay, () -> c.chat.hideBlocksInWay, v -> c.chat.hideBlocksInWay = v),
						bool("Ability damage", "\"Your Implosion hit 3 enemies for ...\" and similar.", d.chat.hideAbilityDamage, () -> c.chat.hideAbilityDamage, v -> c.chat.hideAbilityDamage = v),
						bool("Kill combo", "Kill combo gained / expired messages.", d.chat.hideKillCombo, () -> c.chat.hideKillCombo, v -> c.chat.hideKillCombo = v),
						bool("Teleport pads", "Teleport pad warp messages.", d.chat.hideTeleportPad, () -> c.chat.hideTeleportPad, v -> c.chat.hideTeleportPad = v),
						bool("Sky Mall", "Daily Sky Mall buff messages.", d.chat.hideSkyMall, () -> c.chat.hideSkyMall, v -> c.chat.hideSkyMall = v),
						bool("Sacks", "\"[Sacks] +123 items\" summaries.", d.chat.hideSacks, () -> c.chat.hideSacks, v -> c.chat.hideSacks = v),
						bool("Empty lines", "Blank chat lines.", d.chat.hideEmptyLines, () -> c.chat.hideEmptyLines, v -> c.chat.hideEmptyLines = v),
						bool("Friend / guild join & leave", "\"Friend > X joined.\" and \"Guild > X left.\"", d.chat.hideFriendGuildStatus, () -> c.chat.hideFriendGuildStatus, v -> c.chat.hideFriendGuildStatus = v),
						bool("Autopet", "\"Autopet equipped your ...\"", d.chat.hideAutopet, () -> c.chat.hideAutopet, v -> c.chat.hideAutopet = v)))
				.group(stringList("Custom filters",
						"Your own regexes. Any chat line matching one is hidden (matched against text without colours).",
						d.chat.customFilters, () -> c.chat.customFilters, v -> c.chat.customFilters = v, ""))
				.group(stringList("Chat rules",
						"One rule per line: regex => action. Actions: hide, sound, title: Text, replace: Text, or title+sound: Text.",
						d.chat.chatRules, () -> c.chat.chatRules, v -> c.chat.chatRules = v, "^example$ => title: Hello"))
				.group(groupD("Tweaks", "Smaller chat changes and alerts.",
						bool("Hide SkyBlock level in player chat", "Removes the [123] level prefix from player messages.", d.chat.hideSkyblockLevel, () -> c.chat.hideSkyblockLevel, v -> c.chat.hideSkyblockLevel = v),
						bool("Rare drop title", "Big title when you get a RARE / CRAZY RARE / RNGesus drop.", d.chat.rareDropAlert, () -> c.chat.rareDropAlert, v -> c.chat.rareDropAlert = v),
						bool("Rare drop sound", "Play a sound with the rare drop title.", d.chat.rareDropSound, () -> c.chat.rareDropSound, v -> c.chat.rareDropSound = v),
						bool("Server restart warning", "Title when the server you're on is about to restart.", d.chat.serverRestartAlert, () -> c.chat.serverRestartAlert, v -> c.chat.serverRestartAlert = v),
						bool("Mark players in chat", "Adds a ★ before messages from players you marked with /sbrat mark.", d.chat.markedPlayersInChat, () -> c.chat.markedPlayersInChat, v -> c.chat.markedPlayersInChat = v),
						bool("Ctrl+click to copy", "Hold Ctrl and click a chat message to copy it (also /sbrat copy).", d.chat.copyOnClick, () -> c.chat.copyOnClick, v -> c.chat.copyOnClick = v),
						bool("Coordinates → waypoint", "When someone posts coordinates (x: 1, y: 2, z: 3) a temporary waypoint appears.", d.chat.coordsToWaypoint, () -> c.chat.coordsToWaypoint, v -> c.chat.coordsToWaypoint = v),
						slider("Chat waypoint seconds", "How long coordinate waypoints stay.", 10, 600, 10, d.chat.coordsWaypointSeconds, () -> c.chat.coordsWaypointSeconds, v -> c.chat.coordsWaypointSeconds = v)))
				.build();
	}

	private static ConfigCategory hud(SkyToolsConfig c, SkyToolsConfig d) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("HUD"))
				.tooltip(Component.literal("On-screen boxes. Drag to move, scroll to resize: /sbrat hud."))
				.option(bool("Box backgrounds", "Dark background behind HUD boxes.", d.hud.backgrounds, () -> c.hud.backgrounds, v -> c.hud.backgrounds = v))
				.group(groupD("Widgets", "Each box can be turned on here and placed with /sbrat hud.",
						bool("Status (area, purse, bits)", "Where you are and how many coins/bits you have.", d.hud.status, () -> c.hud.status, v -> c.hud.status = v),
						bool("Health / mana bars", "Bars built from the action bar stats.", d.hud.statBars, () -> c.hud.statBars, v -> c.hud.statBars = v),
						bool("Hide stats from action bar", "Removes health / defense / mana from the action bar (use with the bars).", d.hud.hideActionBarStats, () -> c.hud.hideActionBarStats, v -> c.hud.hideActionBarStats = v),
						bool("Skill tracker", "Last skill XP gain, progress and XP per hour.", d.hud.skillTracker, () -> c.hud.skillTracker, v -> c.hud.skillTracker = v),
						bool("Current pet", "Your active pet.", d.hud.pet, () -> c.hud.pet, v -> c.hud.pet = v),
						bool("Mayor & minister", "Current mayor, perks and minister.", d.hud.mayor, () -> c.hud.mayor, v -> c.hud.mayor = v),
						bool("Clock", "Real-world time.", d.hud.clock, () -> c.hud.clock, v -> c.hud.clock = v),
						bool("24-hour clock", "Off: 12-hour with am/pm.", d.hud.clock24h, () -> c.hud.clock24h, v -> c.hud.clock24h = v),
						bool("Yaw / pitch", "Camera angles (useful for farming).", d.hud.yawPitch, () -> c.hud.yawPitch, v -> c.hud.yawPitch = v),
						bool("Fishing timer", "How long your bobber has been out.", d.hud.fishingTimer, () -> c.hud.fishingTimer, v -> c.hud.fishingTimer = v),
						bool("Bite alert", "Title and sound when a fish bites (!!!).", d.hud.biteAlert, () -> c.hud.biteAlert, v -> c.hud.biteAlert = v),
						bool("Custom text box", "Your own lines of text.", d.hud.customText, () -> c.hud.customText, v -> c.hud.customText = v),
						bool("Tab list widgets", "Shows chosen tab list sections on screen.", d.hud.tabWidgets, () -> c.hud.tabWidgets, v -> c.hud.tabWidgets = v),
						bool("Calendar & events", "Current SkyBlock date/time and the next few events.", d.hud.events, () -> c.hud.events, v -> c.hud.events = v)))
				.group(stringList("Custom text lines", "Lines for the custom text box. Use & for colours (&a green, &l bold).",
						d.hud.customTextLines, () -> c.hud.customTextLines, v -> c.hud.customTextLines = v, ""))
				.group(stringList("Tab widgets to show", "Tab list section names, e.g. Commissions, Powders, Pet, Skills, Garden, Pests.",
						d.hud.tabWidgetNames, () -> c.hud.tabWidgetNames, v -> c.hud.tabWidgetNames = v, ""))
				.build();
	}

	private static ConfigCategory misc(SkyToolsConfig c, SkyToolsConfig d) {
		return ConfigCategory.createBuilder()
				.name(Component.literal("Misc"))
				.tooltip(Component.literal("Auto tip, waypoints, safety and commands."))
				.group(groupD("Auto tip", "Runs /tip all on a fixed interval while on Hypixel. Off by default.",
						bool("Auto tip", "Runs /tip all on a timer while on Hypixel.", d.misc.autoTip, () -> c.misc.autoTip, v -> c.misc.autoTip = v),
						slider("Interval (minutes)", "Fixed time between /tip all. 15 is the best rate (boosters come in 15-minute waves).", 15, 60, 15, d.misc.autoTipIntervalMinutes, () -> c.misc.autoTipIntervalMinutes, v -> c.misc.autoTipIntervalMinutes = v),
						bool("Hide tip replies", "Hide Hypixel's reply to the automatic /tip all.", d.misc.hideTipMessages, () -> c.misc.hideTipMessages, v -> c.misc.hideTipMessages = v)))
				.group(groupD("Waypoints & players", "Saved / chat waypoints and marked players.",
						bool("Waypoints", "Show saved and chat waypoints.", d.misc.waypoints, () -> c.misc.waypoints, v -> c.misc.waypoints = v),
						bool("Through walls", "Draw waypoints on top of everything.", d.misc.waypointsThroughWalls, () -> c.misc.waypointsThroughWalls, v -> c.misc.waypointsThroughWalls = v),
						bool("Highlight marked players", "Outline players you marked with /sbrat mark.", d.misc.markedPlayersHighlight, () -> c.misc.markedPlayersHighlight, v -> c.misc.markedPlayersHighlight = v)))
				.group(groupD("Safety", "Warnings that protect you from scams.",
						bool("Scam warnings", "Flag chat links and classic \"free coins / claim reward\" scam phrases from other players.", d.misc.scamWarnings, () -> c.misc.scamWarnings, v -> c.misc.scamWarnings = v),
						bool("Fire sale notifications", "Chat message when a fire sale starts.", d.misc.fireSaleNotify, () -> c.misc.fireSaleNotify, v -> c.misc.fireSaleNotify = v)))
				.group(groupD("Commands & updates", "Extra commands and update checks.",
						bool("/wiki command", "Registers /wiki <term> (takes effect after restart).", d.misc.wikiCommand, () -> c.misc.wikiCommand, v -> c.misc.wikiCommand = v),
						bool("Check for updates", "Tell me in chat when a newer SB-Rat release is on GitHub (never auto-downloads).", d.misc.checkUpdates, () -> c.misc.checkUpdates, v -> c.misc.checkUpdates = v),
						bool("Event reminders", "Chat + sound a few minutes before a SkyBlock event starts (/sbrat calendar).", d.misc.eventReminders, () -> c.misc.eventReminders, v -> c.misc.eventReminders = v)))
				.group(stringList("Command aliases", "One per line: alias = command (no slashes). Example: pt = party transfer",
						d.misc.commandAliases, () -> c.misc.commandAliases, v -> c.misc.commandAliases = v, "alias = command"))
				.build();
	}

	// ---- builders ----

	private static OptionGroup group(String name, Option<?>... options) {
		OptionGroup.Builder b = OptionGroup.createBuilder().name(Component.literal(name));
		for (Option<?> o : options) b.option(o);
		return b.build();
	}

	private static OptionGroup groupD(String name, String description, Option<?>... options) {
		OptionGroup.Builder b = OptionGroup.createBuilder()
				.name(Component.literal(name))
				.description(OptionDescription.of(Component.literal(description)));
		for (Option<?> o : options) b.option(o);
		return b.build();
	}

	private static Option<Boolean> bool(String name, String description, boolean def, Supplier<Boolean> get, Consumer<Boolean> set) {
		return Option.<Boolean>createBuilder()
				.name(Component.literal(name))
				.description(OptionDescription.of(Component.literal(description)))
				.binding(def, get, set)
				.controller(TickBoxControllerBuilder::create)
				.build();
	}

	private static Option<Integer> slider(String name, String description, int min, int max, int step, int def,
										  Supplier<Integer> get, Consumer<Integer> set) {
		return Option.<Integer>createBuilder()
				.name(Component.literal(name))
				.description(OptionDescription.of(Component.literal(description)))
				.binding(def, get, set)
				.controller(o -> IntegerSliderControllerBuilder.create(o).range(min, max).step(step))
				.build();
	}

	private static ListOption<String> stringList(String name, String description, List<String> def,
												 Supplier<List<String>> get, Consumer<List<String>> set, String initial) {
		return ListOption.<String>createBuilder()
				.name(Component.literal(name))
				.description(OptionDescription.of(Component.literal(description)))
				.binding(def, get, set)
				.controller(StringControllerBuilder::create)
				.initial(initial)
				.collapsed(true)
				.build();
	}
}
