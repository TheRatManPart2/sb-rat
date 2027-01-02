package com.sbrat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sbrat.SkyTools;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All user settings, stored as JSON in config/sbrat.json. Edit in-game with /sbrat. It also holds data you've
 * collected (museum, accessories, White Gifts…), so it's written safely: to a temporary file that then replaces
 * it, never half-written. Each start that reads it fine copies it to sbrat.json.bak; if it ever can't be read,
 * it's kept as sbrat.json.broken-… and the backup is used instead of starting from scratch.
 */
public final class SkyToolsConfig {
	/** One odd number (NaN) must not stop every setting from being saved, so those are allowed. */
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeSpecialFloatingPointValues().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sbrat.json");
	private static final Path BACKUP = FILE.resolveSibling("sbrat.json.bak");

	private static SkyToolsConfig instance = new SkyToolsConfig();
	/** Writes the settings file in the background, so saving never makes the game stutter. */
	private static final com.sbrat.util.LatestWriter WRITER = new com.sbrat.util.LatestWriter("SB-Rat settings", text -> {
		try {
			writeAtomically(FILE, text);
		} catch (IOException | RuntimeException e) {
			SkyTools.LOGGER.error("Could not save {}", FILE, e);
		}
	});
	private static final List<Runnable> reloadListeners = new ArrayList<>();

	public int configVersion = 5;
	public Chat chat = new Chat();
	public Items items = new Items();
	public Hud hud = new Hud();
	public Misc misc = new Misc();
	public Mining mining = new Mining();
	public Dungeons dungeons = new Dungeons();
	public Winter winter = new Winter();
	public End end = new End();
	public Solvers solvers = new Solvers();
	public Slayer slayer = new Slayer();
	public Rng rng = new Rng();
	public Fishing fishing = new Fishing();
	public Farming farming = new Farming();
	public Foraging foraging = new Foraging();
	public Hunting hunting = new Hunting();
	public Rift rift = new Rift();
	public Crimson crimson = new Crimson();
	public FairySouls fairySouls = new FairySouls();
	public Minions minions = new Minions();
	public Ready ready = new Ready();
	public Look look = new Look();
	public ProfileViewer profileViewer = new ProfileViewer();
	public Map<String, HudPos> hudPositions = new HashMap<>();
	/** Per-widget HUD scale (widget id -> 0.5..2.0). */
	public Map<String, Float> hudScales = new HashMap<>();
	/** Smart HUD presets: HudPlace name -> what's different there. */
	public Map<String, HudPreset> hudPresets = new HashMap<>();
	/** Island name (lower case) → waypoints. */
	public Map<String, List<Waypoint>> waypoints = new HashMap<>();

	public static final class Chat {
		public boolean filterEnabled = true;
		public boolean hideLobbyJoins = true;
		public boolean hideWatchdog = true;
		public boolean hideWarping = false;
		public boolean hideWelcome = true;
		public boolean hideProfileInfo = false;
		public boolean hideAbilityCooldown = true;
		public boolean hideBlocksInWay = true;
		public boolean hideAbilityDamage = true;
		public boolean hideKillCombo = false;
		public boolean hideTeleportPad = true;
		public boolean hideSkyMall = false;
		public boolean hideSacks = false;
		public boolean hideEmptyLines = false;
		public boolean hideFriendGuildStatus = false;
		public boolean hideAutopet = false;
		/** [BOSS] dialogue lines (dungeon bosses, slayer bosses, Kuudra…). SB-Rat's own alerts still work. */
		public boolean hideBossDialogue = false;
		/** Repeating fire sale reminders. */
		public boolean hideFireSaleReminder = false;
		/** Other players' death messages (yours still show). */
		public boolean hideOtherDeaths = false;
		/** In dungeons: mob rare drops, Mort, buff pickups, class ability and milestone lines, essence finds... */
		public boolean hideDungeonSpam = false;
		/** Extra regexes (matched against the plain message) to hide. */
		public List<String> customFilters = new ArrayList<>();
		/** "regex => action" rules, see ChatRules. */
		public List<String> chatRules = new ArrayList<>();

		public boolean hideSkyblockLevel = false;
		public boolean rareDropAlert = true;
		public boolean rareDropSound = true;
		/** Off: no rare drop title or sound while you're in a dungeon. */
		public boolean rareDropInDungeons = false;
		/** Hover the item's name in a RARE DROP! line for its tooltip. */
		public boolean dropTooltips = true;
		/** Hover the coins in a "You sold..." line for a summary of your sales. */
		public boolean sellSummary = true;
		public boolean serverRestartAlert = true;
		/** Getting a Rat pet throws a party: rainbow title, fanfare, fireworks and confetti. */
		public boolean ratPetCelebration = true;
		/** Coordinates posted in chat become waypoints (listed in Tools › Waypoints). */
		public boolean coordsToWaypoint = true;
		public int coordsWaypointSeconds = 180;
		/** Which chats chat waypoints may come from. */
		public boolean chatWaypointsFromAll = true;
		public boolean chatWaypointsFromParty = true;
		public boolean chatWaypointsFromGuild = true;
		public boolean chatWaypointsFromCoop = true;
		public boolean chatWaypointsFromPrivate = true;
		/** Only make a waypoint if the message mentions one of these words. Empty = any message with coords. */
		public List<String> chatWaypointKeywords = new ArrayList<>();
		/** Also read coordinates without x, y and z ("-123 70 45"). */
		public boolean chatWaypointPlainNumbers = true;
		/** [Keep] / [Waypoint] after chat messages with coordinates. */
		public boolean chatWaypointButtons = true;
		/** Party members can type !pt (party transfer to them) and !w (party warp) in party chat. */
		public boolean partyCommands = true;
		public boolean partyCommandTransfer = true;
		/** Who !pt works for. Everyone else in your party is ignored, unless partyTransferAnyone is on. */
		public List<String> partyTransferPlayers = new ArrayList<>();
		public boolean partyTransferAnyone = false;
		public boolean partyCommandWarp = true;
		/** Remove a chat waypoint once you're standing at it. */
		public boolean chatWaypointsRemoveOnArrival = true;
		/** Only show a chat waypoint on the island it was posted on. */
		public boolean chatWaypointsSameIsland = true;
		/** The same message twice in a row becomes one line with "(x2)", "(x3)"... */
		public boolean stackMessages = true;
		/** Cut separators and squeeze spaces in centered lines so Hypixel's messages don't wrap in a narrow chat. */
		public boolean fitToWidth = true;
		/** How many messages chat keeps to scroll back through (vanilla: 100). */
		public int chatHistory = 1000;
		/** Hold Ctrl and click a chat message to copy it. */
		public boolean copyOnClick = true;
		/** Hold Alt and click a chat message that names a player to invite them to your party. */
		public boolean altClickParty = true;
		/** All / Party / Guild / Co-op / Officer buttons above the chat box. */
		public boolean channelButtons = true;
		/** Colored tag in front of party, guild, co-op and officer messages. */
		public boolean channelTags = true;
		/** After joining Hypixel, put you back in the chat channel you last used (and show it right). */
		public boolean keepChannel = true;
		/** The channel you were last in (ALL, PARTY, GUILD, COOP, OFFICER). */
		public String lastChannel = "ALL";
		/** Hold the peek key (Z) to see the whole chat without opening it. */
		public boolean chatPeek = true;
		/** P opens only the party panel, never Minecraft's Social Interactions screen. */
		public boolean replaceSocialMenu = true;
	}

