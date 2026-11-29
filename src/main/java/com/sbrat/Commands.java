package com.sbrat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.data.Election;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.chat.PlayerChat;
import com.sbrat.feature.item.ItemHotkeys;
import com.sbrat.feature.misc.PriceCommands;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileViewerScreen;
import com.sbrat.data.ApiKey;
import com.sbrat.util.Calc;
import com.sbrat.util.Numbers;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Function;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** All client-side commands. None of them are sent to the server unless they say so. */
public final class Commands {
	/** Screens opened from chat must wait a tick, or closing the chat screen replaces them. */
	private static Function<Screen, Screen> pendingScreen;

	private static final SuggestionProvider<FabricClientCommandSource> ITEM_NAMES = (ctx, builder) -> {
		String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
		int n = 0;
		for (String name : ItemRepo.allNames()) {
			if (name.toLowerCase(Locale.ROOT).startsWith(typed)) {
				builder.suggest(name);
				if (++n >= 50) break;
			}
		}
		return builder.buildFuture();
	};

	/** Names of real players in the tab list (Hypixel's fake tab entries start with '!'). */
	private static final SuggestionProvider<FabricClientCommandSource> PLAYER_NAMES = (ctx, builder) -> {
		var conn = Minecraft.getInstance().getConnection();
		if (conn != null) {
			String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
			for (var info : conn.getOnlinePlayers()) {
				String name = info.getProfile().name();
				if (name.matches("[A-Za-z0-9_]{3,16}") && name.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(name);
			}
		}
		return builder.buildFuture();
	};

	private Commands() {}

	public static void tick(Minecraft mc) {
		if (pendingScreen != null) {
			Function<Screen, Screen> f = pendingScreen;
			pendingScreen = null;
			mc.setScreenAndShow(f.apply(null));
		}
	}

	public static void openLater(Function<Screen, Screen> factory) {
		pendingScreen = factory;
	}

	private static int ok(Runnable r) {
		r.run();
		return 1;
	}

	public static void openSettings() {
		openLater(com.sbrat.config.ui.SettingsScreen::new);
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> d) {
		com.mojang.brigadier.tree.LiteralCommandNode<FabricClientCommandSource> root = d.register(literal("sbrat")
				.executes(c -> ok(Commands::openSettings))
				.then(literal("hud").executes(c -> ok(() -> openLater(HudEditorScreen::new))))
				.then(literal("help").executes(c -> ok(Commands::help)))
				.then(literal("debug").executes(c -> ok(Commands::debug)))
				.then(literal("refresh").executes(c -> ok(() -> {
					Prices.refreshAll();
					ItemRepo.refresh();
					Election.refresh();
					Notify.chat("Refreshing prices and item data...");
				})))
				.then(literal("reload").executes(c -> ok(() -> {
					SkyToolsConfig.load();
					Notify.chat("Config reloaded.");
				})))
				.then(literal("update").executes(c -> ok(com.sbrat.feature.misc.UpdateChecker::manualCheck)))
				.then(literal("calendar").executes(c -> ok(Commands::printCalendar)))
				.then(literal("events").executes(c -> ok(Commands::printCalendar)))
				.then(literal("price")
						.then(argument("item", StringArgumentType.greedyString()).suggests(ITEM_NAMES)
								.executes(c -> ok(() -> PriceCommands.price(StringArgumentType.getString(c, "item"))))))
				.then(literal("bzflips")
						.executes(c -> ok(() -> PriceCommands.bazaarFlips(10)))
						.then(argument("count", IntegerArgumentType.integer(1, 30))
								.executes(c -> ok(() -> PriceCommands.bazaarFlips(IntegerArgumentType.getInteger(c, "count"))))))
				.then(literal("sendcoords")
						.executes(c -> ok(() -> sendCoords(false)))
						.then(literal("party").executes(c -> ok(() -> sendCoords(true)))))
				.then(literal("mayor").executes(c -> ok(Commands::mayor)))
				.then(literal("waypoints").executes(c -> ok(() -> openLater(com.sbrat.core.WaypointsScreen::new))))
				.then(literal("party").executes(c -> ok(() -> openLater(com.sbrat.feature.party.PartyPanelScreen::new))))
				.then(literal("hunting").executes(c -> ok(com.sbrat.feature.hunting.Hunting::guide)))
				.then(literal("storage").executes(c -> ok(() -> openLater(com.sbrat.feature.item.StorageOverlayScreen::new))))
				.then(literal("accessories").executes(c -> ok(com.sbrat.feature.item.Accessories::show))
						.then(literal("reset").executes(c -> ok(com.sbrat.feature.item.Accessories::reset))))
				.then(literal("secrets").executes(c -> ok(com.sbrat.feature.dungeon.SecretWaypoints::info))
						.then(literal("reset").executes(c -> ok(com.sbrat.feature.dungeon.SecretWaypoints::resetRoom))))
				.then(literal("museum").executes(c -> ok(com.sbrat.feature.item.Museum::show))
						.then(literal("reset").executes(c -> ok(com.sbrat.feature.item.Museum::reset))))
				.then(literal("recipes").executes(c -> ok(() -> openLater(p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, ""))))
						.then(argument("search", StringArgumentType.greedyString())
								.executes(c -> ok(() -> openLater(p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, StringArgumentType.getString(c, "search")))))))
				.then(literal("recipe").then(argument("item", StringArgumentType.greedyString())
						.executes(c -> ok(() -> com.sbrat.feature.item.CraftCost.show(StringArgumentType.getString(c, "item"))))))
				.then(literal("souls")
						.executes(c -> ok(com.sbrat.feature.misc.FairySouls::summary))
						.then(literal("on").executes(c -> ok(() -> com.sbrat.feature.misc.FairySouls.setEnabled(true))))
						.then(literal("off").executes(c -> ok(() -> com.sbrat.feature.misc.FairySouls.setEnabled(false))))
						.then(literal("markall").executes(c -> ok(com.sbrat.feature.misc.FairySouls::markAll)))
						.then(literal("reset").executes(c -> ok(com.sbrat.feature.misc.FairySouls::reset))))
				.then(literal("waypoint")
						.executes(c -> ok(() -> openLater(com.sbrat.core.WaypointsScreen::new)))
						.then(literal("add").then(argument("name", StringArgumentType.greedyString())
								.executes(c -> ok(() -> addWaypoint(StringArgumentType.getString(c, "name"))))))
						.then(literal("remove").then(argument("name", StringArgumentType.greedyString())
								.executes(c -> ok(() -> {
									String name = StringArgumentType.getString(c, "name");
									Notify.chat(Waypoints.remove(name) ? "Removed " + name + "." : "No waypoint called " + name + " here.");
								}))))
						.then(literal("clear").executes(c -> ok(() -> {
							Waypoints.clear();
							Notify.chat("Cleared waypoints on " + Waypoints.islandKey() + ".");
						})))
						.then(literal("list").executes(c -> ok(Commands::listWaypoints))))
				.then(literal("wiki")
						.then(argument("term", StringArgumentType.greedyString())
								.executes(c -> ok(() -> wiki(StringArgumentType.getString(c, "term"))))))
				.then(literal("pv")
						.executes(c -> ok(() -> profileViewer(null)))
						.then(argument("player", StringArgumentType.word()).suggests(PLAYER_NAMES)
								.executes(c -> ok(() -> profileViewer(StringArgumentType.getString(c, "player"))))))
				.then(literal("apikey")
						.executes(c -> ok(Commands::apiKeyStatus))
						.then(literal("clear").executes(c -> ok(() -> {
							ApiKey.set("");
							ProfileApi.clearCache();
							Notify.chat("API key removed.");
						})))
						.then(argument("key", StringArgumentType.word())
								.executes(c -> ok(() -> setApiKey(StringArgumentType.getString(c, "key"))))))
				.then(literal("pvbackend")
						.executes(c -> ok(Commands::pvBackendStatus))
						.then(literal("clear").executes(c -> ok(() -> {
							SkyToolsConfig.get().profileViewer.backendUrl = "";
							SkyToolsConfig.save();
							ProfileApi.clearCache();
							Notify.chat("Profile backend override cleared.");
						})))
						.then(argument("url", StringArgumentType.greedyString())
								.executes(c -> ok(() -> setPvBackend(StringArgumentType.getString(c, "url")))))));

