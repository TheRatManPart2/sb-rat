package com.sbrat.config.ui;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.config.ui.Setting.Action;
import com.sbrat.config.ui.Setting.Category;
import com.sbrat.config.ui.Setting.Info;
import com.sbrat.config.ui.Setting.Section;
import com.sbrat.config.ui.Setting.Slider;
import com.sbrat.config.ui.Setting.StringList;
import com.sbrat.config.ui.Setting.Toggle;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.WaypointsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/** Every option in the settings screen, grouped into categories and sections. */
public final class SettingsRegistry {
	public static final String REPO_URL = "https://github.com/TheRatManPart2/sb-rat";
	/** Our guild Discord (the SB-Rat community server). */
	public static final String DISCORD_URL = "https://discord.gg/PCD9daTxdC";

	private static List<Category> categories;

	private SettingsRegistry() {}

	public static List<Category> categories() {
		if (categories == null) categories = build();
		return categories;
	}

	private static List<Category> build() {
		List<Category> out = new ArrayList<>();

		out.add(cat("Tools", "☰", "Everything SB-Rat can open for you. Lists pop up in chat.",
				sec("Screens", "",
						open("HUD layout", "Drag boxes to move them, scroll over a box to resize it (/sbr hud).", "Edit", HudEditorScreen::new),
						open("Storage", "Every backpack and ender chest page you've opened this session, on one screen, with search.", "Open",
								com.sbrat.feature.item.StorageOverlayScreen::new),
						open("Crafting", "Search any item's recipe, plan how many to make and the cheapest way to craft it (also O).", "Open",
								p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, "")),
						open("Waypoints", "Your chat and saved waypoints: hide, keep, delete or add your own.", "Open", WaypointsScreen::new),
						open("Party Panel", "Your party: transfer, promote, kick, warp, invite (also P or /sbr party).", "Open",
								com.sbrat.feature.party.PartyPanelScreen::new),
						open("Inventory tabs", "Edit the tab buttons under your inventory. You can also right-click a tab.", "Edit",
								p -> new com.sbrat.feature.item.QuickNavEditScreen(p, 0)),
						open("Customise items", "Give your items a name (& for colors), another item's look, an armor dye, a trim or a glint. Only you see it.", "Open",
								com.sbrat.feature.item.ItemCustomiseScreen::new)),
				sec("Lists", "",
						chat("Museum donations", "The cheapest items you haven't donated. Look through your museum's pages once first.", "Show",
								com.sbrat.feature.item.Museum::show),
						chat("Missing accessories", "The cheapest accessories you don't have. Open your Accessory Bag once first.", "Show",
								com.sbrat.feature.item.Accessories::show),
						chat("Hunting guide", "What you can hunt, where, and what its shard is worth.", "Show", com.sbrat.feature.hunting.Hunting::guide),
						chat("Bazaar flips", "The best bazaar order flips right now, after tax.", "Show",
								() -> com.sbrat.feature.misc.PriceCommands.bazaarFlips(10)),
						chat("Mayor", "The mayor, the minister and their perks.", "Show", com.sbrat.Commands::mayor),
						chat("Calendar", "Today's SkyBlock date and the next events.", "Show", com.sbrat.Commands::printCalendar)),
				sec("SB-Rat", "",
						chat("Check for updates", "Look for a newer release on GitHub now.", "Check", com.sbrat.feature.misc.UpdateChecker::manualCheck),
						chat("Undo last update", "Go back to the version you had before the last auto-update, when you close Minecraft.", "Undo",
								com.sbrat.feature.misc.AutoUpdater::undoLastUpdate),
						chat("Refresh data", "Download prices, item data and the mayor again.", "Refresh", com.sbrat.Commands::refresh),
						new Action("Website & help", "Guide, changelog and downloads on GitHub.", "Open",
								s -> ConfirmLinkScreen.confirmLinkNow(s, java.net.URI.create(REPO_URL))),
						new Action("Discord", "Join our Discord for help, ideas and update news.", "Join",
								s -> ConfirmLinkScreen.confirmLinkNow(s, java.net.URI.create(DISCORD_URL))),
						chat("Forget museum", "Clear what SB-Rat remembers about your museum.", "Forget", com.sbrat.feature.item.Museum::reset),
						chat("Forget accessories", "Clear what SB-Rat remembers about your Accessory Bag.", "Forget", com.sbrat.feature.item.Accessories::reset)),
				sec("Addons", "",
						open("Extra mods", "Turn SB-Rat addons (extra mods made for SB-Rat) on or off. Changes apply when you restart Minecraft.", "Addons",
								com.sbrat.feature.misc.AddonsScreen::new))));

		out.add(cat("General", "⌂", "Welcome to SB-Rat! Pick a look you like and flip on the features people use most.",
				sec("Get started", "",
						new Info("Hey! Just start typing to search for anything. Click a row to change it, and right-click it to put it back the way it was. "
								+ "SB-Rat's screens and handy lists live under Tools."),
						new Setting.Choice("Theme", "The colors for SB-Rat's screens and HUD boxes. Click to try the next one, Shift+click to go back.",
								com.sbrat.core.Theme.names(), c -> c.look.theme, (c, v) -> {
									c.look.theme = v;
									com.sbrat.core.Theme.apply(v);
								}).withNotes(n -> com.sbrat.core.Theme.blurb()),
						new Setting.Choice("Font", "The font for all of Minecraft's text. Symbols a font doesn't have still use Minecraft's.",
								com.sbrat.core.Fonts.NAMES, c -> c.look.font, (c, v) -> c.look.font = v).withNotes(com.sbrat.core.Fonts::blurb)),
				sec("Quick switches", "",
						t("Custom scoreboard", "SB-Rat's movable scoreboard with K / M / B / T money.", c -> c.hud.scoreboard, (c, v) -> c.hud.scoreboard = v),
						t("Chat channel buttons", "All / Party / Guild / Co-op / Officer buttons when chat is open.", c -> c.chat.channelButtons, (c, v) -> c.chat.channelButtons = v),
						t("Scrollable tooltips", "Scroll over a tall tooltip to read the rest. Shift scrolls faster.", c -> c.items.scrollableTooltips, (c, v) -> c.items.scrollableTooltips = v),
						t("Auto tip", "Runs /tip all every 15 minutes, right after each booster wave.", c -> c.misc.autoTip, (c, v) -> c.misc.autoTip = v),
						t("Scam warnings", "Warns when a known scammer or ratter (on the SkyblockZ list) messages you, invites you or trades with you.", c -> c.misc.scamWarnings, (c, v) -> c.misc.scamWarnings = v))));

		out.add(cat("Prices", "$", "Know what things are worth: prices in tooltips, plus extra detail in the auction house and bazaar.",
				sec("Item tooltips", "Prices added to the tooltip of a SkyBlock item.",
						t("Bazaar prices", "What you'd pay to buy it instantly, and get for selling it instantly, on the bazaar.", c -> c.items.tooltipBazaar, (c, v) -> c.items.tooltipBazaar = v),
						t("Lowest BIN", "Cheapest Buy It Now on the auction house (Coflnet).", c -> c.items.tooltipLowestBin, (c, v) -> c.items.tooltipLowestBin = v),
						t("NPC sell price", "What an NPC pays for it.", c -> c.items.tooltipNpc, (c, v) -> c.items.tooltipNpc = v),
						t("Estimated item value", "Item price plus what's on it: enchants, Recombobulator, potato books, gemstones, master stars, scrolls. Hold Shift for the breakdown.",
								c -> c.items.estimatedValue, (c, v) -> c.items.estimatedValue = v),
						t("Missing enchants (Shift)", "Hold Shift over a weapon, tool or armor piece to see the enchants it could still get.",
								c -> c.items.missingEnchants, (c, v) -> c.items.missingEnchants = v),
						t("Craft cost (Shift)", "What a craftable item's ingredients cost and whether crafting beats buying. Tools › Crafting (O) has every recipe.", c -> c.items.craftCost, (c, v) -> c.items.craftCost = v),
						t("Stack total", "Also show the price for the whole stack.", c -> c.items.tooltipStackTotal, (c, v) -> c.items.tooltipStackTotal = v),
						t("SkyBlock ID", "Show the item's internal ID (handy for bug reports and custom rules).", c -> c.items.tooltipSkyblockId, (c, v) -> c.items.tooltipSkyblockId = v),
						t("\"Press Shift for more info\"", "A last line on tooltips that show more while you hold Shift (price details, value breakdown, missing enchants, when you got it, craft cost).",
								c -> c.items.shiftHint, (c, v) -> c.items.shiftHint = v),
						s("Price refresh", "How often bazaar and lowest BIN prices are downloaded.", 1, 30, 1, v -> v + " min",
								c -> c.items.priceRefreshMinutes, (c, v) -> c.items.priceRefreshMinutes = v)),
				sec("Auction house", "Shown in the auction house, or anywhere while holding Shift.",
						t("Compare to lowest BIN", "How a listing's price compares to the lowest BIN.", c -> c.items.ahComparison, (c, v) -> c.items.ahComparison = v),
						t("Auction details", "Median price, sales per day, 2nd-lowest BIN and resale profit after AH tax.", c -> c.items.auctionInfo, (c, v) -> c.items.auctionInfo = v)),
				sec("Bazaar", "Shown in bazaar menus, or anywhere while holding Shift.",
						t("Bazaar details", "Spread, order-flip profit after tax, weekly volume and order counts.", c -> c.items.bazaarInfo, (c, v) -> c.items.bazaarInfo = v),
						t("Bazaar sell hint", "On a bazaar product page: how many you carry and how much more a sell offer gets than selling now (after tax).", c -> c.items.bazaarSellHint, (c, v) -> c.items.bazaarSellHint = v),
						s("Bazaar tax", "Your bazaar tax (1.25% base, lower with the Bazaar Flipper account upgrade).", 0, 200, 5,
								v -> String.format(Locale.ROOT, "%.2f%%", v / 100.0),
								c -> (int) Math.round(c.misc.bazaarTaxPercent * 100), (c, v) -> c.misc.bazaarTaxPercent = v / 100.0)),
				sec("Shops & your orders", "",
						t("Coins per Bit / Copper / Mote", "In shops that cost Bits, Copper, Motes, Gems, North Stars… what each one is worth on that item.", c -> c.misc.currencyValue, (c, v) -> c.misc.currencyValue = v),
						t("Bazaar order & auction highlights", "Your orders: filled green, outbid or undercut red. Your auctions: sold green, expired red.", c -> c.misc.marketHighlights, (c, v) -> c.misc.marketHighlights = v)),
				sec("Reward chests", "",
						t("Chest profit", "Croesus, end-of-run and Kuudra chests: what each is worth after its cost (Kuudra keys counted at what they cost to make); the best Croesus chest outlined green.",
								c -> c.solvers.chestProfit, (c, v) -> c.solvers.chestProfit = v)),
				sec("Inventory value", "Totals over open chests, backpacks and sacks.",
						t("Chest / sack value", "What the items in an open chest, backpack, ender chest or sack are worth, with how many when there's more than one. Hover a line to light up those items' slots.", c -> c.items.chestValue, (c, v) -> c.items.chestValue = v),
						s("Top items listed", "How many of the most valuable items to list.", 0, 15, 1, Integer::toString,
								c -> c.items.chestValueTopItems, (c, v) -> c.items.chestValueTopItems = v))));