	public static final class Items {
		/** Buttons around every inventory that run commands, one line each (QuickNav.Tab). */
		public boolean quickNav = true;
		public List<String> quickNavTabs = new ArrayList<>(com.sbrat.feature.item.QuickNav.DEFAULTS);
		/** The side buttons without a spot of their own go on (Below / Above / Left / Right), and how big they are (Small / Normal / Large). */
		public String quickNavPlacement = "Below";
		public String quickNavSize = "Normal";
		/** What was in your Accessory Bag, by profile name (for the upgrade advisor and missing accessories). */
		public Map<String, AccessoryBag> accessoryBags = new HashMap<>();
		/** Craft flips: count bazaar items at what a sell offer gets instead of selling right away. */
		public boolean flipSellOffer = false;
		/** Price alerts: on/off, whether they also show a title, and the list. */
		public boolean priceAlerts = true;
		public boolean priceAlertTitle = true;
		public List<PriceAlert> priceAlertList = new ArrayList<>();
		/** Shift: what a craftable item's ingredients cost, and whether crafting beats buying. */
		public boolean craftCost = true;
		/** Anvil: light up inventory items that combine with the one in the anvil. */
		public boolean anvilHelper = true;
		/** Museum: "Not in your museum yet" tooltips and page highlights. */
		public boolean museumTooltip = true;
		/** Museum pages: hovering an item shows what it costs to buy, its museum XP and coins per XP. */
		public boolean museumPrices = true;
		/** Museum items / set ids seen as not donated (grey dye). */
		public List<String> museumMissing = new ArrayList<>();
		/** Item customisation (only you see it): on/off, and each customised item by its SkyBlock uuid. */
		public boolean customise = true;
		/** Builder's Wand / Ruler / Infinidirt Wand: show where blocks will go (island and Garden). */
		public boolean placementPreview = true;
		/** Number keys put on sets in the armor, equipment and loadout menus, one click per press. */
		public boolean wardrobeHotkeys = true;
		/** Number keys summon pets in the pets menu, one click per press. */
		public boolean petHotkeys = true;
		/** Item lock (L over an item): locked items can't be dropped, sold, salvaged or auctioned. */
		public boolean itemLock = true;
		public List<String> lockedItems = new ArrayList<>();
		/** Hold Shift and drag with the left button held: every item you pass over is shift-clicked. */
		public boolean shiftDrag = true;
		/** "Press Shift for more info" at the bottom of tooltips that have more with Shift. */
		public boolean shiftHint = true;
		/** Hide the potion effects list next to inventories (SkyBlock only). */
		public boolean hideInventoryEffects = true;
		/** AOTE / AOTV / Wither Impact: a line to where you'd teleport and that block, see-through. */
		public boolean teleportPreview = true;
		public java.util.Map<String, ItemLook> looks = new java.util.HashMap<>();
		/** On a bazaar product page: how much more a sell offer gets for what you carry. */
		public boolean bazaarSellHint = true;
		/** Hover a backpack / ender chest page in /storage to see what's in it. */
		public boolean storagePreview = true;
		/** Show the answer when you type maths on a sign. */
		public boolean signCalculator = true;
		public boolean tooltipBazaar = true;
		public boolean tooltipLowestBin = true;
		public boolean tooltipNpc = true;
		/** Pets: what George in the Hub pays for them. */
		public boolean tooltipGeorge = true;
		public boolean tooltipSkyblockId = false;
		public boolean tooltipStackTotal = true;
		public boolean ahComparison = true;
		public boolean chestValue = true;
		public int chestValueTopItems = 5;
		/** Trading with a player: what each side offers is worth, and how even it is. */
		public boolean tradeValue = true;
		public boolean slotPetLevel = true;
		public boolean slotMinionTier = true;
		public boolean slotBookLevel = true;
		public boolean slotDungeonStars = true;
		public boolean slotMenuLevels = true;
		/** Elizabeth's Community Shop: a clock on the upgrade in progress, a star on maxed ones. */
		public boolean upgradeMarkers = true;
		public boolean rarityBorder = false;
		public boolean abilityCooldowns = true;
		public boolean inventorySearch = true;
		public boolean scrollableTooltips = true;
		/** Auction house: median, volume and 2nd-lowest BIN (Coflnet) plus flip profit after tax. */
		public boolean auctionInfo = true;
		/** Bazaar menus: spread, margin, profit after tax, weekly volume. */
		public boolean bazaarInfo = true;
		/** "Est. value" in tooltips: item price + enchants, recomb, gems, stars... */
		public boolean estimatedValue = true;
		/** Hold Shift over an item to list the enchants it could still have. */
		public boolean missingEnchants = true;
		/** While sneaking with an etherwarp item: purple box on a valid target, red if you can't land. */
		public boolean etherwarpHighlight = true;
		public int priceRefreshMinutes = 5;
	}

	public static final class Hud {
		public boolean backgrounds = true;
		/** The HUD layout follows what you're doing (dungeons, farming, fishing...), see HudPresets. */
		public boolean smartPresets = true;
		/** SkyBlock: a compact tab list (no blank rows, heads, ping bars or adverts). */
		public boolean compactTab = true;
		public boolean statBars = false;
		public boolean hideActionBarStats = false;
		public boolean skillTracker = true;
		public boolean pet = true;
		/** Pet box also shows the pet's extra tab-list lines (pet growth, XP and the like). */
		public boolean petDetails = true;
		public boolean mayor = false;
		public boolean clock = false;
		public boolean clock24h = true;
		public boolean yawPitch = false;
		public boolean customText = false;
		/** Lines for the custom text box. Use & for colour codes. */
		public List<String> customTextLines = new ArrayList<>(List.of("&bSB-Rat &7custom text"));
		public boolean tabWidgets = false;
		public List<String> tabWidgetNames = new ArrayList<>(List.of("Commissions", "Powders"));
		public boolean fishingTimer = true;
		public boolean biteAlert = true;
		public boolean events = true;
		/** SB-Rat's own scoreboard (movable, compact money). */
		public boolean scoreboard = true;
		public boolean scoreboardHideVanilla = true;
		public boolean scoreboardCompactNumbers = true;
		public boolean scoreboardHideFooter = true;
		public boolean scoreboardCollapseBlank = true;
		public boolean commissions = true;
		public boolean cooldowns = true;
		/** Title + sound when a tracked ability is ready again. */
		public boolean cooldownReadyAlert = true;
		/** Your /sbr remind reminders counting down. */
		public boolean reminders = true;
	}