		// /sbr is a short alias for /sbrat (same subcommands).
		d.register(literal("sbr").executes(c -> ok(Commands::openSettings)).redirect(root));

		// /bz and /ahs with item-name autofill (the command still goes to Hypixel)
		com.sbrat.feature.misc.MarketCommands.register(d);

		// /pd = /party disband
		d.register(literal("pd").executes(c -> ok(() -> {
			var connection = Minecraft.getInstance().getConnection();
			if (connection != null) connection.sendCommand("party disband");
		})));

		d.register(literal("pv")
				.executes(c -> ok(() -> profileViewer(null)))
				.then(argument("player", StringArgumentType.word()).suggests(PLAYER_NAMES)
						.executes(c -> ok(() -> profileViewer(StringArgumentType.getString(c, "player"))))));
		if (SkyToolsConfig.get().misc.wikiCommand) {
			d.register(literal("wiki").then(argument("term", StringArgumentType.greedyString())
					.executes(c -> ok(() -> wiki(StringArgumentType.getString(c, "term"))))));
		}
	}

	private static void help() {
		String[] lines = {
				"/sbr (or /sbrat) - settings",
				"/sbr hud - move & resize HUD boxes", "/sbr party - party panel (or press P)",
				"/sbr waypoints - chat & saved waypoints", "/sbr waypoint add|remove|clear|list",
				"/sbr souls [on|off|markall|reset] - fairy soul finder on this island",
				"/sbr hunting - what you can hunt, where, and shard prices",
				"/sbr storage - every backpack and ender chest page on one screen",
				"/sbr recipes [search] - browse every item's recipe and what it costs",
				"/sbr recipe <item> - an item's recipe with ingredient prices",
				"/sbr accessories [reset] - the cheapest accessories you're missing",
				"/sbr museum [reset] - the cheapest museum donations you're missing",
				"/sbr secrets [reset] - the dungeon room you're in and its secrets left",
				"/sbr price <item> · /sbr bzflips [count]",
				"/sbr mayor · /sbr calendar · /sbr sendcoords [party]",
				"/sbr update · /sbr refresh · /sbr reload · /sbr debug",
				"/pv [player] - profile viewer · /wiki <term>",
				"/bz <item> · /ahs <item> - with Tab item autofill · /pd - party disband",
				"Shortcuts: /f1-/f7, /m1-/m7 (dungeons), /t1-/t5 (Kuudra)"};
		Notify.chat(Component.literal("SB-Rat commands:").withStyle(ChatFormatting.YELLOW));
		for (String l : lines) Notify.chat(Component.literal("  " + l).withStyle(ChatFormatting.GRAY));
		Notify.chat(Component.literal("Questions or ideas? ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Join our Discord]").withStyle(s -> s.withColor(0x5865F2).withBold(true)
						.withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenUrl(
								java.net.URI.create(com.sbrat.config.ui.SettingsRegistry.DISCORD_URL)))
						.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
								Component.literal(com.sbrat.config.ui.SettingsRegistry.DISCORD_URL))))));
		Notify.chat(Component.literal("SB-Rat is not affiliated with Hypixel.").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static void sendCoords(boolean party) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) return;
		BlockPos p = mc.player.blockPosition();
		String text = "x: " + p.getX() + ", y: " + p.getY() + ", z: " + p.getZ();
		if (party) mc.getConnection().sendCommand("pc " + text);
		else mc.getConnection().sendChat(text);
	}

	private static void mayor() {
		Election.Official m = Election.mayor();
		if (m == null) {
			Notify.chat("Election data hasn't loaded yet.");
			Election.refresh();
			return;
		}
		Notify.chat(Component.literal("Mayor: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(m.name()).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" - " + String.join(", ", m.perks())).withStyle(ChatFormatting.GRAY)));
		Election.Official min = Election.minister();
		if (min != null) {
			Notify.chat(Component.literal("Minister: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(min.name()).withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(" - " + String.join(", ", min.perks())).withStyle(ChatFormatting.GRAY)));
		}
	}

	private static void addWaypoint(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		BlockPos pos = mc.player.blockPosition().below();
		Waypoints.add(name, pos, 0x55FF55);
		Notify.chat("Added waypoint " + name + " at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()
				+ " on " + Waypoints.islandKey() + ".");
	}

	private static void listWaypoints() {
		var list = Waypoints.forCurrentIsland();
		if (list.isEmpty()) {
			Notify.chat("No waypoints on " + Waypoints.islandKey() + ".");
			return;
		}
		Notify.chat("Waypoints on " + Waypoints.islandKey() + ":");
		for (SkyToolsConfig.Waypoint w : list) {
			Notify.chat(Component.literal("  " + w.name + " ").withStyle(ChatFormatting.GREEN)
					.append(Component.literal(w.x + ", " + w.y + ", " + w.z).withStyle(ChatFormatting.GRAY)));
		}
	}

	private static void profileViewer(String player) {
		Minecraft mc = Minecraft.getInstance();
		String name = player != null ? player : mc.player != null ? mc.player.getGameProfile().name() : "";
		if (name.isEmpty()) return;
		openLater(parent -> new ProfileViewerScreen(name));
	}

	/** /sbrat debug — what SB-Rat currently reads from the scoreboard and tab list. */
	private static void debug() {
		Notify.chat(Component.literal("SB-Rat debug").withStyle(ChatFormatting.YELLOW));
		Notify.chat("Hypixel: " + com.sbrat.util.SkyblockState.onHypixel()
				+ " · SkyBlock: " + com.sbrat.util.SkyblockState.inSkyblock()
				+ " · Area: " + com.sbrat.util.SkyblockState.area()
				+ " · Server: " + com.sbrat.util.SkyblockState.serverId());
		double purse = com.sbrat.util.SkyblockState.purse();
		double bits = com.sbrat.util.SkyblockState.bits();
		Notify.chat("Purse: " + (Double.isNaN(purse) ? "not found" : Numbers.full(purse) + " (" + Numbers.coins(purse) + ")")
				+ " · Bits: " + (Double.isNaN(bits) ? "not found" : Numbers.full(bits)));
		java.util.List<String> lines = com.sbrat.util.SkyblockState.sidebar();
		Notify.chat("Sidebar (" + lines.size() + " lines):");
		for (String l : lines) Notify.chat(Component.literal("  | " + l).withStyle(ChatFormatting.GRAY));
		java.util.List<String> comm = com.sbrat.util.TabList.widget("Commissions");
		if (!comm.isEmpty()) Notify.chat("Commissions: " + String.join(" / ", comm));
	}

	private static void printCalendar() {
		com.sbrat.feature.calendar.SkyblockTime.Date date = com.sbrat.feature.calendar.SkyblockTime.now();
		Notify.chat(Component.literal(date.dateString() + "  " + date.timeString()).withStyle(ChatFormatting.AQUA));
		long now = System.currentTimeMillis();
		java.util.List<com.sbrat.feature.calendar.CalendarEvents.Upcoming> up = com.sbrat.feature.calendar.CalendarEvents.upcoming(8);
		if (up.isEmpty()) {
			Notify.chat("No events known yet — open /calendar in game once to load them.");
			return;
		}
		for (com.sbrat.feature.calendar.CalendarEvents.Upcoming u : up) {
			Notify.chat(Component.literal("  " + u.name()).withStyle(ChatFormatting.WHITE)
					.append(Component.literal(" in " + com.sbrat.feature.calendar.SkyblockTime.durationShort(u.atRealMs() - now))
							.withStyle(ChatFormatting.YELLOW)));
		}
		if (!com.sbrat.feature.calendar.CalendarEvents.hasMenuData()) {
			Notify.chat(Component.literal("  (open the in-game /calendar for Hypixel's full list)").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	private static void pvBackendStatus() {
		String url = com.sbrat.feature.pv.Backend.url();
		if (url.isEmpty()) {
			Notify.chat("No profile backend set. Deploy backend/ and run /sbrat pvbackend <url>, or bake it into the build (see RELEASE.md).");
		} else {
			Notify.chat("Profile backend: " + url + (com.sbrat.feature.pv.Backend.DEFAULT_URL.equals(url) ? " (build default)" : " (override)"));
		}
	}

	private static void setPvBackend(String url) {
		url = url.trim();
		if (!url.startsWith("https://") && !url.startsWith("http://localhost") && !url.startsWith("http://127.0.0.1")) {
			Notify.chat(Component.literal("The backend URL must start with https:// (localhost allowed for testing).").withStyle(ChatFormatting.RED));
			return;
		}
		SkyToolsConfig.get().profileViewer.backendUrl = url;
		SkyToolsConfig.save();
		ProfileApi.clearCache();
		Notify.chat("Profile backend set to " + url + ". Try /pv.");
	}

	private static void apiKeyStatus() {
		if (ApiKey.isSet()) {
			Notify.chat("API key is set (" + ApiKey.masked() + "). It's stored in " + ApiKey.file() + " and only sent to api.hypixel.net.");
		} else {
			Notify.chat("No API key set. Make a Personal application on developer.hypixel.net, then run /sbrat apikey <key>.");
		}
	}

	private static void setApiKey(String key) {
		if (!ApiKey.looksValid(key)) {
			Notify.chat(Component.literal("That doesn't look like a Hypixel API key (it should look like xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx).")
					.withStyle(ChatFormatting.RED));
			return;
		}
		ApiKey.set(key);
		ProfileApi.clearCache();
		Notify.chat("API key saved (" + ApiKey.masked() + "). Try /pv. Never share this key with anyone.");
	}

	private static void wiki(String term) {
		String url = ItemHotkeys.wikiSearchUrl(term);
		openLater(parent -> new ConfirmLinkScreen(open -> {
			if (open) net.minecraft.util.Util.getPlatform().openUri(url);
			Minecraft.getInstance().setScreenAndShow(null);
		}, url, true));
	}
}