		out.add(cat("Items", "⚔", "Little helpers for your items: slot numbers, cooldowns, previews, the search bar, item lock and more.",
				sec("Slot text", "Small numbers in the corner of items.",
						t("Pet level", "Pet level on pet items.", c -> c.items.slotPetLevel, (c, v) -> c.items.slotPetLevel = v),
						t("Minion tier", "Tier on minion items.", c -> c.items.slotMinionTier, (c, v) -> c.items.slotMinionTier = v),
						t("Enchanted book level", "Level on single-enchant books.", c -> c.items.slotBookLevel, (c, v) -> c.items.slotBookLevel = v),
						t("Dungeon stars", "Star count on dungeon items.", c -> c.items.slotDungeonStars, (c, v) -> c.items.slotDungeonStars = v),
						t("Menu levels", "Skill, collection and slayer levels in SkyBlock menus.", c -> c.items.slotMenuLevels, (c, v) -> c.items.slotMenuLevels = v)),
				sec("Visuals", "",
						t("Rarity border", "Thin colored border showing item rarity.", c -> c.items.rarityBorder, (c, v) -> c.items.rarityBorder = v),
						t("Hide potion effects", "Don't show the list of active potion effects next to your inventory on SkyBlock.",
								c -> c.items.hideInventoryEffects, (c, v) -> c.items.hideInventoryEffects = v),
						t("Item customisation", "Show the names, looks, dyes, trims and glints you set in Tools › Customise items.", c -> c.items.customise, (c, v) -> c.items.customise = v),
						t("Ability cooldowns", "Track item and pickaxe ability cooldowns (hotbar overlay and Cooldowns HUD).", c -> c.items.abilityCooldowns, (c, v) -> c.items.abilityCooldowns = v)),
				sec("Tools", "",
						t("Etherwarp target", "While sneaking with an Etherwarp item: the block you'd land on, purple if you can, red if you can't.",
								c -> c.items.etherwarpHighlight, (c, v) -> c.items.etherwarpHighlight = v),
						col("Etherwarp color", "Where you'd land. Click for the next color, right-click to reset.", c -> c.look.etherwarp, (c, v) -> c.look.etherwarp = v),
						col("Etherwarp blocked color", "Where you can't land.", c -> c.look.etherwarpBlocked, (c, v) -> c.look.etherwarpBlocked = v),
						t("Teleport preview", "Holding a teleport item (Aspect of the End or Void, a Wither Impact blade…): a thin line to where you'd land, and that block shown see-through. Stops short of walls like the teleport does.",
								c -> c.items.teleportPreview, (c, v) -> c.items.teleportPreview = v),
						col("Teleport preview color", "Click for the next color, right-click to reset.", c -> c.look.teleport, (c, v) -> c.look.teleport = v),
						t("Teleport preview matches the item", "Use the held item's rarity color (gold for Legendary, pink for Mythic…) instead of the color above.",
								c -> c.look.teleportMatchItem, (c, v) -> c.look.teleportMatchItem = v),
						t("Item lock", "Hover an item and press L to lock it: it can't be dropped, and you can't click it into sell, salvage, auction, bazaar or shop menus. Press L again to unlock.",
								c -> c.items.itemLock, (c, v) -> c.items.itemLock = v),
						t("Placement preview", "On your island and in the Garden: where the Builder's Wand, Builder's Ruler or Infinidirt Wand will put blocks (red: what the ruler removes while sneaking).",
								c -> c.items.placementPreview, (c, v) -> c.items.placementPreview = v),
						col("Placement preview color", "Click for the next color, right-click to reset.", c -> c.look.placement, (c, v) -> c.look.placement = v)),
				sec("Inventory & menus", "",
						t("Scrollable tooltips", "Scroll over a tall tooltip to read the rest. The name stays on top; Shift scrolls faster.", c -> c.items.scrollableTooltips, (c, v) -> c.items.scrollableTooltips = v),
						t("Search & calculator bar", "A bar above every chest and inventory: type to dim items that don't match, or type maths (1.5m*64) to calculate; Enter copies the answer. Ctrl+F jumps to it.",
								c -> c.items.inventorySearch, (c, v) -> c.items.inventorySearch = v),
						t("Quick-nav tabs", "A row of tabs under every inventory: one click opens the SkyBlock Menu, Bazaar, Auction House, Storage, Pets…", c -> c.items.quickNav, (c, v) -> c.items.quickNav = v),
						open("Edit tabs", "Change, add, remove or reorder the tabs. You can also right-click a tab in any inventory.", "Edit",
								p -> new com.sbrat.feature.item.QuickNavEditScreen(p, 0)),
						new Setting.Choice("Tab position", "Where the tabs sit: below, above, or down the left or right side of the inventory.",
								com.sbrat.feature.item.QuickNav.PLACES, c -> c.items.quickNavPlacement, (c, v) -> c.items.quickNavPlacement = v),
						new Setting.Choice("Tab size", "How big the tab buttons are.", com.sbrat.feature.item.QuickNav.SIZES,
								c -> c.items.quickNavSize, (c, v) -> c.items.quickNavSize = v),
						t("Anvil helper", "With one item in the anvil, the items in your inventory it combines with light up. Two books that won't combine mark the result red.", c -> c.items.anvilHelper, (c, v) -> c.items.anvilHelper = v),
						t("Museum helper", "Look through your museum's pages once: items you haven't donated get a 'Not in your museum yet' line, and Tools › Museum donations lists the cheapest.", c -> c.items.museumTooltip, (c, v) -> c.items.museumTooltip = v),
						t("Museum price estimates", "On your museum's pages, hover an item (donated or not) to see what it costs to buy, its museum XP and coins per XP. Needs Museum helper on.", c -> c.items.museumPrices, (c, v) -> c.items.museumPrices = v),
						t("Shift-drag to move items", "Hold Shift, press the left mouse button on an item and keep holding it: every item you drag over moves too, between your inventory and the open chest, backpack or ender chest page. Skips locked items, and only works in storage so it never presses menu buttons.",
								c -> c.items.shiftDrag, (c, v) -> c.items.shiftDrag = v),
						t("Storage preview", "In /storage, hover a backpack or ender chest page to see what's in it. Every page you open is remembered for each profile, even after a restart (saved only on your computer).", c -> c.items.storagePreview, (c, v) -> c.items.storagePreview = v),
						t("Sign calculator", "Type maths on a sign (custom bazaar amount, auction price, bank…) and see the answer above it.", c -> c.items.signCalculator, (c, v) -> c.items.signCalculator = v))));