	public static final class Mining {
		/** Fossil Excavator: chance on each covered tile and the best one to dig. */
		public boolean fossilSolver = true;
		/** Titles for Mineshaft portals, Suspicious Scrap, Golden / Diamond Goblins and worms. */
		public boolean miningAlerts = true;
		/** Titanium (polished diorite) glows green while you have a titanium commission for the area you're in. */
		public boolean titaniumGlow = true;
		/** Mines of Divan: narrow the metal detector down to the treasure chest. */
		public boolean metalDetector = true;
		/** Crystal Hollows: where two Wishing Compass trails cross. */
		public boolean wishingCompass = true;
		/** Glacite Mineshaft corpses glow by type (Lapis blue, Umber orange, Tungsten gray, Vanguard aqua). */
		public boolean corpseGlow = true;
		/** Mineshaft corpses you've seen get a waypoint and a [Share] chat button until looted. */
		public boolean corpseWaypoints = true;
		/** Mobs your commissions ask for glow (Goblins, Ice Walkers, Treasure Hoarders…). */
		public boolean commissionMobGlow = true;
		/** Goblin ESP: outline every goblin in the Dwarven Mines and Crystal Hollows, through walls. */
		public boolean goblinEsp = true;
		/** HUD: Mithril / Gemstone / Glacite powder, gained and per hour. */
		public boolean powderTracker = true;
		/** Waypoints at the commission areas in the Dwarven Mines. */
		public boolean commissionWaypoints = true;
		public boolean emissaryWaypoints = true;
		/** Gemstone spots in the Glacite Tunnels. */
		public boolean gemstoneWaypoints = false;
		public boolean commissionDoneAlert = true;
		/** A flashing "EVENT READY" with what it is (and the commission it's for) when a mining event starts. */
		public boolean eventReadyAlert = true;
		/** Show commission progress as counts ("157/350") instead of percent ("45%"). */
		public boolean commissionAsCount = false;
		/** Commission name -> how many it needs, learned from Hypixel's Commissions menu. */
		public Map<String, Integer> commissionRequirements = new HashMap<>();
		/** Crystal Hollows mini-map HUD (zones, you, structures you've found, waypoints). */
		public boolean crystalHollowsMap = true;
		/** Crystal Hollows: a title when you get within 3 blocks of the bedrock border; nearby bedrock is outlined red. */
		public boolean bedrockWarning = true;
		/** Crystal Hollows: treasure chests you dig up glow green with a line to them and a countdown (gone after a minute). */
		public boolean treasureChests = true;
		/** HUD: how long your dug treasure chests have left. */
		public boolean treasureChestHud = true;
		/** While Pickobulus is ready and you hold a tool with it: the blocks it would mine where you're looking. */
		public boolean pickobulusPreview = true;
	}

	public static final class End {
		/** Ender node ESP: box Ender Nodes in The End through walls. */
		public boolean enderNodeEsp = true;
	}

	public static final class Winter {
		/** Big title + sound for a Reindrake, Yeti or Nutcracker. */
		public boolean seaCreatureAlert = true;
		/** Outline the items frozen in the Glacial Cave's ice. */
		public boolean frozenTreasure = true;
		/** Jerry's Workshop: box the 20 hidden White Gifts you haven't opened yet. */
		public boolean giftFinder = true;
		/** Where the White Gifts you've opened this SkyBlock year are ("x,y,z"). */
		public java.util.List<String> whiteGiftsFound = new java.util.ArrayList<>();
		/** The SkyBlock year those were found in: a new year brings every gift back. */
		public int whiteGiftsYear = 0;
		/**
		 * Where Hypixel said you found a hidden White Gift ("x,y,z"). They're in the same places every year, so
		 * these are kept across years and shown from anywhere on the island.
		 */
		public java.util.List<String> whiteGiftSpots = new java.util.ArrayList<>();
	}

	public static final class Minions {
		/** In a minion's menu: what it makes per hour and per day, and what the next tier adds. */
		public boolean menuProfit = true;
		/** Fuel + upgrades + beacon etc., as one speed bonus in percent, used for every minion. */
		public int speedBonus = 0;
		/** Minions on your island you've opened, by where they stand ("x,y,z") -> "COBBLESTONE:11". */
		public Map<String, String> placed = new HashMap<>();
	}

	/** "It's ready" alerts: Forge items and the Garden composter. */
	public static final class Ready {
		/** Tell you when a Forge item is done. */
		public boolean forge = true;
		/** Tell you when the composter is running low, and when it has stopped. */
		public boolean composter = true;
		/** "Running low" means less than this many minutes left. */
		public int composterMinutes = 60;
		/** Also a title and a sound (chat only in dungeons). */
		public boolean title = true;
		/** Profile name -> what's in its Forge slots. */
		public Map<String, List<ForgeItem>> forgeItems = new HashMap<>();
		/** Profile name -> its composter. */
		public Map<String, Composter> composters = new HashMap<>();
	}

	/** One item in the Forge. */
	public static final class ForgeItem {
		public int slot;
		public String item;
		/** When it's done (epoch ms). */
		public long doneMs;
		/** You've been told it's done. */
		public boolean told;

		public ForgeItem(int slot, String item, long doneMs) {
			this.slot = slot;
			this.item = item;
			this.doneMs = doneMs;
		}
	}

	/** What we know about a profile's composter. */
	public static final class Composter {
		/** Upgrade levels, or -1 until you've opened Composter Upgrades. */
		public int speed = -1, costReduction = -1;
		/** When it runs out (epoch ms), or 0 if we can't tell. */
		public long emptyMs;
		public boolean running;
		/** It has been running at least once. */
		public boolean used;
		/** "fuel" or "organic matter": what runs out first. */
		public String shortOf = "";
		public boolean toldLow, toldEmpty, hinted;
	}

	public static final class FairySouls {
		public boolean enabled = false;
		/** How many of the nearest unfound souls get a name label (the rest just a dot). */
		public int labelled = 3;
		/** Island (Hypixel mode, e.g. "hub") -> found souls as "x,y,z". */
		public Map<String, List<String>> found = new HashMap<>();
	}

	public static final class Dungeons {
		/** Outline the starred (✯) mobs in the dungeon room you're in. */
		public boolean starredMobs = true;
		/** Starred mob outlines show through walls (ESP). */
		public boolean starredMobsThroughWalls = true;
		/** Dungeon mini-map HUD (Hypixel's map, always visible). */
		public boolean dungeonMap = true;
		/** Secrets found / total on each room of the dungeon map (rooms are recognised from afar when loaded). */
		public boolean mapSecretCounts = true;
		/** Highlight wither (black) and blood (red) doors; green once you have the key; gone once opened. */
		public boolean doorHighlight = true;
		/** Title when the Watcher has spawned all blood mobs / the blood room is done. */
		public boolean bloodAlerts = true;
		/** F5/M5: outline the real Livid and say which one it is. */
		public boolean lividFinder = true;
		/** HUD: estimated score and rank during a run. */
		public boolean scoreHud = true;
		/** Titles at 270 (S) and 300 (S+) score. */
		public boolean scoreAlerts = true;
		/** Also say "270 score" / "300 score" / "Blood done" in party chat (only when you're in a party). */
		public boolean scorePartyMessage = false;
		public boolean bloodPartyMessage = false;
		/** Count team deaths in chat (each costs score). */
		public boolean deathCounter = true;
		/** Recognise each room and box its secrets (room data downloaded once from Skyblocker). */
		public boolean secretWaypoints = true;
		/** Also show the spots that lead to secrets (superbooms, stonks, entrances, levers…). */
		public boolean secretRouteSpots = true;
		/** F7 / M7: what your class does now and next (standard roles), with a phase timer. */
		public boolean roleHelper = true;
		/** HUD: time of each part of the run next to your best on that floor. */
		public boolean runTimers = true;
		/** A chat line at the end of a won run: your time against your best, and which parts were your fastest. */
		public boolean runSummary = true;
		/** HUD: time, score, secrets, deaths and chest profit in one box once the run is over. */
		public boolean runRecap = true;
		/** Floor -> part of the run (or "Total") -> your best time in milliseconds. */
		public Map<String, Map<String, Long>> bestTimes = new HashMap<>();
		/** F3 / M3: countdown to when to use the Fire Freeze Staff. */
		public boolean fireFreezeTimer = true;
		/** Tenths of a second between the Professor's line and using the staff. */
		public int fireFreezeDelay = 55;
		/** Party panel shows each member's class and flags two people on the same class; chat warning when a Party Finder join doubles one up. */
		public boolean dupeClassWarning = true;
		/** A sign in the Blacksmith's salvage menu that adds every common dungeon mob drop. Off: one press makes several clicks. */
		public boolean salvageAll = false;
	}

