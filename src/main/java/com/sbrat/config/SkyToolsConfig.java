package com.sbrat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sbrat.SkyTools;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All user settings, stored as JSON in config/sbrat.json. Edit in-game with /sbrat. */
public final class SkyToolsConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sbrat.json");

	private static SkyToolsConfig instance = new SkyToolsConfig();
	private static final List<Runnable> reloadListeners = new ArrayList<>();

	public int configVersion = 2;
	public Chat chat = new Chat();
	public Items items = new Items();
	public Hud hud = new Hud();
	public Misc misc = new Misc();
	public ProfileViewer profileViewer = new ProfileViewer();
	public Map<String, HudPos> hudPositions = new HashMap<>();
	/** Per-widget HUD scale (widget id -> 0.5..2.0). */
	public Map<String, Float> hudScales = new HashMap<>();
	/** Island name (lower case) → waypoints. */
	public Map<String, List<Waypoint>> waypoints = new HashMap<>();
	public List<String> markedPlayers = new ArrayList<>();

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
		/** Extra regexes (matched against the plain message) to hide. */
		public List<String> customFilters = new ArrayList<>();
		/** "regex => action" rules, see ChatRules. */
		public List<String> chatRules = new ArrayList<>();

		public boolean hideSkyblockLevel = false;
		public boolean rareDropAlert = true;
		public boolean rareDropSound = true;
		public boolean serverRestartAlert = true;
		public boolean markedPlayersInChat = true;
		public boolean coordsToWaypoint = true;
		public int coordsWaypointSeconds = 60;
		/** Hold Ctrl and click a chat message to copy it. */
		public boolean copyOnClick = true;
	}

	public static final class Items {
		public boolean tooltipBazaar = true;
		public boolean tooltipLowestBin = true;
		public boolean tooltipNpc = true;
		public boolean tooltipSkyblockId = false;
		public boolean tooltipStackTotal = true;
		public boolean ahComparison = true;
		public boolean chestValue = true;
		public int chestValueTopItems = 5;
		public boolean slotPetLevel = true;
		public boolean slotMinionTier = true;
		public boolean slotBookLevel = true;
		public boolean slotDungeonStars = true;
		public boolean slotMenuLevels = true;
		public boolean rarityBorder = false;
		public boolean abilityCooldowns = true;
		public boolean inventorySearch = true;
		public boolean scrollableTooltips = true;
		public boolean wikiOfficial = true;
		public int priceRefreshMinutes = 5;
	}

	public static final class Hud {
		public boolean backgrounds = true;
		public boolean status = true;
		public boolean statBars = false;
		public boolean hideActionBarStats = false;
		public boolean skillTracker = true;
		public boolean pet = true;
		public boolean mayor = false;
		public boolean clock = false;
		public boolean clock24h = true;
		public boolean yawPitch = false;
		public boolean customText = false;
		/** Lines for the custom text box. Use & for colour codes. */
		public List<String> customTextLines = new ArrayList<>(List.of("&bSkyTools &7custom text"));
		public boolean tabWidgets = false;
		public List<String> tabWidgetNames = new ArrayList<>(List.of("Commissions", "Powders"));
		public boolean fishingTimer = true;
		public boolean biteAlert = true;
		public boolean events = true;
	}

	public static final class Misc {
		public boolean autoTip = false;
		public int autoTipIntervalMinutes = 15;
		public boolean hideTipMessages = true;
		/** "alias = command" pairs, without the leading slash. */
		public List<String> commandAliases = new ArrayList<>(List.of(
				"pt = party transfer",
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
		public boolean waypoints = true;
		public boolean waypointsThroughWalls = true;
		public boolean markedPlayersHighlight = true;
		public boolean wikiCommand = true;
		public double bazaarTaxPercent = 1.25;
		/** Warn in chat about links and common scam phrases from other players. */
		public boolean scamWarnings = true;
		/** Tell you in chat when a newer SB-Rat release is on GitHub. */
		public boolean checkUpdates = true;
		/** Remind you a few minutes before a SkyBlock event starts. */
		public boolean eventReminders = true;
	}

	public static final class ProfileViewer {
		/** Backend URL for /pv; overrides the baked-in default. Empty = use the build's default (or your own key in dev). */
		public String backendUrl = "";
	}

	public static final class HudPos {
		public int x;
		public int y;

		public HudPos(int x, int y) {
			this.x = x;
			this.y = y;
		}
	}

	public static final class Waypoint {
		public String name;
		public int x, y, z;
		public int color;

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
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
				SkyToolsConfig loaded = GSON.fromJson(reader, SkyToolsConfig.class);
				if (loaded != null && loaded.configVersion >= 2) {
					instance = loaded;
				} else if (loaded != null) {
					SkyTools.LOGGER.info("Old config format found, starting from defaults");
				}
			} catch (IOException | RuntimeException e) {
				SkyTools.LOGGER.error("Could not read {}, using defaults", FILE, e);
			}
		}
		instance.fillMissing();
		save();
	}

	/** Gson leaves fields null when they're missing from an older file. */
	private void fillMissing() {
		SkyToolsConfig d = new SkyToolsConfig();
		if (chat == null) chat = d.chat;
		if (items == null) items = d.items;
		if (hud == null) hud = d.hud;
		if (misc == null) misc = d.misc;
		if (profileViewer == null) profileViewer = d.profileViewer;
		if (hudPositions == null) hudPositions = new HashMap<>();
		if (hudScales == null) hudScales = new HashMap<>();
		if (waypoints == null) waypoints = new HashMap<>();
		if (markedPlayers == null) markedPlayers = new ArrayList<>();
		if (chat.customFilters == null) chat.customFilters = new ArrayList<>();
		if (chat.chatRules == null) chat.chatRules = new ArrayList<>();
		if (hud.customTextLines == null) hud.customTextLines = new ArrayList<>();
		if (hud.tabWidgetNames == null) hud.tabWidgetNames = new ArrayList<>();
		if (misc.commandAliases == null) misc.commandAliases = new ArrayList<>();
		misc.autoTipIntervalMinutes = Math.max(1, Math.min(60, misc.autoTipIntervalMinutes));
		items.priceRefreshMinutes = Math.max(1, items.priceRefreshMinutes);
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			SkyTools.LOGGER.error("Could not save {}", FILE, e);
		}
		for (Runnable r : reloadListeners) r.run();
	}
}