		Toggle filter = t("Spam filter", "Turns all the filters below on or off at once. Only works on Hypixel.", c -> c.chat.filterEnabled, (c, v) -> c.chat.filterEnabled = v);
		Toggle partyCmds = t("Party commands", "Let people in your party use ! commands in party chat (you need to be party leader).", c -> c.chat.partyCommands, (c, v) -> c.chat.partyCommands = v);
		out.add(cat("Chat", "✉", "Make chat easier to live with: channel buttons, colored tags, party commands, and filters for the spam.",
				sec("Channels", "",
						t("Channel buttons", "All / Party / Guild / Co-op / Officer buttons above the chat box. Click to switch.", c -> c.chat.channelButtons, (c, v) -> c.chat.channelButtons = v),
						t("Colored channel tags", "A colored bar in front of party, guild, co-op, officer and private messages.", c -> c.chat.channelTags, (c, v) -> c.chat.channelTags = v),
						t("Keep my channel after rejoining", "Every time you join Hypixel, SB-Rat checks you're back in the channel you last used (e.g. guild) and the buttons show the real one.",
								c -> c.chat.keepChannel, (c, v) -> c.chat.keepChannel = v),
						t("Chat peek (hold Z)", "Hold the peek key to see the whole chat without opening it. Rebind it in Controls.", c -> c.chat.chatPeek, (c, v) -> c.chat.chatPeek = v),
						t("Ctrl+click to copy", "Hold Ctrl and click a chat message to copy it.", c -> c.chat.copyOnClick, (c, v) -> c.chat.copyOnClick = v),
						t("Alt+click to party", "Hold Alt and click a chat message with a player's name in it (their chat, a party invite, a join...) to invite them to your party.",
								c -> c.chat.altClickParty, (c, v) -> c.chat.altClickParty = v),
						t("Stack repeated messages", "When the same message comes in twice in a row, the old one goes and the new one gets a gray (x2), (x3)... so spam takes one line.",
								c -> c.chat.stackMessages, (c, v) -> c.chat.stackMessages = v),
						t("Fit messages to chat width", "Hypixel's dashed separator lines are cut to your chat's width and centered lines lose spaces, so they don't wrap onto a second line when your chat is narrow.",
								c -> c.chat.fitToWidth, (c, v) -> c.chat.fitToWidth = v),
						s("Chat history", "How many messages you can scroll back through. Minecraft keeps 100.",
								com.sbrat.feature.chat.ChatStack.MIN_HISTORY, com.sbrat.feature.chat.ChatStack.MAX_HISTORY, 100, Integer::toString,
								c -> c.chat.chatHistory, (c, v) -> c.chat.chatHistory = v)),
				sec("Party panel", "",
						t("Party Panel", "P opens SB-Rat's party panel instead of Minecraft's Social Interactions while both are on P. Rebind either key in Controls to use both.",
								c -> c.chat.replaceSocialMenu, (c, v) -> c.chat.replaceSocialMenu = v)),
				master("Party commands", "Only from party chat, never your own messages.", partyCmds,
						t("!pt transfers the party", "!pt, !PT, !ptme, !transfer... from a party member: /party transfer to them.", c -> c.chat.partyCommandTransfer, (c, v) -> c.chat.partyCommandTransfer = v),
						t("!w warps the party", "!w, !W, !warp, !pw... from a party member: /party warp.", c -> c.chat.partyCommandWarp, (c, v) -> c.chat.partyCommandWarp = v)),
				master("Spam filter", "Hide common Hypixel spam.", filter,
						t("Lobby joins", "\"X joined the lobby!\" and similar.", c -> c.chat.hideLobbyJoins, (c, v) -> c.chat.hideLobbyJoins = v),
						t("Watchdog", "Watchdog and staff ban statistics.", c -> c.chat.hideWatchdog, (c, v) -> c.chat.hideWatchdog = v),
						t("Warping", "\"Warping...\", \"Sending to server...\" and friends.", c -> c.chat.hideWarping, (c, v) -> c.chat.hideWarping = v),
						t("Welcome", "\"Welcome to Hypixel SkyBlock!\" and update notes.", c -> c.chat.hideWelcome, (c, v) -> c.chat.hideWelcome = v),
						t("Profile info", "\"You are playing on profile: ...\" lines.", c -> c.chat.hideProfileInfo, (c, v) -> c.chat.hideProfileInfo = v),
						t("Ability cooldown", "\"This ability is on cooldown for Xs.\"", c -> c.chat.hideAbilityCooldown, (c, v) -> c.chat.hideAbilityCooldown = v),
						t("Blocks in the way", "\"There are blocks in the way!\" (AOTE / AOTV).", c -> c.chat.hideBlocksInWay, (c, v) -> c.chat.hideBlocksInWay = v),
						t("Ability damage", "\"Your Implosion hit 1 enemy for 188,887.4 damage.\" and every other ability, any numbers.", c -> c.chat.hideAbilityDamage, (c, v) -> c.chat.hideAbilityDamage = v),
						t("Kill combo", "Kill combo gained / expired.", c -> c.chat.hideKillCombo, (c, v) -> c.chat.hideKillCombo = v),
						t("Teleport pads", "Teleport pad warp messages.", c -> c.chat.hideTeleportPad, (c, v) -> c.chat.hideTeleportPad = v),
						t("Sky Mall", "Daily Sky Mall buff messages.", c -> c.chat.hideSkyMall, (c, v) -> c.chat.hideSkyMall = v),
						t("Sacks", "\"[Sacks] +123 items\" summaries.", c -> c.chat.hideSacks, (c, v) -> c.chat.hideSacks = v),
						t("Empty lines", "Blank chat lines.", c -> c.chat.hideEmptyLines, (c, v) -> c.chat.hideEmptyLines = v),
						t("Friend / guild join & leave", "\"Friend > X joined.\" and \"Guild > X left.\"", c -> c.chat.hideFriendGuildStatus, (c, v) -> c.chat.hideFriendGuildStatus = v),
						t("Autopet", "\"Autopet equipped your ...\"", c -> c.chat.hideAutopet, (c, v) -> c.chat.hideAutopet = v),
						t("Boss dialogue", "Every [BOSS] line (dungeon, slayer and Kuudra bosses). SB-Rat's alerts still work.", c -> c.chat.hideBossDialogue, (c, v) -> c.chat.hideBossDialogue = v),
						t("Fire sale reminders", "The repeating fire sale reminders.", c -> c.chat.hideFireSaleReminder, (c, v) -> c.chat.hideFireSaleReminder = v),
						t("Other players' deaths", "\"☠ Bob was killed by…\" for everyone but you.", c -> c.chat.hideOtherDeaths, (c, v) -> c.chat.hideOtherDeaths = v),
						t("Dungeon spam", "Only in dungeons: mob rare drops, Mort, buff pickups, \"has obtained Superboom TNT\", class ability and milestone lines, essence finds, searched chests.",
								c -> c.chat.hideDungeonSpam, (c, v) -> c.chat.hideDungeonSpam = v)),
				sec("Alerts & tweaks", "",
						t("Hide SkyBlock level", "Removes the [123] level prefix from player messages.", c -> c.chat.hideSkyblockLevel, (c, v) -> c.chat.hideSkyblockLevel = v),
						t("Rare drop title", "Big title for RARE / CRAZY RARE / RNGesus drops.", c -> c.chat.rareDropAlert, (c, v) -> c.chat.rareDropAlert = v),
						t("Rare drop sound", "Play a sound with the rare drop title.", c -> c.chat.rareDropSound, (c, v) -> c.chat.rareDropSound = v),
						t("Rare drop title in dungeons", "Off: no rare drop title or sound while you're in a dungeon.", c -> c.chat.rareDropInDungeons, (c, v) -> c.chat.rareDropInDungeons = v),
						t("Drop tooltips", "Hover the item's name in a RARE DROP! chat line to see the item: its real tooltip if it's in your inventory (the newest one), otherwise its name, rarity and prices.",
								c -> c.chat.dropTooltips, (c, v) -> c.chat.dropTooltips = v),
						t("Server restart warning", "Title when your server is about to restart.", c -> c.chat.serverRestartAlert, (c, v) -> c.chat.serverRestartAlert = v),
						t("Rat pet celebration", "Getting a Rat pet throws a party: rainbow title, fanfare, fireworks and confetti for 5 seconds. Only you see it. Try it with /sbr ratparty.",
								c -> c.chat.ratPetCelebration, (c, v) -> c.chat.ratPetCelebration = v)),
				sec("Your rules", "",
						l("Custom filters", "Hide any chat line that matches one of these (regex patterns, colors are ignored). One per line.",
								c -> c.chat.customFilters, (c, v) -> c.chat.customFilters = v, "^Some message$"),
						l("Chat rules", "Make SB-Rat react to chat. One per line: pattern => what to do. You can hide, sound, title: Text, replace: Text or title+sound: Text.",
								c -> c.chat.chatRules, (c, v) -> c.chat.chatRules = v, "^example$ => title: Hello"))));

		Toggle board = t("Custom scoreboard", "SB-Rat's own sidebar: movable, scalable, compact money.", c -> c.hud.scoreboard, (c, v) -> c.hud.scoreboard = v);
		out.add(cat("HUD", SettingsScreen.CRT_ICON, "The info boxes on your screen. Drag them around and resize them in the HUD layout editor.",
				sec("Layout", "",
						new Action("HUD layout", "Drag boxes to move them, scroll over a box to resize it.", "Edit",
								s -> Minecraft.getInstance().setScreenAndShow(new HudEditorScreen(s))),
						t("Box backgrounds", "Dark rounded background behind HUD boxes.", c -> c.hud.backgrounds, (c, v) -> c.hud.backgrounds = v),
						t("Compact tab list", "On SkyBlock, the tab list without blank rows, player heads, ping bars or the advert lines, in one tidy panel.",
								c -> c.hud.compactTab, (c, v) -> c.hud.compactTab = v)),
				master("Scoreboard", "", board,
						t("Hide vanilla scoreboard", "Hide Hypixel's sidebar while SB-Rat's is showing.", c -> c.hud.scoreboardHideVanilla, (c, v) -> c.hud.scoreboardHideVanilla = v),
						t("Compact money", "Purse, bank and bits as 12.3K / 4.56M / 1.2B / 3T.", c -> c.hud.scoreboardCompactNumbers, (c, v) -> c.hud.scoreboardCompactNumbers = v),
						t("Hide www.hypixel.net", "Hide the www.hypixel.net line at the bottom.", c -> c.hud.scoreboardHideFooter, (c, v) -> c.hud.scoreboardHideFooter = v),
						t("Collapse blank lines", "Never show two empty lines in a row.", c -> c.hud.scoreboardCollapseBlank, (c, v) -> c.hud.scoreboardCollapseBlank = v)),
				sec("Widgets", "Each box can be placed in the HUD layout editor.",
						t("Cooldowns", "Running item and pickaxe ability cooldowns.", c -> c.hud.cooldowns, (c, v) -> c.hud.cooldowns = v),
						t("Cooldown ready alert", "Subtitle and sound when a tracked ability is ready.", c -> c.hud.cooldownReadyAlert, (c, v) -> c.hud.cooldownReadyAlert = v),
						t("Commissions", "Your commissions with progress bars.", c -> c.hud.commissions, (c, v) -> c.hud.commissions = v),
						t("Skill tracker", "Last skill XP gain, progress and XP per hour.", c -> c.hud.skillTracker, (c, v) -> c.hud.skillTracker = v),
						t("Health / mana bars", "Proper health and mana bars instead of the numbers above your hotbar.", c -> c.hud.statBars, (c, v) -> c.hud.statBars = v),
						t("Hide action bar stats", "Hides the health / defense / mana text above your hotbar. Nice with the bars on.", c -> c.hud.hideActionBarStats, (c, v) -> c.hud.hideActionBarStats = v),
						t("Current pet", "Your active pet.", c -> c.hud.pet, (c, v) -> c.hud.pet = v),
						t("Pet details", "Under your pet, the extra lines Hypixel shows for it in the tab list: pet growth, XP and the like.", c -> c.hud.petDetails, (c, v) -> c.hud.petDetails = v),
						t("Calendar & events", "SkyBlock date/time and the next events.", c -> c.hud.events, (c, v) -> c.hud.events = v),
						t("Reminders", "Your /sbr remind reminders counting down. Hidden when you have none.", c -> c.hud.reminders, (c, v) -> c.hud.reminders = v),
						t("Mayor & minister", "Current mayor, perks and minister.", c -> c.hud.mayor, (c, v) -> c.hud.mayor = v),
						t("Fishing timer", "How long your bobber has been out.", c -> c.hud.fishingTimer, (c, v) -> c.hud.fishingTimer = v),
						t("Clock", "Real-world time.", c -> c.hud.clock, (c, v) -> c.hud.clock = v),
						t("24-hour clock", "Off: 12-hour with am/pm.", c -> c.hud.clock24h, (c, v) -> c.hud.clock24h = v),
						t("Yaw / pitch", "Camera angles (useful for farming).", c -> c.hud.yawPitch, (c, v) -> c.hud.yawPitch = v),
						t("Tab list widgets", "Pick sections of the tab list to keep on screen all the time.", c -> c.hud.tabWidgets, (c, v) -> c.hud.tabWidgets = v),
						t("Custom text box", "Your own lines of text.", c -> c.hud.customText, (c, v) -> c.hud.customText = v)),
				sec("Lists", "",
						l("Tab widgets to show", "Tab list section names: Commissions, Powders, Pet, Skills, Garden, Pests...",
								c -> c.hud.tabWidgetNames, (c, v) -> c.hud.tabWidgetNames = v, "Powders"),
						l("Custom text lines", "Lines for the custom text box. Use & for colors (&a green, &l bold).",
								c -> c.hud.customTextLines, (c, v) -> c.hud.customTextLines = v, "&bHello"))));