	/** Puzzle and minigame helpers. They only highlight and show answers; you still click everything yourself. */
	public static final class Solvers {
		public boolean chronomatron = true;
		public boolean ultrasequencer = true;
		public boolean superpairs = true;
		public boolean terminals = true;
		public boolean devices = true;
		public boolean threeWeirdos = true;
		public boolean trivia = true;
		public boolean blaze = true;
		public boolean creeperBeams = true;
		public boolean ticTacToe = true;
		public boolean iceFill = true;
		public boolean icePath = true;
		public boolean boulder = true;
		public boolean teleportMaze = true;
		public boolean waterBoard = true;
		public boolean chestProfit = true;
		/** How chest loot is priced: one of ChestPrices.WAYS. */
		public String chestSell = com.sbrat.feature.solver.ChestPrices.NOW;
		public boolean chestTax = true;
		public boolean chestEssence = true;
		/** How many of a chest's items to list. */
		public int chestItems = 6;
		/** Croesus's list of runs: outline the unopened ones, dim the finished ones. */
		public boolean croesusRuns = true;
		public boolean puzzler = true;
		public boolean fetchur = true;
		/** Tia the Fairy's 9f™ Network Relay: tiles numbered from lowest pitch to highest, bombs boxed. */
		public boolean networkRelay = true;
		/** Melody's Harp: the button to click when a note reaches it. */
		public boolean harp = true;
		/** Spirit Leap / Infinileap menu: class letter on each teammate's head, dead teammates in red. */
		public boolean leapOverlay = true;
	}

	public static final class Slayer {
		/** HUD with your quest, progress, kill times and XP per hour. */
		public boolean hud = true;
		/** Title and sound when your boss spawns. */
		public boolean spawnAlert = true;
		/** Title, sound and chat line when a party member's slayer boss spawns near you (carry mode only). */
		public boolean partySpawnAlert = true;
		/** Carrying: party members' bosses get alerts and outlines, and minibosses of any slayer count, not just yours. */
		public boolean carryMode = false;
		/** Title when a slayer miniboss spawns. */
		public boolean minibossAlert = true;
		/** Outline slayer minibosses through walls. */
		public boolean minibossEsp = true;
		/** Outline your own boss (through walls). */
		public boolean highlightBoss = true;
		/** "Boss killed in 23.4s" in chat. */
		public boolean killTime = true;
		/** Voidgloom beacons, heads, shield and lasers, Inferno attunement, Bloodfiend twinclaws/stake. */
		public boolean bossMechanics = true;
		/** Voidgloom: a line to your own boss's beacons. */
		public boolean beaconLine = true;
		/** Voidgloom: a line to each head. */
		public boolean headLine = true;
		/** Voidgloom: title and sound when your boss throws a beacon. */
		public boolean beaconAlert = true;
		/** Slayer menu tooltips: kills of each tier until your next slayer level. */
		public boolean killsToLevel = true;
		/** After a boss: what the quests until your next slayer level cost, in chat. */
		public boolean levelCost = true;
		/** "Apple/zombie" -> next level and the XP left until it (0: maxed). */
		public Map<String, int[]> levels = new HashMap<>();
	}

	/** RNG meters of the slayers and Catacombs floors. */
	public static final class Rng {
		/** Bosses or runs until the drop you picked is guaranteed, in the slayer and dungeon score boxes. */
		public boolean enabled = true;
		/** Also in chat after a dungeon run. */
		public boolean runMessage = true;
		/** "Apple/zombie", "Apple/F7" -> that meter. */
		public Map<String, RngMeterState> meters = new HashMap<>();
	}

	public static final class RngMeterState {
		/** The drop you picked, "" for none. */
		public String goal = "";
		/** What it needs to be guaranteed, 0 if unknown. */
		public double need;
		/** XP or score in the meter, -1 if unknown. */
		public double stored = -1;
		/** What the last boss or run added, 0 if unknown. */
		public double each;
	}

	public static final class Fishing {
		/** Title and sound for rare sea creatures. */
		public boolean rareAlert = true;
		/** Lowest rarity that gets the alert: 0 common .. 5 mythic. */
		public int alertRarity = 4;
		/** "Double hook!" title. */
		public boolean doubleHookAlert = true;
		/** Rings and buff labels on fishing hotspots. */
		public boolean hotspots = true;
		/** "You caught 2x Raw Salmon" after reeling in an item. */
		public boolean catchMessages = true;
		/** Hover a catch in chat (sea creature, trophy fish, treasure, item) for its tooltip. */
		public boolean catchTooltips = true;
		/** HUD with sea creatures caught, rare-creature timers and trophy fish this session. */
		public boolean trackerHud = true;
		/** Water and lava: "?" over your bobber when a fish is coming, "!" when it's time to reel in. */
		public boolean fishMarks = true;
		/** A soft note with the "?" and a high ding with the "!". */
		public boolean fishMarkSounds = true;
		/** Title when your inventory fills up while you're fishing. */
		public boolean fullAlert = true;
		/** Title when your bobber lands outside water and lava, or sticks to a mob. */
		public boolean badCastAlert = true;
		/** Title when nothing bites for {@link #noBiteSeconds}. */
		public boolean noBiteAlert = true;
		public int noBiteSeconds = 40;
		/** Title when something hits you or moves you while your bobber is out. */
		public boolean disturbedAlert = true;
		/** Title when your fishing bait changes or runs out. */
		public boolean baitChangeWarning = true;
		/** Title when you cast without bait. */
		public boolean noBaitWarning = false;
		/** Crimson Isle: box Thunder sparks so they're easy to find in the lava. */
		public boolean thunderSparks = true;
		/** Rare sea creatures (from the alert rarity up) glow in their rarity's color. */
		public boolean rareGlow = true;
		/** Tell party chat where a rare sea creature spawned (only while you're in a party). */
		public boolean partyAnnounce = false;
		/** Title when the sea creatures alive near you reach {@link #capWarnAt}. */
		public boolean capWarning = true;
		public int capWarnAt = 20;
		/** Crimson Isle HUD with every trophy fish you've caught, by tier. */
		public boolean trophyHud = true;
		/** Title for a trophy fish from {@link #trophyAlertTier} up (0 bronze .. 3 diamond). */
		public boolean trophyAlert = true;
		public int trophyAlertTier = 2;
		/** Trophy fish caught: profile -> fish -> {bronze, silver, gold, diamond}. */
		public Map<String, Map<String, int[]>> trophyCounts = new HashMap<>();
	}