		Toggle commWaypoints = t("Commission area waypoints", "Every Dwarven Mines commission area in yellow; the ones your current commissions need in green.", c -> c.mining.commissionWaypoints, (c, v) -> c.mining.commissionWaypoints = v);
		out.add(cat("Mining", "⛏", "Commissions, powder, the Crystal Hollows and every mining solver, all in one place.",
				sec("Commissions", "",
						t("Commissions HUD", "Your commissions with progress bars and how many you finished this session.", c -> c.hud.commissions, (c, v) -> c.hud.commissions = v),
						t("Done alert", "Title and sound when a commission is done (go claim it).", c -> c.mining.commissionDoneAlert, (c, v) -> c.mining.commissionDoneAlert = v),
						t("Event ready alert", "A flashing \"EVENT READY\" in the middle of the screen when a Dwarven Mines event (Goblin Raid, Raffle, 2x Powder…) starts, or when you get a commission for the event that's running, with what it is and which commission it's for underneath.",
								c -> c.mining.eventReadyAlert, (c, v) -> c.mining.eventReadyAlert = v),
						t("Mining alerts", "Titles for a Glacite Mineshaft portal, a Suspicious Scrap, Golden and Diamond Goblins, and worm spawns.", c -> c.mining.miningAlerts, (c, v) -> c.mining.miningAlerts = v),
						t("Show as #/# instead of %", "\"157/350\" instead of \"45%\". SB-Rat learns each commission's amount the first time you open the Commissions menu; until then it shows %.",
								c -> c.mining.commissionAsCount, (c, v) -> c.mining.commissionAsCount = v)),
				sec("Waypoints", "Red: no commission there. Green: where your commissions are. Gold: the current event and where to claim.",
						commWaypoints,
						t("Emissaries", "Once a commission is done, the closest Emissary (where you claim it) gets a gold box.", c -> c.mining.emissaryWaypoints, (c, v) -> c.mining.emissaryWaypoints = v),
						t("Glacite gemstones", "Aquamarine, Onyx, Peridot and Citrine spots in the Glacite Tunnels.", c -> c.mining.gemstoneWaypoints, (c, v) -> c.mining.gemstoneWaypoints = v)),
				sec("Commission mobs", "",
						t("Titanium glow", "Titanium glows green while you have a titanium commission for the area you're in (\"Royal Mines Titanium\" in the Royal Mines, \"Titanium Miner\" anywhere in the Dwarven Mines).", c -> c.mining.titaniumGlow, (c, v) -> c.mining.titaniumGlow = v),
						t("Commission mobs glow", "The mobs your unfinished commissions ask for glow aqua (Goblins, Ice Walkers, Treasure Hoarders, Star Sentries…).",
								c -> c.mining.commissionMobGlow, (c, v) -> c.mining.commissionMobGlow = v),
						t("Goblin ESP", "Every goblin in the Dwarven Mines and Crystal Hollows is outlined through walls (Goblins, Weaklings, Knifethrowers, Fireslingers). Golden Goblins are gold and Diamond Goblins aqua.",
								c -> c.mining.goblinEsp, (c, v) -> c.mining.goblinEsp = v),
						col("Goblin color", "Click for the next color, right-click to reset.", c -> c.look.goblins, (c, v) -> c.look.goblins = v)),
				sec("Glacite Tunnels & Mineshafts", "",
						t("Fossil Excavator solver", "The chance of fossil under each covered tile (from what you've dug) and the best tile to dig next.", c -> c.mining.fossilSolver, (c, v) -> c.mining.fossilSolver = v),
						t("Mineshaft corpses glow", "In Glacite Mineshafts, corpses glow by type: Lapis blue, Umber orange, Tungsten gray, Vanguard aqua.", c -> c.mining.corpseGlow, (c, v) -> c.mining.corpseGlow = v),
						t("Mineshaft corpse waypoints", "Corpses you've seen get a waypoint with their type until you loot them, plus a chat line with a [Share] button that posts the spot in party chat.", c -> c.mining.corpseWaypoints, (c, v) -> c.mining.corpseWaypoints = v)),
				sec("Powder", "",
						t("Powder tracker", "Mithril, Gemstone and Glacite powder: how much you have, gained this session and per hour.",
								c -> c.mining.powderTracker, (c, v) -> c.mining.powderTracker = v)),
				sec("Crystal Hollows", "",
						t("Crystal Hollows mini-map", "Zones, you, the places you've found in this lobby and your waypoints. Found places also get a marker in the world.",
								c -> c.mining.crystalHollowsMap, (c, v) -> c.mining.crystalHollowsMap = v),
						t("Bedrock warning", "A title and sound when you get within 3 blocks of the bedrock border (the floor and outer walls), and the bedrock near you is outlined red. Warns again once you've moved away.",
								c -> c.mining.bedrockWarning, (c, v) -> c.mining.bedrockWarning = v),
						t("Treasure chest highlight", "Chests you dig up glow green with a line from your crosshair and how many seconds they have left (a dug chest is gone after a minute). Only yours, not other players'.",
								c -> c.mining.treasureChests, (c, v) -> c.mining.treasureChests = v),
						t("Treasure chest timer HUD", "A box with each of your dug chests' countdown and how far away it is.",
								c -> c.mining.treasureChestHud, (c, v) -> c.mining.treasureChestHud = v),
						t("Pickobulus preview", "While your Pickobulus is ready and you're holding a pickaxe or drill with it, the blocks it would mine (3 blocks around where you're looking) are shown in orange. Hidden while it's on cooldown.",
								c -> c.mining.pickobulusPreview, (c, v) -> c.mining.pickobulusPreview = v),
						t("Metal detector helper", "Mines of Divan: stand still a few times while the detector reads a distance; SB-Rat narrows it to the chest and marks it.", c -> c.mining.metalDetector, (c, v) -> c.mining.metalDetector = v),
						t("Wishing compass solver", "Use a Wishing Compass twice from spots 8+ blocks apart; SB-Rat marks where the trails cross.", c -> c.mining.wishingCompass, (c, v) -> c.mining.wishingCompass = v))));

		Toggle souls = t("Fairy soul finder", "Waypoints to every fairy soul you haven't found on the island you're on. Found ones tick off automatically.",
				c -> c.fairySouls.enabled, (c, v) -> c.fairySouls.enabled = v);
		out.add(cat("Islands", "❄", "Helpers for Jerry's Workshop, ender node ESP for The End and a fairy soul finder for whichever island you're on.",
				sec("Jerry's Workshop", "",
						t("Rare sea creature popup", "Big title and sound when a Reindrake, Yeti or Nutcracker appears.",
								c -> c.winter.seaCreatureAlert, (c, v) -> c.winter.seaCreatureAlert = v),
						t("Frozen treasure helper", "Boxes the exact ice block each item in the Glacial Cave is frozen in, with its name in its rarity color, so you know which ice to break.",
								c -> c.winter.frozenTreasure, (c, v) -> c.winter.frozenTreasure = v),
						t("White Gift finder", "Boxes hidden White Gifts in Jerry's Workshop that you haven't opened yet, with how many you've found (#/20). Gifts players place for each other are skipped. Every gift you find is remembered, and since they're in the same places each year, those spots show up again (from anywhere on the island) when the gifts come back.",
								c -> c.winter.giftFinder, (c, v) -> c.winter.giftFinder = v)),
				sec("The End", "",
						t("Ender node ESP", "Ender Nodes (the end stone and obsidian blocks giving off purple particles) get a box you can see through walls. It shows once SB-Rat has seen the node's particles for a second or two, and fades a few seconds after they stop.",
								c -> c.end.enderNodeEsp, (c, v) -> c.end.enderNodeEsp = v),
						col("Ender node color", "Click for the next color, right-click to reset.", c -> c.look.enderNodes, (c, v) -> c.look.enderNodes = v)),
				master("Fairy souls", "Needs Misc › Waypoints on.", souls,
						s("Labelled souls", "How many of the nearest souls get a name label; the rest are dots.", 0, 10, 1, Integer::toString,
								c -> c.fairySouls.labelled, (c, v) -> c.fairySouls.labelled = v),
						col("Soul color", "Click for the next color, right-click to reset.", c -> c.look.fairySouls, (c, v) -> c.look.fairySouls = v),
						new Action("Found count", "How many you've found on this island.", "Show",
								s -> com.sbrat.feature.misc.FairySouls.summary()),
						new Action("Mark all found here", "Hide every soul on this island (if you'd already found them before SB-Rat).", "Mark",
								s -> com.sbrat.feature.misc.FairySouls.markAll()),
						new Action("Reset this island", "Show every soul on this island again.", "Reset",
								s -> com.sbrat.feature.misc.FairySouls.reset()))));

		Toggle starred = t("Highlight starred mobs", "Outline starred (✯) mobs in dungeons.", c -> c.dungeons.starredMobs, (c, v) -> c.dungeons.starredMobs = v);
		out.add(cat("Dungeons", "☠", "Map, secret waypoints, door and starred mob highlights, blood alerts and the Livid finder. Puzzle helpers have their own page under Solvers.",
				sec("Map & doors", "",
						t("Dungeon mini-map", "Hypixel's dungeon map on your HUD, always visible. Move or resize it in the HUD layout editor.",
								c -> c.dungeons.dungeonMap, (c, v) -> c.dungeons.dungeonMap = v),
						t("Secret counts on the map", "Each room on the mini-map shows how many of its secrets are found, like 2/5, and turns green once they all are. Rooms are recognised as soon as they're loaded, so you see the counts before you walk in. Uses the same room data as secret waypoints.",
								c -> c.dungeons.mapSecretCounts, (c, v) -> c.dungeons.mapSecretCounts = v),
						t("Door highlights", "Wither doors in black, the blood door in red, green once your team has the key. A door's highlight goes away when it's opened.",
								c -> c.dungeons.doorHighlight, (c, v) -> c.dungeons.doorHighlight = v),
						col("Wither door color", "Click for the next color, right-click to reset.", c -> c.look.witherDoor, (c, v) -> c.look.witherDoor = v),
						col("Blood door color", "Click for the next color, right-click to reset.", c -> c.look.bloodDoor, (c, v) -> c.look.bloodDoor = v)),
				sec("F7 / M7 roles", "",
						t("Role helper", "In F7 and M7: what your class does now and next with the standard (ADG) roles, and a timer for the phase. Your party's calls come first.",
								c -> c.dungeons.roleHelper, (c, v) -> c.dungeons.roleHelper = v)),
				sec("Party classes", "",
						t("Duplicate class warning", "The party panel (P) shows each member's dungeon class and flags anyone sharing a class, plus which classes nobody has. You also get a chat warning when someone joins your Party Finder group on a class that's already taken. Classes come from Party Finder messages, the dungeon tab list, or the class selected on their profile.",
								c -> c.dungeons.dupeClassWarning, (c, v) -> c.dungeons.dupeClassWarning = v)),
				sec("Starred mobs", "", starred,
						t("Through walls", "Starred mob outlines show through walls (ESP). Off: only where you can see them.",
								c -> c.dungeons.starredMobsThroughWalls, (c, v) -> c.dungeons.starredMobsThroughWalls = v),
						col("Starred mob color", "Click for the next color, right-click to reset.", c -> c.look.starredMobs, (c, v) -> c.look.starredMobs = v)),
				sec("Secret waypoints", "SB-Rat recognises the room you're in from its blocks, then boxes its secrets. The room data comes from Skyblocker and is downloaded once (about 16 MB).",
						t("Secret waypoints", "Boxes each secret in the room you're in: chests, items, bats, wither essence and redstone keys. Each goes away once you've found it.",
								c -> c.dungeons.secretWaypoints, (c, v) -> c.dungeons.secretWaypoints = v),
						t("Route spots", "Also show where to superboom, stonk, etherwarp or walk in to reach a secret, until that secret is found.",
								c -> c.dungeons.secretRouteSpots, (c, v) -> c.dungeons.secretRouteSpots = v),
						new Action("This room", "Which room you're in and how many secrets are left.", "Show",
								s -> com.sbrat.feature.dungeon.SecretWaypoints.info())),
				sec("Alerts", "",
						t("Blood room alerts", "Title when the Watcher has spawned every blood mob, and when the blood room is done.",
								c -> c.dungeons.bloodAlerts, (c, v) -> c.dungeons.bloodAlerts = v),
						t("Blood done in party chat", "Also say \"Blood done\" in party chat when you're in a party.",
								c -> c.dungeons.bloodPartyMessage, (c, v) -> c.dungeons.bloodPartyMessage = v),
						t("Livid finder (F5 / M5)", "Says which Livid is real and outlines it.", c -> c.dungeons.lividFinder, (c, v) -> c.dungeons.lividFinder = v),
						t("Score estimate", "Your estimated score and rank during a run (time, rooms, secrets, puzzles, crypts, deaths, Mimic).", c -> c.dungeons.scoreHud, (c, v) -> c.dungeons.scoreHud = v),
						t("270 / 300 score alerts", "Titles when the run reaches S (270) and S+ (300).", c -> c.dungeons.scoreAlerts, (c, v) -> c.dungeons.scoreAlerts = v),
						t("Score in party chat", "Also say \"270 score\" and \"300 score\" in party chat when you're in a party.",
								c -> c.dungeons.scorePartyMessage, (c, v) -> c.dungeons.scorePartyMessage = v),
						t("Death counter", "After each death in a run: how many team deaths so far and roughly what they cost in score.", c -> c.dungeons.deathCounter, (c, v) -> c.dungeons.deathCounter = v)),
				sec("Salvaging", "",
						t("Salvage All button", "A sign in the top-middle slot of the Blacksmith's Salvage Items menu. Click it to move every dungeon mob drop from your inventory into the menu, enchants and reforges and all (never chest loot like Livid Dagger or Bonzo's Staff, non-dungeon gear, or starred, locked or bought items); it never presses salvage. Off by default: one press makes several clicks, which Hypixel's rules may count as a macro. Use at your own risk.",
								c -> c.dungeons.salvageAll, (c, v) -> c.dungeons.salvageAll = v))));

		out.add(cat("Solvers", "✦", "Stuck on a puzzle? These point out the answer. You still do all the clicking yourself.",
				sec("Experimentation table", "Remembers what the table shows you.",
						t("Chronomatron", "Remembers the color chain and highlights the next color to click.", c -> c.solvers.chronomatron, (c, v) -> c.solvers.chronomatron = v),
						t("Ultrasequencer", "Remembers where each number was, shows them again once hidden and highlights the next one.",
								c -> c.solvers.ultrasequencer, (c, v) -> c.solvers.ultrasequencer = v),
						t("Superpairs", "Shows every card you've flipped; known pairs in yellow, and the partner of the card that's up in green.",
								c -> c.solvers.superpairs, (c, v) -> c.solvers.superpairs = v)),
				sec("Dungeon puzzles", "",
						t("Three Weirdos", "Outlines the chest with the reward and turns the right NPC's line green.", c -> c.solvers.threeWeirdos, (c, v) -> c.solvers.threeWeirdos = v),
						t("Trivia (Quiz)", "The right answer in green, the wrong ones crossed out.", c -> c.solvers.trivia, (c, v) -> c.solvers.trivia = v),
						t("Blaze", "The next blaze to kill in green, the one after outlined, with a line between them.", c -> c.solvers.blaze, (c, v) -> c.solvers.blaze = v),
						t("Creeper Beams", "Lantern pairs whose beam goes through the creeper, each pair its own color.", c -> c.solvers.creeperBeams, (c, v) -> c.solvers.creeperBeams = v),
						t("Tic Tac Toe", "Highlights your best move.", c -> c.solvers.ticTacToe, (c, v) -> c.solvers.ticTacToe = v),
						t("Ice Fill", "The path over every ice square on all three floors.", c -> c.solvers.iceFill, (c, v) -> c.solvers.iceFill = v),
						t("Ice Path (silverfish)", "Where to hit the silverfish so it slides to the exit, as a line of stops.", c -> c.solvers.icePath, (c, v) -> c.solvers.icePath = v),
						t("Boulder", "The way through the boulders and the button to press next.", c -> c.solvers.boulder, (c, v) -> c.solvers.boulder = v),
						t("Teleport Maze", "Pads you've used turn red; once only one is left it's marked green with a line to it.", c -> c.solvers.teleportMaze, (c, v) -> c.solvers.teleportMaze = v),
						t("Water Board", "Each lever shows CLICK, WAIT or a countdown, with a line to the next one. Timings measured by the Skyblocker team.", c -> c.solvers.waterBoard, (c, v) -> c.solvers.waterBoard = v)),
				sec("Floor 7", "",
						t("Terminals", "Click in order, starts with, select color, correct panes, same color (clicks per pane) and melody.",
								c -> c.solvers.terminals, (c, v) -> c.solvers.terminals = v),
						t("Devices", "Simon Says (next buttons), Lights On (levers to flip), Arrow Align (clicks per frame) and Sharpshooter (the target to shoot in green, ones already hit in red).",
								c -> c.solvers.devices, (c, v) -> c.solvers.devices = v)),
				sec("Dwarven Mines", "",
						t("Puzzler", "Highlights the block his arrows lead to.", c -> c.solvers.puzzler, (c, v) -> c.solvers.puzzler = v),
						t("Fetchur", "Adds the item he wants to his riddle.", c -> c.solvers.fetchur, (c, v) -> c.solvers.fetchur = v)),
				sec("Fairy puzzle", "Tia the Fairy's 9f™ Network Relays (wear Fairy Armor).",
						t("Network Relay", "Right-click each yellow tile to hear it (a ? marks ones not heard yet). Once all four are heard they're numbered from lowest pitch to highest, with the next one to click in green. Bombs get a red box.",
								c -> c.solvers.networkRelay, (c, v) -> c.solvers.networkRelay = v)),
				sec("Other menus", "",
						t("Melody's Harp", "The button under the next note: green when it's time to click, yellow with how many rows the note still has to fall.",
								c -> c.solvers.harp, (c, v) -> c.solvers.harp = v),
						t("Spirit Leap menu", "Each teammate's head in the Spirit Leap / Infinileap menu shows their class letter in its color; dead teammates are tinted red.",
								c -> c.solvers.leapOverlay, (c, v) -> c.solvers.leapOverlay = v))));