	public static final class Farming {
		/** HUD: blocks per second, crops per minute, pests. */
		public boolean hud = true;
		/** Outline pests in the Garden. */
		public boolean pestHighlight = true;
		/** Title when pests spawn. */
		public boolean pestAlert = true;
		/** Where the vacuum's particle trail leads (left-click with a vacuum). */
		public boolean pestLocator = true;
		/** Cost of a visitor's request and what you get, on the Accept button. */
		public boolean visitorProfit = true;
		/** Crop milestone tier as a number in the Crop Milestones menu. */
		public boolean cropMilestoneNumbers = true;
		/** Title when a new visitor arrives. */
		public boolean visitorAlert = true;
		/** Chat 2 minutes before each Jacob's contest (only in the Garden). */
		public boolean jacobReminder = true;
		/** HUD: every waiting visitor with what they want, its cost, copper and profit. */
		public boolean visitorHud = true;
		/** Title when a visitor offers a rare reward (Dedication, Overgrown Grass, Flowering Bouquet...). */
		public boolean visitorRareAlert = true;
		/** HUD: the next Jacob's contests with their crops (read from /calendar), your bracket and your crop's next contest. */
		public boolean jacobHud = true;
		/** Trevor the Trapper: accept key and a waypoint to your animal's area. */
		public boolean trapper = true;
		/** Trevor the Trapper: your animal glows in its rarity's color. */
		public boolean trapperGlow = true;
		/** Trevor the Trapper: accept his quest by itself, no key press needed. */
		public boolean trapperAutoAccept = false;
		/** Trevor the Trapper: /warp trapper by itself once your animal is caught. */
		public boolean trapperAutoBack = false;
		/** Trevor the Trapper: a line from your crosshair to your animal. */
		public boolean trapperTracer = true;
		/** Farming Islands: hide the blindness fog (the effect itself stays). */
		public boolean trapperNoBlindness = true;
	}

	public static final class Crimson {
		/** Kuudra: supply / fuel spots, supply drop-off spots, ballista build spots, safe spots and pearl spots. */
		public boolean kuudraWaypoints = true;
		/** Kuudra: DANGER title when the floor under you turns colored. */
		public boolean kuudraDanger = true;
		/** HUD: how long ago each Crimson Isle miniboss went down. */
		public boolean minibossTimers = true;
		/** Dojo Discipline: glow the zombie that matches the sword you're holding. */
		public boolean disciplineDojo = true;
		/** Dojo: helpers for Force, Stamina, Mastery, Swiftness, Control and Tenacity. */
		public boolean dojoHelpers = true;
		/** HUD: your daily faction quests. */
		public boolean factionQuests = true;
		/** HUD: your faction reputation, title and progress to the next one. */
		public boolean factionRep = true;
		/** HUD in Kuudra: phase, supplies placed, phase time. */
		public boolean kuudraHud = true;
	}

	public static final class Rift {
		/** Waypoints to Enigma Souls you haven't found (off by default, like fairy souls). */
		public boolean enigmaSouls = false;
		public List<String> foundEnigma = new ArrayList<>();
		/** Stillgore Château effigies you still need to break. */
		public boolean effigies = true;
		/** Mirrorverse: safe blocks of the Lava Maze, Upside-Down Parkour and Tubulator. */
		public boolean mirrorverseParkour = true;
		/** Mirrorverse Dance Room: the move to do now and the next ones. */
		public boolean danceRoom = true;
		/** Mirrorverse Crafting Room: a box where each mirrored mob really is. */
		public boolean craftingRoom = true;
	}

	public static final class Hunting {
		/** Huntable creatures glow in their own color (through walls). */
		public boolean glow = true;
		/** Glow sparkling critters in the Safari too. */
		public boolean sparkling = true;
		/** A line to the nearest huntable creature. */
		public boolean guideLine = true;
		/** HUD: creatures nearby, distance, shard price, lasso. */
		public boolean hud = true;
		/** Title and sound when it's time to reel the lasso. */
		public boolean lassoAlert = true;
		/** Hunting Box / Attribute Menu: shard worth, shards (and cost) to next level and to max, or Maxed; Hunting Box total in the value box. */
		public boolean shardPrices = true;
	}

	public static final class Foraging {
		/** HUD: trees felled, trees per hour, last sweep. */
		public boolean hud = true;
		/** Moonglade Beacon: clicks for color, speed and pitch in the Tune Frequency menu. */
		public boolean beaconTuner = true;
		/** Forest Temple: how often to turn each terracotta block. */
		public boolean forestTemple = true;
		/** Desert Temple: the order of the color buttons, and where the statues have to look. */
		public boolean desertTemple = true;
	}

	public static final class Misc {
		public boolean autoTip = false;
		/** Tip on the quarter hour (:00 :15 :30 :45) so you catch each booster wave. */
		public boolean autoTipAligned = true;
		public boolean hideTipMessages = true;
		/** "alias = command" pairs, without the leading slash. */
		public List<String> commandAliases = new ArrayList<>(List.of(
				"f1 = joininstance catacombs_floor_one", "f2 = joininstance catacombs_floor_two",
				"f3 = joininstance catacombs_floor_three", "f4 = joininstance catacombs_floor_four",
				"f5 = joininstance catacombs_floor_five", "f6 = joininstance catacombs_floor_six",
				"f7 = joininstance catacombs_floor_seven",
				"m1 = joininstance master_catacombs_floor_one", "m2 = joininstance master_catacombs_floor_two",
				"m3 = joininstance master_catacombs_floor_three", "m4 = joininstance master_catacombs_floor_four",
				"m5 = joininstance master_catacombs_floor_five", "m6 = joininstance master_catacombs_floor_six",
				"m7 = joininstance master_catacombs_floor_seven",
				"t1 = joininstance kuudra_normal", "t2 = joininstance kuudra_hot", "t3 = joininstance kuudra_burning",
				"t4 = joininstance kuudra_fiery", "t5 = joininstance kuudra_infernal"));
		public boolean fireSaleNotify = true;
		/** Quest helper: your current objective (from the sidebar) in a HUD box. */
		public boolean questHelper = true;
		/** Quest helper: a waypoint on the NPC the objective sends you to, once it's loaded nearby. */
		public boolean questHelperWaypoint = true;
		/** Offer a quest guide in chat when you talk to the NPC who starts it. */
		public boolean questGuideOffers = true;
		/** The quest guide you're following ("" for none) and the step you're on (from 0). */
		public String questGuide = "";
		public int questStep = 0;
		/** Guides you've finished, so they aren't offered again. */
		public List<String> questGuidesDone = new ArrayList<>();
		public boolean waypoints = true;
		public boolean waypointsThroughWalls = true;
		/** A beacon beam over your own waypoints, and over waypoints from chat. */
		public boolean waypointBeacons = true;
		public boolean chatWaypointBeacons = true;
		/** Waypoint label size in percent (50-200). Labels also shrink as you get close. */
		public int waypointTextScale = 100;
		/** Saved waypoints further away than this many blocks aren't drawn. 0 = always drawn. */
		public int waypointMaxDistance = 0;
		/** How far out (blocks) ESP boxes and mob glows look for mobs: miniboss, goblin, mob highlights, far ender nodes. */
		public int espRange = 96;