		Toggle seaAlert = t("Rare sea creature alert", "Title and sound when you catch a rare sea creature.", c -> c.fishing.rareAlert, (c, v) -> c.fishing.rareAlert = v);
		out.add(cat("Skills", "✪", "Helpers for slayer, fishing, farming, foraging and hunting.",
				sec("Slayer", "",
						t("Slayer HUD", "Your quest and progress, kills, average and best kill time, bosses and XP per hour, XP to the next level.",
								c -> c.slayer.hud, (c, v) -> c.slayer.hud = v),
						t("Boss spawn alert", "Title, sound and a chat line when your boss spawns.", c -> c.slayer.spawnAlert, (c, v) -> c.slayer.spawnAlert = v),
						t("Carry mode", "For carries: party members' bosses get alerts and outlines too, and minibosses of any slayer show, not just yours. Off: only your own slayer.",
								c -> c.slayer.carryMode, (c, v) -> c.slayer.carryMode = v),
						t("Party boss spawn alert", "In carry mode: title, sound and a chat line when a party member's boss spawns near you, with their name.",
								c -> c.slayer.partySpawnAlert, (c, v) -> c.slayer.partySpawnAlert = v),
						t("Miniboss alert", "\"MINIBOSS SPAWNED\" title and a sound when a miniboss of your slayer spawns near you.", c -> c.slayer.minibossAlert, (c, v) -> c.slayer.minibossAlert = v),
						t("Outline my boss", "Your own boss (the one \"Spawned by\" you), through walls.", c -> c.slayer.highlightBoss, (c, v) -> c.slayer.highlightBoss = v),
						col("Boss outline color", "Click for the next color, right-click to reset.", c -> c.look.slayerBoss, (c, v) -> c.look.slayerBoss = v),
						t("Miniboss ESP", "Outline minibosses of the slayer you're doing, through walls.", c -> c.slayer.minibossEsp, (c, v) -> c.slayer.minibossEsp = v),
						col("Miniboss outline color", "Click for the next color, right-click to reset.", c -> c.look.slayerMiniboss, (c, v) -> c.look.slayerMiniboss = v),
						t("Kill time in chat", "\"Boss killed in 23.4s\" after each kill.", c -> c.slayer.killTime, (c, v) -> c.slayer.killTime = v),
						t("Boss mechanics", "Voidgloom beacons outlined, Inferno attunement, Bloodfiend twinclaws / mania / stake warnings.",
								c -> c.slayer.bossMechanics, (c, v) -> c.slayer.bossMechanics = v),
						t("Kills to next level", "Slayer menu tooltips: how many T1, T2, T3… kills until your next slayer level. Hold Shift for what it costs.",
								c -> c.slayer.killsToLevel, (c, v) -> c.slayer.killsToLevel = v)),
				master("Fishing", "", seaAlert,
						s("Alert from rarity", "The lowest sea creature rarity that gets the alert.", 0, 5, 1, v -> com.sbrat.feature.fishing.Fishing.RARITY[v],
								c -> c.fishing.alertRarity, (c, v) -> c.fishing.alertRarity = v),
						t("Rare creature glow", "Rare sea creatures near you glow in their rarity's color, and the fishing HUD lists each one with its health and distance.",
								c -> c.fishing.rareGlow, (c, v) -> c.fishing.rareGlow = v),
						t("Tell my party", "Says in party chat where a rare sea creature spawned (only while you're in a party).",
								c -> c.fishing.partyAnnounce, (c, v) -> c.fishing.partyAnnounce = v)),
				sec("Trophy fish", "Crimson Isle lava fishing. Counts are kept per profile; /sbr reset trophy starts over.",
						t("Trophy fish HUD", "On the Crimson Isle: every trophy fish you've caught by tier (bronze, silver, gold, diamond) and how many you've never caught.",
								c -> c.fishing.trophyHud, (c, v) -> c.fishing.trophyHud = v),
						t("Trophy fish alert", "Title and sound when you catch a trophy fish of the tier below or better.", c -> c.fishing.trophyAlert, (c, v) -> c.fishing.trophyAlert = v),
						s("Alert from tier", "The lowest trophy fish tier that gets the alert.", 0, 3, 1, v -> com.sbrat.feature.fishing.TrophyFish.TIERS[v],
								c -> c.fishing.trophyAlertTier, (c, v) -> c.fishing.trophyAlertTier = v)),
				sec("Fishing extras", "",
						t("\"You caught …\" message", "After you reel in an item: \"You caught 2× Raw Salmon\" (skipped when Hypixel already says what it was).",
								c -> c.fishing.catchMessages, (c, v) -> c.fishing.catchMessages = v),
						t("Hotspot circles", "Each fishing hotspot nearby gets a glowing circle on the water and its buff.", c -> c.fishing.hotspots, (c, v) -> c.fishing.hotspots = v),
						t("Double hook alert", "Title on a double hook.", c -> c.fishing.doubleHookAlert, (c, v) -> c.fishing.doubleHookAlert = v),
						t("Sea creature cap warning", "Title when the sea creatures alive near you reach the number below, so you know to kill some.",
								c -> c.fishing.capWarning, (c, v) -> c.fishing.capWarning = v),
						s("Cap warning at", "How many sea creatures alive near you set off the warning.", 5, 60, 1, v -> String.valueOf(v),
								c -> c.fishing.capWarnAt, (c, v) -> c.fishing.capWarnAt = v),
						t("Fishing tracker HUD", "Sea creatures caught and per hour, time and catches since each rare one, trophy fish by tier.",
								c -> c.fishing.trackerHud, (c, v) -> c.fishing.trackerHud = v),
						t("Bait change warning", "Title when your bait changes or runs out (Hypixel shows your bait in the last hotbar slot while you hold a rod).", c -> c.fishing.baitChangeWarning, (c, v) -> c.fishing.baitChangeWarning = v),
						t("No bait warning", "Title when you cast without any bait.", c -> c.fishing.noBaitWarning, (c, v) -> c.fishing.noBaitWarning = v),
						t("Bite alert", "Title and sound when a fish bites.", c -> c.hud.biteAlert, (c, v) -> c.hud.biteAlert = v),
						t("Fishing timer", "How long your bobber has been out (a HUD box, also under HUD).", c -> c.hud.fishingTimer, (c, v) -> c.hud.fishingTimer = v),
						t("Thunder sparks", "Crimson Isle: boxes the Thunder sparks so you don't lose them in the lava.", c -> c.fishing.thunderSparks, (c, v) -> c.fishing.thunderSparks = v)),
				sec("Farming", "In the Garden.",
						t("Farming HUD", "Blocks per second, crops per minute (from your tool's counter), pests and visitors.", c -> c.farming.hud, (c, v) -> c.farming.hud = v),
						t("Pest alert", "Title when pests spawn, with the plot.", c -> c.farming.pestAlert, (c, v) -> c.farming.pestAlert = v),
						t("Pest outlines", "Outlines pests with a line pointing to each.", c -> c.farming.pestHighlight, (c, v) -> c.farming.pestHighlight = v),
						t("Pest locator", "Left-click with a vacuum: SB-Rat follows its particle trail and marks where the nearest pest is, with a beam and a line.", c -> c.farming.pestLocator, (c, v) -> c.farming.pestLocator = v),
						col("Pest color", "Click for the next color, right-click to reset.", c -> c.look.pests, (c, v) -> c.look.pests = v),
						t("Visitor alert", "Title when a new visitor arrives.", c -> c.farming.visitorAlert, (c, v) -> c.farming.visitorAlert = v),
						t("Visitor cost", "On the Accept Offer button: what the request costs at the bazaar, coins per copper, what the reward items sell for and the profit.",
								c -> c.farming.visitorProfit, (c, v) -> c.farming.visitorProfit = v),
						t("Visitors HUD", "Every waiting visitor with what they want, its cost, copper and profit. A visitor's request shows once you've opened their menu.",
								c -> c.farming.visitorHud, (c, v) -> c.farming.visitorHud = v),
						t("Rare visitor reward alert", "Title when a visitor offers a rare reward like Dedication, Overgrown Grass or a Flowering Bouquet, so you don't refuse it by mistake.",
								c -> c.farming.visitorRareAlert, (c, v) -> c.farming.visitorRareAlert = v),
						t("Crop milestone numbers", "The milestone tier on each crop in the Crop Milestones menu (gold when maxed).", c -> c.farming.cropMilestoneNumbers, (c, v) -> c.farming.cropMilestoneNumbers = v),
						t("Jacob's contest reminder", "Chat 2 minutes before each contest (they run every hour, :15 to :35) with its crops, and a title if the crop you're holding a tool for is in it.", c -> c.farming.jacobReminder, (c, v) -> c.farming.jacobReminder = v),
						t("Jacob's contests HUD", "The next contests and their crops, your medal bracket during one, and when your crop is up next. Open a month in /calendar once to load the crops (kept for the whole SkyBlock year).",
								c -> c.farming.jacobHud, (c, v) -> c.farming.jacobHud = v)),
				sec("Hunting", "Moonglade Marsh, Torrhus Canyon and the Safari. Tools › Hunting guide shows what to hunt where.",
						t("Hunted creature glow", "Hideonleaf, Shellwise, Coralot, Hideonsun, Blue Jay, Hideonfloor and Bloodbat glow in their own color, through walls.", c -> c.hunting.glow, (c, v) -> c.hunting.glow = v),
						t("Sparkling critters", "Also glow Safari creatures tagged SPARKLING.", c -> c.hunting.sparkling, (c, v) -> c.hunting.sparkling = v),
						t("Line to the nearest", "A line from you to the closest huntable creature.", c -> c.hunting.guideLine, (c, v) -> c.hunting.guideLine = v),
						t("Hunting HUD", "Creatures near you with distance and shard price, and your lasso's reel timer. In the Mushroom Desert it shows your Trapper quest: rarity, area, your animal's distance and a timer.", c -> c.hunting.hud, (c, v) -> c.hunting.hud = v),
						t("Lasso reel alert", "Title and sound the moment you can reel.", c -> c.hunting.lassoAlert, (c, v) -> c.hunting.lassoAlert = v),
						t("Shard prices", "In the Hunting Box and Attribute Menu: what each shard you own is worth, how many shards the next level and the max level need (and their bazaar cost), or Maxed. The Hunting Box also gets a total value box.",
								c -> c.hunting.shardPrices, (c, v) -> c.hunting.shardPrices = v)),
				sec("Trapper", "Trevor's animal quests in the Mushroom Desert.",
						t("Trapper helper", "Mushroom Desert: press Y (Controls › SB-Rat) to accept Trevor's quest, then one green waypoint shows the area your animal is in (and moves onto the animal once it is in sight) until the quest ends.",
								c -> c.farming.trapper, (c, v) -> c.farming.trapper = v),
						t("Auto-accept trapper quest", "Accept Trevor's quest by itself as soon as he asks, so you don't need to press Y.",
								c -> c.farming.trapperAutoAccept, (c, v) -> c.farming.trapperAutoAccept = v),
						t("Auto-back to Trapper", "Once your animal is caught, warp back to Trevor by itself (/warp trapper) so you can take the next quest.",
								c -> c.farming.trapperAutoBack, (c, v) -> c.farming.trapperAutoBack = v),
						t("Trapper animal glow", "Your trapper animal glows through walls in its rarity's color.", c -> c.farming.trapperGlow, (c, v) -> c.farming.trapperGlow = v),
						t("Trapper tracer line", "A green line from your crosshair to your trapper animal, so you can follow it while it runs.",
								c -> c.farming.trapperTracer, (c, v) -> c.farming.trapperTracer = v),
						t("No trapper blindness", "On the Farming Islands, hide the dark blindness fog so you can still see your animal. Only the look changes.",
								c -> c.farming.trapperNoBlindness, (c, v) -> c.farming.trapperNoBlindness = v)),
				sec("Foraging", "",
						t("Foraging HUD", "Trees felled, trees per hour, the last tree and your last sweep.", c -> c.foraging.hud, (c, v) -> c.foraging.hud = v))));

		Toggle tip = t("Auto tip", "Runs /tip all on a timer while on Hypixel.", c -> c.misc.autoTip, (c, v) -> c.misc.autoTip = v);
		Toggle wp = t("Waypoints", "Show saved, chat and mining waypoints.", c -> c.misc.waypoints, (c, v) -> c.misc.waypoints = v);
		Toggle chatWp = t("Chat waypoints", "Coordinates posted in chat become waypoints you can manage under Tools › Waypoints.", c -> c.chat.coordsToWaypoint, (c, v) -> c.chat.coordsToWaypoint = v);
		Toggle zoom = t("Zoom", "Hold V (rebind in Controls › SB-Rat) to zoom in.", c -> c.misc.zoom, (c, v) -> c.misc.zoom = v);
		out.add(cat("Misc", "⚙", "Everything else: zoom, auto tip, waypoints, safety, commands and updates.",
				master("Zoom", "", zoom,
						s("Zoom level", "How far each zoom starts. Scroll while zoomed to go further or back.", 2, 10, 1, v -> v + "×",
								c -> c.misc.zoomLevel, (c, v) -> c.misc.zoomLevel = v),
						t("Scroll to adjust", "Scroll while zoomed to zoom further (up) or less (down), instead of changing your hotbar slot.",
								c -> c.misc.zoomScroll, (c, v) -> c.misc.zoomScroll = v),
						t("Smooth zoom", "Ease in and out instead of jumping.", c -> c.misc.zoomSmooth, (c, v) -> c.misc.zoomSmooth = v),
						t("Slower mouse while zoomed", "Turn slower the further you zoom, so aiming stays steady.",
								c -> c.misc.zoomSensitivity, (c, v) -> c.misc.zoomSensitivity = v),
						t("Press to toggle", "Press V once to zoom and again to stop, instead of holding it.",
								c -> c.misc.zoomToggle, (c, v) -> c.misc.zoomToggle = v)),
				master("Auto tip", "Every 15 minutes, the best rate (boosters come in 15-minute waves).", tip,
						t("Line up with booster waves", "Tip at :00 / :15 / :30 / :45 (+30s) so every new booster is caught.", c -> c.misc.autoTipAligned, (c, v) -> c.misc.autoTipAligned = v),
						t("Hide tip replies", "Hide Hypixel's reply to the automatic /tip all.", c -> c.misc.hideTipMessages, (c, v) -> c.misc.hideTipMessages = v)),
				master("Waypoints", "Manage them under Tools › Waypoints.", wp,
						t("Through walls", "Draw waypoints on top of everything.", c -> c.misc.waypointsThroughWalls, (c, v) -> c.misc.waypointsThroughWalls = v),
						s("Waypoint text size", "Labels stay the same readable size at any distance; 100% looks like a name tag a few blocks away.", 50, 200, 10, v -> v + "%",
								c -> c.misc.waypointTextScale, (c, v) -> c.misc.waypointTextScale = v),
						t("Beacon beam: your waypoints", "A beam going up from waypoints you made, so you can spot them from far away.",
								c -> c.misc.waypointBeacons, (c, v) -> c.misc.waypointBeacons = v),
						col("Beam color: your waypoints", "Click for the next color, right-click to reset.", c -> c.look.beaconSaved, (c, v) -> c.look.beaconSaved = v),
						t("Beacon beam: chat waypoints", "A beam going up from coordinates people posted in chat.",
								c -> c.misc.chatWaypointBeacons, (c, v) -> c.misc.chatWaypointBeacons = v),
						col("Beam color: chat waypoints", "Click for the next color, right-click to reset.", c -> c.look.beaconChat, (c, v) -> c.look.beaconChat = v)),
				master("Chat waypoints", "Coordinates people post in chat.", chatWp,
						t("From all chat", "Coordinates from public chat.", c -> c.chat.chatWaypointsFromAll, (c, v) -> c.chat.chatWaypointsFromAll = v),
						t("From party", "Coordinates from party chat.", c -> c.chat.chatWaypointsFromParty, (c, v) -> c.chat.chatWaypointsFromParty = v),
						t("From guild", "Coordinates from guild and officer chat.", c -> c.chat.chatWaypointsFromGuild, (c, v) -> c.chat.chatWaypointsFromGuild = v),
						t("From co-op", "Coordinates from co-op chat.", c -> c.chat.chatWaypointsFromCoop, (c, v) -> c.chat.chatWaypointsFromCoop = v),
						t("From private messages", "Coordinates someone /msg'd you.", c -> c.chat.chatWaypointsFromPrivate, (c, v) -> c.chat.chatWaypointsFromPrivate = v),
						l("Only if it mentions", "Only make a waypoint when the message contains one of these words (e.g. inquis, corpse). Empty = any message with coordinates.",
								c -> c.chat.chatWaypointKeywords, (c, v) -> c.chat.chatWaypointKeywords = v, "inquis"),
						s("Keep for", "How long a chat waypoint stays.", 30, 1800, 30, v -> v < 60 ? v + "s" : v % 60 == 0 ? v / 60 + " min" : v / 60 + "m " + v % 60 + "s",
								c -> c.chat.coordsWaypointSeconds, (c, v) -> c.chat.coordsWaypointSeconds = v),
						t("Remove when reached", "Delete it once you're standing at it.", c -> c.chat.chatWaypointsRemoveOnArrival, (c, v) -> c.chat.chatWaypointsRemoveOnArrival = v),
						t("Only on the island it was posted", "A Hub waypoint won't show on your island, and so on.", c -> c.chat.chatWaypointsSameIsland, (c, v) -> c.chat.chatWaypointsSameIsland = v)),
				master("Drop protection", "Q or throwing a valuable item does nothing unless you hold Alt.",
						t("Drop protection", "Stops accidental drops of valuable items (and Legendary+ items with no price). Hold Alt to drop on purpose.", c -> c.misc.dropProtection, (c, v) -> c.misc.dropProtection = v),
						s("Protect items worth at least", "The value (whole stack) at which an item is protected.", 1, 100, 1, v -> v + "M coins",
								c -> c.misc.dropProtectionMillions, (c, v) -> c.misc.dropProtectionMillions = v)),
				sec("Game window", "",
						t("Background mode", "Alt-tab out (or click another window) without the pause menu popping up, so the game keeps going behind your other windows. Esc still pauses.",
								c -> c.misc.backgroundMode, (c, v) -> c.misc.backgroundMode = v)),
				sec("Buffs", "",
						t("Booster Cookie warning", "Once per session, if your Booster Cookie isn't active or has under a day left.", c -> c.misc.cookieWarning, (c, v) -> c.misc.cookieWarning = v),
						t("Century Cakes", "On a private island: a green box around cakes you can eat for their buff, red (with the time left) while the 48-hour buff is still on.",
								c -> c.misc.centuryCakes, (c, v) -> c.misc.centuryCakes = v)),
				sec("Reminders", "Set one from chat: /sbr remind 10m Check the minions, /sbr remind at 18:30 Dark Auction, /sbr remind every 20m Drink a potion. /sbr remind list shows them.",
						t("Reminders", "A chat message when one of your reminders is due, with a button to snooze it 5 minutes. They're saved, so one that came due while the game was closed goes off when you're back.",
								c -> c.misc.reminders, (c, v) -> c.misc.reminders = v),
						t("Reminder title & sound", "Also a title on screen and a bell when a reminder goes off.", c -> c.misc.reminderAlert, (c, v) -> c.misc.reminderAlert = v)),
				sec("Servers", "",
						t("Recently visited server note", "Tells you when you land on a SkyBlock server you were on in the last hour (handy for mineshafts and hotspots). Not on private islands.", c -> c.misc.previousServers, (c, v) -> c.misc.previousServers = v)),
				sec("Chocolate Factory & Hoppity", "",
						t("Chocolate Factory helper", "Outlines the rabbit with the most chocolate per second for its cost (green if you can afford it) and stray rabbits to click.", c -> c.misc.chocolateFactory, (c, v) -> c.misc.chocolateFactory = v),
						t("Egglocator guess", "Right-click the Egglocator: SB-Rat follows its particle trail and marks where the egg is, with a beam and a line.", c -> c.misc.hoppityLocator, (c, v) -> c.misc.hoppityLocator = v)),
				sec("Crimson Isle & Kuudra", "",
						t("Kuudra waypoints", "Where each supply / fuel cell is, where to drop supplies, ballista build spots, safe spots and pearl throw spots (pearl spots only while fetching supplies, the nearest one labelled).", c -> c.crimson.kuudraWaypoints, (c, v) -> c.crimson.kuudraWaypoints = v),
						t("Kuudra HUD", "A box in Kuudra with the phase, supplies placed (3/6) and how long the phase has run.", c -> c.crimson.kuudraHud, (c, v) -> c.crimson.kuudraHud = v),
						t("Kuudra danger warning", "A DANGER title (in the floor's color) when the floor under you turns colored.", c -> c.crimson.kuudraDanger, (c, v) -> c.crimson.kuudraDanger = v),
						t("Miniboss timers", "A HUD on the Crimson Isle with how long ago Ashfang, Bladesoul, Barbarian Duke X, Mage Outlaw and Magma Boss went down.", c -> c.crimson.minibossTimers, (c, v) -> c.crimson.minibossTimers = v),
						t("Dojo: Discipline", "Glows the zombie whose name matches the sword you're holding (Wood, Iron, Gold, Diamond).", c -> c.crimson.disciplineDojo, (c, v) -> c.crimson.disciplineDojo = v),
						t("Dojo: other tests", "Force (timers, minus-point zombies red), Stamina (wall holes), Mastery (block countdowns), Swiftness (next block), Control (where to aim), Tenacity (where fireballs land).", c -> c.crimson.dojoHelpers, (c, v) -> c.crimson.dojoHelpers = v),
						t("Faction quests HUD", "Your daily Crimson Isle faction quests from the tab list, ticked off as you finish them.", c -> c.crimson.factionQuests, (c, v) -> c.crimson.factionQuests = v),
						t("Faction reputation HUD", "Your Mage or Barbarian rep from the tab list, your title, how much to the next one (and the Kuudra tier it unlocks) and rep gained this session.", c -> c.crimson.factionRep, (c, v) -> c.crimson.factionRep = v)),
				sec("The Rift", "",
						t("Enigma Soul finder", "Waypoints to Enigma Souls you haven't found; they tick off when Hypixel says you found one.", c -> c.rift.enigmaSouls, (c, v) -> c.rift.enigmaSouls = v),
						t("Effigy waypoints", "Stillgore Château effigies you still need to break.", c -> c.rift.effigies, (c, v) -> c.rift.effigies = v),
						t("Mirrorverse parkour", "Highlights the safe blocks in the Lava Maze, the Upside-Down Parkour and the Tubulator. Positions from Skyblocker.", c -> c.rift.mirrorverseParkour, (c, v) -> c.rift.mirrorverseParkour = v),
						t("Dance Room helper", "A HUD with the move to do now and the next ones, a countdown, and a restart when you fail. Move list from SkyHanni.", c -> c.rift.danceRoom, (c, v) -> c.rift.danceRoom = v),
						t("Crafting Room helper", "The mobs only show up in the mirror: each gets a box where it really is, with its name and health.", c -> c.rift.craftingRoom, (c, v) -> c.rift.craftingRoom = v)),
				sec("Diana (Mythological Ritual)", "",
						t("Burrow waypoints", "Griffin burrows near you (found from their particles) get a waypoint until you dig them.", c -> c.misc.burrowWaypoints, (c, v) -> c.misc.burrowWaypoints = v),
						t("Diana tracker", "Burrows dug, each mythological mob, coins, and mobs since your last Inquisitor.", c -> c.misc.dianaTracker, (c, v) -> c.misc.dianaTracker = v),
						t("Inquisitor alert", "Big title and sound when you dig out a Minos Inquisitor.", c -> c.misc.inquisitorAlert, (c, v) -> c.misc.inquisitorAlert = v),
						t("Share Inquisitor in party chat", "Posts your coordinates in party chat when you dig one out.", c -> c.misc.inquisitorShare, (c, v) -> c.misc.inquisitorShare = v)),
				sec("Carnival", "Chivalrous Carnival in the Hub.",
						t("Carnival helpers", "Zombie Shootout: zombies glow by points with a timer over each, and the lit lamp is boxed. Catch a Fish: the yellow fish glow.", c -> c.misc.carnivalHelpers, (c, v) -> c.misc.carnivalHelpers = v),
						t("Fruit Digging solver", "Works out the odds behind every clue and boxes the best square to dig, with the shovel mode to use and its bomb chance. Needs Carnival helpers on.",
								c -> c.misc.fruitDigging, (c, v) -> c.misc.fruitDigging = v)),
				sec("Quest helper", "",
						t("Quest HUD", "Your current SkyBlock objective (the \"Objective\" lines on the scoreboard) in a box you can move, with how far the NPC it sends you to is.",
								c -> c.misc.questHelper, (c, v) -> c.misc.questHelper = v),
						t("Quest NPC waypoint", "When the objective says to talk to, visit or bring something to an NPC, that NPC gets a waypoint and beam as soon as it's in range. Needs Quest HUD on.",
								c -> c.misc.questHelperWaypoint, (c, v) -> c.misc.questHelperWaypoint = v)),
				sec("Mobs & combat", "",
						s("ESP range", "How far away miniboss, goblin and ender node boxes and mob glows still show. Hypixel only sends mobs within about 48-64 blocks, so past that a higher number won't find more.",
								32, 160, 8, v -> v + " blocks", c -> c.misc.espRange, (c, v) -> c.misc.espRange = v),
						t("Highlight mobs by name", "Mobs whose name tag contains a name on the list glow (Zealots purple, Keepers red, Corleone gold…).", c -> c.misc.mobHighlights, (c, v) -> c.misc.mobHighlights = v),
						l("Mob names to highlight", "Any part of a mob's name tag, one per line.", c -> c.misc.mobHighlightNames, (c, v) -> c.misc.mobHighlightNames = v, "Zealot"),
						t("Hide damage numbers", "The floating damage numbers (✧12,345✧) over mobs.", c -> c.misc.hideDamageSplash, (c, v) -> c.misc.hideDamageSplash = v),
						t("Quiver warning", "Title when you're down to 50 or 10 arrows, or out.", c -> c.misc.quiverWarning, (c, v) -> c.misc.quiverWarning = v)),
				sec("Safety", "",
						t("Scam warnings", "Warns when a known scammer or ratter (on the SkyblockZ scammer list) chats, invites you, joins your party or sends a trade or friend request. Nobody else is flagged.", c -> c.misc.scamWarnings, (c, v) -> c.misc.scamWarnings = v),
						t("Block rat mods", "Every start, SB-Rat checks your mods for rats (mods that steal your Minecraft, Discord or browser logins). If one is found, Minecraft won't start until you delete it. Off: you're only warned. Takes effect next start.",
								c -> c.misc.blockRatMods, (c, v) -> c.misc.blockRatMods = v)),
				sec("Events", "",
						t("Event reminders", "A chat message and a sound a few minutes before a SkyBlock event starts (see Tools › Calendar).", c -> c.misc.eventReminders, (c, v) -> c.misc.eventReminders = v),
						t("More events in /calendar", "Inside Hypixel's calendar (it still looks the same): Dark Auction, Jacob's Farming Contest and the Cult of the Fallen Star fill empty slots in the full calendar, with how long until each and its start – end time. In a month's view, each day lists them with their SkyBlock times.",
								c -> c.misc.calendarExtras, (c, v) -> c.misc.calendarExtras = v),
						t("Fire sale notifications", "Chat message when a fire sale starts.", c -> c.misc.fireSaleNotify, (c, v) -> c.misc.fireSaleNotify = v)),
				sec("Updates", "",
						t("Check for updates", "Tell me when a newer SB-Rat release is on GitHub.", c -> c.misc.checkUpdates, (c, v) -> c.misc.checkUpdates = v),
						t("Install updates automatically", "Grabs new versions from GitHub, makes sure they're genuine (checksums, GitHub's build proof, at least 12 hours old) and installs them when you close Minecraft.",
								c -> c.misc.autoUpdate, (c, v) -> c.misc.autoUpdate = v),
						t("Update Fabric API and libraries", "Keeps Fabric API, Fabric Language Kotlin and Catharsis up to date for your Minecraft version (from Modrinth, checked, at least 12 hours old). They kick in next time you start the game.",
								c -> c.misc.autoUpdateLibraries, (c, v) -> c.misc.autoUpdateLibraries = v)),
				sec("Commands", "",
						t("/wiki command", "Adds /wiki <term> to search the SkyBlock wiki. Needs a restart.", c -> c.misc.wikiCommand, (c, v) -> c.misc.wikiCommand = v),
						t("/w for /warp", "On SkyBlock, /w hub warps you to the Hub (/w <place> = /warp <place>). /w <player> <message> still sends a private message.",
								c -> c.misc.warpShortcut, (c, v) -> c.misc.warpShortcut = v),
						t("/bz and /ahs autofill", "Start typing an item after /bz or /ahs and press Tab for matching names: /bz offers only bazaar items, /ahs only items listed on the auction house.",
								c -> c.misc.marketAutofill, (c, v) -> c.misc.marketAutofill = v),
						t("Search short names", "In Auction House and Bazaar searches (the search sign, /ahs and /bz), short names become the item: aotv = Aspect of the Void, hype = Hyperion, hpb = Hot Potato Book, gs = Giant's Sword, \"ench diamond\" = Enchanted Diamond… In the Bazaar a reforge name finds its reforge stone (Ancient = Precursor Gear, Fabled = Dragon Claw). The sign shows what it'll search for before you press Done.",
								c -> c.misc.searchAbbreviations, (c, v) -> c.misc.searchAbbreviations = v),
						l("Your search short names", "One per line: short = item name. Yours win over the built-in ones. Example: lc = Livid Dagger",
								c -> c.misc.searchAbbreviationsCustom, (c, v) -> c.misc.searchAbbreviationsCustom = v, "short = item name"),
						l("Command aliases", "One per line: alias = command (no slashes). Example: pt = party transfer",
								c -> c.misc.commandAliases, (c, v) -> c.misc.commandAliases = v, "alias = command"))));
		return List.copyOf(out);
	}

	// ---- tiny builders ----

	static Toggle t(String name, String desc, Function<SkyToolsConfig, Boolean> get, BiConsumer<SkyToolsConfig, Boolean> set) {
		return new Toggle(name, desc, get, set);
	}

	static Slider s(String name, String desc, int min, int max, int step, IntFunction<String> format,
					ToIntFunction<SkyToolsConfig> get, ObjIntConsumer<SkyToolsConfig> set) {
		return new Slider(name, desc, min, max, step, format, get, set);
	}

	static StringList l(String name, String desc, Function<SkyToolsConfig, List<String>> get,
						BiConsumer<SkyToolsConfig, List<String>> set, String placeholder) {
		return new StringList(name, desc, get, set, placeholder);
	}

	/** A row whose button opens one of SB-Rat's screens (Back returns here). */
	static Action open(String name, String desc, String button, Function<net.minecraft.client.gui.screens.Screen, net.minecraft.client.gui.screens.Screen> screen) {
		return new Action(name, desc, button, s -> Minecraft.getInstance().setScreenAndShow(screen.apply(s)));
	}

	/** A row whose button closes settings and prints something in chat. */
	static Action chat(String name, String desc, String button, Runnable run) {
		return new Action(name, desc, button, s -> {
			Minecraft.getInstance().setScreenAndShow(null);
			run.run();
		});
	}

	static Setting.Color col(String name, String desc, ToIntFunction<SkyToolsConfig> get, ObjIntConsumer<SkyToolsConfig> set) {
		return new Setting.Color(name, desc, get, set);
	}

	static Section sec(String title, String desc, Setting... settings) {
		return new Section(title, desc, List.of(settings));
	}

	/** A section whose first row is a master switch; the rest fade while it's off. */
	static Section master(String title, String desc, Toggle master, Setting... rest) {
		List<Setting> list = new ArrayList<>();
		list.add(master);
		for (Setting s : rest) {
			s.master = master;
			list.add(s);
		}
		return new Section(title, desc, List.copyOf(list));
	}

	static Category cat(String name, String icon, String blurb, Section... sections) {
		for (Section sec : sections) {
			for (Setting s : sec.settings()) {
				s.category = name;
				s.section = sec.title();
			}
		}
		return new Category(name, icon, blurb, List.of(sections));
	}
}