		/** {@link #espRange} kept to the slider's 32-160, in case the file was edited by hand. */
		public int espRange() {
			return Math.max(32, Math.min(160, espRange));
		}
		public boolean wikiCommand = true;
		/** On SkyBlock, /w hub = /warp hub (a /w with a player and a message still whispers). */
		public boolean warpShortcut = true;
		public double bazaarTaxPercent = 1.25;
		/** Warn when a known scammer or ratter (SkyblockZ scammer list) chats with or invites you. */
		public boolean scamWarnings = true;
		/** Stop Minecraft from starting when a mod looks like a rat (account stealer). Warnings show either way. */
		public boolean blockRatMods = true;
		/** "Play it safe" is on, and which settings it turned off (see SafePlay). */
		public boolean playItSafe = false;
		public List<String> playItSafeTurnedOff = new ArrayList<>();
		/** The newest settings "Play it safe" knew about when it was last turned on (see SafePlay). */
		public int playItSafeVersion = 0;
		/** Item-name suggestions (Tab) for /bz and /ahs. */
		public boolean marketAutofill = true;
		/** Short names in Auction House / Bazaar searches ("aotv" -> "Aspect of the Void"), on the search sign and in /ahs and /bz. */
		public boolean searchAbbreviations = true;
		/** Your own search short names, "short = item name" per line. */
		public List<String> searchAbbreviationsCustom = new ArrayList<>();
		/** Tell you in chat when a newer SB-Rat release is on GitHub. */
		public boolean checkUpdates = true;
		/** Download, verify and install new releases automatically (applied when the game closes). */
		public boolean autoUpdate = true;
		/** Keep Fabric API and the bundled libraries (Kotlin, Catharsis) up to date from Modrinth, for this Minecraft version. */
		public boolean autoUpdateLibraries = true;
		/** The version that ran last time, to say "Updated to X" once after an update. */
		public String lastVersion = "";
		/** Background mode: alt-tabbing out of Minecraft doesn't open the pause menu. */
		public boolean backgroundMode = false;
		/** Zoom on V: level it starts at, scroll to adjust, smooth, slower mouse, or press to toggle. */
		public boolean zoom = true;
		public int zoomLevel = 4;
		public boolean zoomScroll = true;
		public boolean zoomSmooth = true;
		public boolean zoomSensitivity = true;
		public boolean zoomToggle = false;
		/** Glow mobs by the name over their head (list below). */
		public boolean mobHighlights = true;
		public List<String> mobHighlightNames = new ArrayList<>(com.sbrat.feature.combat.MobHighlights.DEFAULTS);
		/** "You were on this server 12 minutes ago" when you land on a recent server. */
		public boolean previousServers = true;
		/** Chocolate Factory: best rabbit to upgrade and stray rabbits to click. */
		public boolean chocolateFactory = true;
		/** Diana: waypoints on Griffin burrows found from their particles. */
		public boolean burrowWaypoints = true;
		/** Hoppity's Hunt: where the Egglocator's particle trail leads. */
		public boolean hoppityLocator = true;
		/** Warn when your Booster Cookie isn't active or has under a day left. */
		public boolean cookieWarning = true;
		/** Chivalrous Carnival: Zombie Shootout and Catch a Fish helpers. */
		public boolean carnivalHelpers = true;
		/** Carnival Fruit Digging: best square to dig and shovel mode, from every clue so far. */
		public boolean fruitDigging = true;
		/** Diana tracker HUD (burrows, mobs, since Inquisitor). */
		public boolean dianaTracker = true;
		/** HUD: items, coins and coins per hour from slayer, fishing, Diana and pests. */
		public boolean profitTracker = true;
		/** How many of the most valuable items the profit box lists. */
		public int profitItems = 5;
		/** Big title when you dig out a Minos Inquisitor. */
		public boolean inquisitorAlert = true;
		/** Post your coordinates in party chat when you dig out an Inquisitor (off unless you turn it on). */
		public boolean inquisitorShare = false;
		/** Q / throwing an item worth at least this many million coins (or a Legendary+ with no price) needs Alt. */
		public boolean dropProtection = true;
		public int dropProtectionMillions = 1;
		/** Hide the floating damage numbers. */
		public boolean hideDamageSplash = false;
		/** Hide the explosion clouds of a Hyperion (any wither blade), yours and other players'. */
		public boolean hideHyperionParticles = false;
		/** Title when your quiver is low or empty. */
		public boolean quiverWarning = true;
		/** Coins per Bit / Copper / Mote… in shop tooltips. */
		public boolean currencyValue = true;
		/** Bazaar orders: filled green, outbid red. Your auctions: sold green, expired red. */
		public boolean marketHighlights = true;
		/** 0.8.0: the settings key was set to R once (only if it was still unbound). */
		public boolean settingsKeyDefaulted = false;
		/** Remind you a few minutes before a SkyBlock event starts. */
		public boolean eventReminders = true;
		public int eventReminderMinutes = 5;
		/** Also a title on screen. */
		public boolean eventReminderTitle = false;
		/** Event name -> whether to remind you; ones that aren't in here follow CalendarEvents.remindsAtFirst. */
		public Map<String, Boolean> eventReminderPicks = new HashMap<>();
		/** Inside Hypixel's /calendar: the hourly and recurring events it leaves out (Dark Auction, Jacob's, Star Cult). */
		public boolean calendarExtras = true;
		/** Century Cakes on a private island: green when you can eat it for its buff, red while the buff is on. */
		public boolean centuryCakes = true;
		/** Stat ("defense") -> when that cake's buff ends (epoch ms). */
		public Map<String, Long> cakeBuffs = new HashMap<>();
		/** Your own reminders (/sbr remind): a chat message when one is due. */
		public boolean reminders = true;
		/** Also a title and a bell sound when a reminder goes off. */
		public boolean reminderAlert = true;
		/** Reminders you've set, soonest first. */
		public List<Reminder> reminderList = new ArrayList<>();
	}

	/** One profile's Accessory Bag: how many pages it has, and what was on the ones you opened (Accessories.Owned lines). */
	public static final class AccessoryBag {
		public int count;
		public java.util.TreeMap<Integer, List<String>> pages = new java.util.TreeMap<>();
	}

	/** Tell me when an item's price goes below or above {@code price}. */
	public static final class PriceAlert {
		/** The item's price ID (SkyblockItems.priceId). */
		public String id;
		public String name;
		public boolean above;
		public double price;
		/** It went off, and waits for the price to come back before it can again. */
		public boolean reached;

		public PriceAlert(String id, String name, boolean above, double price) {
			this.id = id;
			this.name = name;
			this.above = above;
			this.price = price;
		}
	}

	/** One /sbr remind reminder. */
	public static final class Reminder {
		public String text;
		/** When it goes off next (epoch ms). */
		public long atMs;
		/** 0 = once, otherwise how often it repeats. */
		public long repeatMs;

		public Reminder(String text, long atMs, long repeatMs) {
			this.text = text;
			this.atMs = atMs;
			this.repeatMs = repeatMs;
		}
	}

	public static final class ProfileViewer {
		/** Backend URL for /pv; overrides the baked-in default. Empty = use the build's default (or your own key in dev). */
		public String backendUrl = "";
	}

	/** How one place's HUD differs from your usual one, by box id. */
	public static final class HudPreset {
		public Map<String, HudPos> positions = new HashMap<>();
		public Map<String, Float> scales = new HashMap<>();
		/** true: hidden there, false: shown there even though it's hidden at first. */
		public Map<String, Boolean> hidden = new HashMap<>();

		public HudPreset copy() {
			HudPreset p = new HudPreset();
			p.positions.putAll(positions);
			p.scales.putAll(scales);
			p.hidden.putAll(hidden);
			return p;
		}
	}

	public static final class HudPos {
		/** Distance from the left edge, or from the right edge when {@link #right}. */
		public int x;
		/** Distance from the top edge, or from the bottom edge when {@link #bottom}. */
		public int y;
		public boolean right;
		public boolean bottom;
		/** False for positions saved by older versions (plain top-left corner); converted on first use. */
		public boolean anchored;

		public HudPos(int x, int y) {
			this.x = x;
			this.y = y;
		}
	}

	/** SB-Rat's theme and the colors of its highlights (0xRRGGBB). */
	public static final class Look {
		public String theme = "Original";
		/** The game's font: Minecraft, Inter, Open Sans or Unifont. */
		public String font = "Minecraft";
		/** Your own setup from before you last used someone's setup code, as a code; empty if you haven't. */
		public String setupBefore = "";
		public int starredMobs = 0xFFAA00;
		public int goblins = 0x55FF55;
		public int enderNodes = 0xAA00FF;
		public int witherDoor = 0x111111;
		public int bloodDoor = 0xFF2222;
		public int etherwarp = 0xB04DFF;
		public int etherwarpBlocked = 0xFF3333;
		public int fairySouls = 0xFF77E0;
		public int pests = 0xFF5555;
		public int slayerBoss = 0xFF3355;
		public int slayerMiniboss = 0xFFAA00;
		public int placement = 0x55FFFF;
		public int teleport = 0xB04DFF;
		/** Beacon beams over waypoints: your own, and ones from chat. */
		public int beaconSaved = 0x55FF55;
		public int beaconChat = 0x55FFFF;
		/** Teleport preview in the held item's rarity color instead. */
		public boolean teleportMatchItem = false;
	}

	/** How one of your items looks to you: "" / -1 = unchanged. */
	public static final class ItemLook {
		public String name = "";
		/** What to draw this item as: an item id ("diamond_sword") or a SkyBlock one ("skyblock:HYPERION"). */
		public String model = "";
		public int dye = -1;
		/** "" (one color), "fade" (from dye to dyeTo and back) or "rainbow". */
		public String dyeStyle = "";
		public int dyeTo = -1;
		public String trimPattern = "";
		public String trimMaterial = "";
		/** "", "on" or "off". */
		public String glint = "";

		public boolean isEmpty() {
			return name.isEmpty() && model.isEmpty() && !dyed() && trimPattern.isEmpty() && glint.isEmpty();
		}

		public boolean dyed() {
			return dye >= 0 || dyeStyle.equals("rainbow");
		}
	}

	public static final class Waypoint {
		public String name;
		public int x, y, z;
		public int color;
		/** Kept in the list but not drawn. */
		public boolean hidden;

		public Waypoint(String name, int x, int y, int z, int color) {
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.color = color;
		}
	}

	public static SkyToolsConfig get() {
		return instance;
	}

	/** Defaults, used by the settings screen's reset buttons. */
	public static SkyToolsConfig defaults() {
		return new SkyToolsConfig();
	}

	/** Called after the config is loaded or changed, so features can recompile regexes etc. */
	public static void onReload(Runnable listener) {
		reloadListeners.add(listener);
	}

	public static void load() {
		finishSaving();
		SkyToolsConfig loaded = loadFrom(FILE, BACKUP);
		if (loaded != null && loaded.configVersion >= 2) {
			instance = loaded;
		} else if (loaded != null) {
			SkyTools.LOGGER.info("Old config format found, starting from defaults");
		}
		instance.fillMissing();
		save();
	}

	/**
	 * The config in {@code file}. If it reads fine, it's also copied to {@code backup}. If it can't be read
	 * (half-written by a crash, say), it's kept as "&lt;name&gt;.broken-&lt;time&gt;" and the backup is read instead.
	 * Null if there's neither. Public for the self-test.
	 */
	public static SkyToolsConfig loadFrom(Path file, Path backup) {
		if (!Files.exists(file)) return read(backup);
		SkyToolsConfig loaded = read(file);
		if (loaded != null) {
			try {
				Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				SkyTools.LOGGER.warn("Could not back up {}: {}", file, e.toString());
			}
			return loaded;
		}
		String stamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
		Path broken = file.resolveSibling(file.getFileName() + ".broken-" + stamp);
		try {
			Files.copy(file, broken, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Could not keep a copy of {}: {}", file, e.toString());
		}
		SkyToolsConfig fromBackup = read(backup);
		if (fromBackup != null) SkyTools.LOGGER.warn("{} couldn't be read (kept as {}); restored it from {}", file, broken.getFileName(), backup.getFileName());
		else SkyTools.LOGGER.error("{} couldn't be read (kept as {}) and there's no backup: starting from defaults", file, broken.getFileName());
		return fromBackup;
	}

	/** The config in a file, or null if it's missing, empty or can't be read. */
	private static SkyToolsConfig read(Path file) {
		if (!Files.exists(file)) return null;
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return GSON.fromJson(reader, SkyToolsConfig.class);
		} catch (IOException | RuntimeException e) {
			SkyTools.LOGGER.error("Could not read {}: {}", file, e.toString());
			return null;
		}
	}

	/** A config as JSON (what's saved). Public for the self-test. */
	public static String toJson(SkyToolsConfig config) {
		return GSON.toJson(config);
	}

	/** Gson leaves fields null when they're missing from an older file. */
	private void fillMissing() {
		SkyToolsConfig d = new SkyToolsConfig();
		if (chat == null) chat = d.chat;
		if (items == null) items = d.items;
		if (hud == null) hud = d.hud;
		if (misc == null) misc = d.misc;
		if (mining == null) mining = d.mining;
		if (dungeons == null) dungeons = d.dungeons;
		if (dungeons.bestTimes == null) dungeons.bestTimes = new HashMap<>();
		dungeons.bestTimes.values().removeIf(java.util.Objects::isNull);
		dungeons.bestTimes.values().forEach(m -> m.values().removeIf(java.util.Objects::isNull));
		dungeons.fireFreezeDelay = Math.max(20, Math.min(90, dungeons.fireFreezeDelay));
		if (winter == null) winter = d.winter;
		if (end == null) end = d.end;
		if (solvers == null) solvers = d.solvers;
		if (slayer == null) slayer = d.slayer;
		if (slayer.levels == null) slayer.levels = new HashMap<>();
		slayer.levels.values().removeIf(l -> l == null || l.length != 2);
		if (rng == null) rng = d.rng;
		if (rng.meters == null) rng.meters = new HashMap<>();
		rng.meters.values().removeIf(java.util.Objects::isNull);
		rng.meters.values().forEach(m -> { if (m.goal == null) m.goal = ""; });
		if (fishing == null) fishing = d.fishing;
		if (fishing.trophyCounts == null) fishing.trophyCounts = new HashMap<>();
		fishing.trophyCounts.values().removeIf(java.util.Objects::isNull);
		fishing.trophyCounts.values().forEach(m -> m.values().removeIf(java.util.Objects::isNull));
		fishing.trophyAlertTier = Math.max(0, Math.min(3, fishing.trophyAlertTier));
		fishing.noBiteSeconds = Math.max(15, Math.min(120, fishing.noBiteSeconds));
		fishing.capWarnAt = Math.max(5, Math.min(60, fishing.capWarnAt));
		if (farming == null) farming = d.farming;
		if (foraging == null) foraging = d.foraging;
		if (hunting == null) hunting = d.hunting;
		if (rift == null) rift = d.rift;
		if (crimson == null) crimson = d.crimson;
		if (rift.foundEnigma == null) rift.foundEnigma = new ArrayList<>();
		misc.profitItems = Math.max(0, Math.min(15, misc.profitItems));
		if (misc.reminderList == null) misc.reminderList = new ArrayList<>();
		misc.reminderList.removeIf(r -> r == null || r.text == null);
		if (items.museumMissing == null) items.museumMissing = new ArrayList<>();
		if (items.looks == null) items.looks = new java.util.HashMap<>();
		items.looks.values().removeIf(java.util.Objects::isNull);
		if (items.lockedItems == null) items.lockedItems = new ArrayList<>();
		if (solvers.chestSell == null || !com.sbrat.feature.solver.ChestPrices.WAYS.contains(solvers.chestSell)) solvers.chestSell = com.sbrat.feature.solver.ChestPrices.NOW;
		solvers.chestItems = Math.max(0, Math.min(12, solvers.chestItems));
		if (items.quickNavPlacement == null || !com.sbrat.feature.item.QuickNav.PLACES.contains(items.quickNavPlacement)) items.quickNavPlacement = "Below";
		if (items.quickNavSize == null || !com.sbrat.feature.item.QuickNav.SIZES.contains(items.quickNavSize)) items.quickNavSize = "Normal";
		if (fairySouls == null) fairySouls = d.fairySouls;
		if (minions == null) minions = d.minions;
		if (minions.placed == null) minions.placed = new HashMap<>();
		if (ready == null) ready = d.ready;
		if (ready.forgeItems == null) ready.forgeItems = new HashMap<>();
		ready.forgeItems.values().removeIf(java.util.Objects::isNull);
		ready.forgeItems.values().forEach(items -> items.removeIf(f -> f == null || f.item == null));
		if (ready.composters == null) ready.composters = new HashMap<>();
		ready.composters.values().removeIf(java.util.Objects::isNull);
		if (look == null) look = d.look;
		if (winter.whiteGiftsFound == null) winter.whiteGiftsFound = new java.util.ArrayList<>();
		if (winter.whiteGiftSpots == null) winter.whiteGiftSpots = new java.util.ArrayList<>();
		if (misc.cakeBuffs == null) misc.cakeBuffs = new HashMap<>();
		if (look.theme == null) look.theme = "Original";
		if (look.font == null || !com.sbrat.core.Fonts.NAMES.contains(look.font)) look.font = "Minecraft";
		if (fairySouls.found == null) fairySouls.found = new HashMap<>();
		if (mining.commissionRequirements == null) mining.commissionRequirements = new HashMap<>();
		if (profileViewer == null) profileViewer = d.profileViewer;
		if (hudPositions == null) hudPositions = new HashMap<>();
		if (hudScales == null) hudScales = new HashMap<>();
		if (hudPresets == null) hudPresets = new HashMap<>();
		hudPresets.values().removeIf(p -> p == null || p.positions == null || p.scales == null || p.hidden == null);
		if (misc.eventReminderPicks == null) misc.eventReminderPicks = new HashMap<>();
		misc.eventReminderPicks.values().removeIf(java.util.Objects::isNull);
		misc.eventReminderMinutes = Math.max(1, Math.min(30, misc.eventReminderMinutes));
		if (look.setupBefore == null) look.setupBefore = "";
		if (waypoints == null) waypoints = new HashMap<>();
		if (chat.customFilters == null) chat.customFilters = new ArrayList<>();
		if (chat.chatRules == null) chat.chatRules = new ArrayList<>();
		if (chat.chatWaypointKeywords == null) chat.chatWaypointKeywords = new ArrayList<>();
		if (chat.partyTransferPlayers == null) chat.partyTransferPlayers = new ArrayList<>();
		if (misc.playItSafeTurnedOff == null) misc.playItSafeTurnedOff = new ArrayList<>();
		SafePlay.update(this);
		if (hud.customTextLines == null) hud.customTextLines = new ArrayList<>();
		if (hud.tabWidgetNames == null) hud.tabWidgetNames = new ArrayList<>();
		if (misc.commandAliases == null) misc.commandAliases = new ArrayList<>();
		if (misc.questGuidesDone == null) misc.questGuidesDone = new ArrayList<>();
		if (misc.questGuide == null) misc.questGuide = "";
		if (misc.searchAbbreviationsCustom == null) misc.searchAbbreviationsCustom = new ArrayList<>();
		if (items.accessoryBags == null) items.accessoryBags = new HashMap<>();
		items.accessoryBags.values().removeIf(b -> b == null || b.pages == null);
		items.accessoryBags.values().forEach(b -> b.pages.values().removeIf(java.util.Objects::isNull));
		if (items.priceAlertList == null) items.priceAlertList = new ArrayList<>();
		items.priceAlertList.removeIf(a -> a == null || a.id == null || a.name == null);
		if (items.quickNavTabs == null) items.quickNavTabs = new ArrayList<>(com.sbrat.feature.item.QuickNav.DEFAULTS);
		items.quickNavTabs.removeIf(java.util.Objects::isNull);
		if (misc.mobHighlightNames == null) misc.mobHighlightNames = new ArrayList<>(com.sbrat.feature.combat.MobHighlights.DEFAULTS);
		if (misc.lastVersion == null) misc.lastVersion = "";
		if (configVersion < 3) {
			// 0.3.2: the old default "/pt = party transfer" alias hid Hypixel's /pt (playtime). Party transfer
			// is now "!pt" in party chat instead.
			misc.commandAliases.removeIf(a -> a != null && a.replace(" ", "").equalsIgnoreCase("pt=partytransfer"));
			configVersion = 3;
		}
		if (configVersion < 4) {
			// 0.8.0: the fairy soul finder is now off by default (turn it on in Settings › Islands).
			fairySouls.enabled = false;
			configVersion = 4;
		}
		if (configVersion < 5) {
			// 0.18.0: the default Wardrobe tab became Loadouts (tabs you edited yourself are left alone)
			items.quickNavTabs.replaceAll(t -> t.equals("Wardrobe | wardrobe | leather_chestplate") ? "Loadouts | loadout | armor_stand" : t);
			configVersion = 5;
		}
		com.sbrat.feature.item.QuickNav.upgrade(items.quickNavTabs);
		items.priceRefreshMinutes = Math.max(1, items.priceRefreshMinutes);
		chat.chatHistory = com.sbrat.feature.chat.ChatStack.clampHistory(chat.chatHistory);
	}

	/** Saves the settings as they are right now. The file itself is written in the background. */
	public static void save() {
		try {
			WRITER.write(GSON.toJson(instance));
		} catch (RuntimeException e) {
			SkyTools.LOGGER.error("Could not save {}", FILE, e);
		}
		for (Runnable r : reloadListeners) r.run();
	}

	/** Waits (up to 5 seconds) until every save so far is on disk. Called when the game closes. */
	public static void finishSaving() {
		if (!WRITER.flush(5000)) SkyTools.LOGGER.warn("Saving {} is taking long", FILE);
	}

	/**
	 * Writes {@code text} to a temporary file next to {@code file}, flushes it to disk, then swaps it in. A crash
	 * or power cut mid-save leaves the old file (or the new one), never half of one. Public for the self-test.
	 */
	public static synchronized void writeAtomically(Path file, String text) throws IOException {
		Files.createDirectories(file.toAbsolutePath().getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (FileChannel ch = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
			ByteBuffer buf = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
			while (buf.hasRemaining()) ch.write(buf);
			ch.force(true);
		}
		// Windows refuses the swap while something (a virus scanner, say) briefly has the file open: try again.
		for (int attempt = 1; ; attempt++) {
			try {
				try {
					Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
				}
				return;
			} catch (java.nio.file.FileSystemException e) {
				if (attempt >= 3) throw e;
				try {
					Thread.sleep(20);
				} catch (InterruptedException ie) {
					Thread.currentThread().interrupt();
					throw e;
				}
			}
		}
	}
}
