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
				.then(literal("ratok").executes(c -> ok(com.sbrat.feature.safety.RatWarnings::acknowledge)))
				.then(literal("reload").executes(c -> ok(() -> {
					SkyToolsConfig.load();
					Notify.chat("Settings reloaded.");
				})))
				.then(literal("price")
						.then(argument("item", StringArgumentType.greedyString()).suggests(ITEM_NAMES)
								.executes(c -> ok(() -> PriceCommands.price(StringArgumentType.getString(c, "item"))))))
				.then(literal("remind")
						.executes(c -> ok(com.sbrat.feature.misc.Reminders::showList))
						.then(literal("list").executes(c -> ok(com.sbrat.feature.misc.Reminders::showList)))
						.then(literal("clear").executes(c -> ok(com.sbrat.feature.misc.Reminders::clear)))
						.then(literal("cancel")
								.then(argument("number", IntegerArgumentType.integer(1))
										.executes(c -> ok(() -> com.sbrat.feature.misc.Reminders.cancel(IntegerArgumentType.getInteger(c, "number"))))))
						.then(argument("reminder", StringArgumentType.greedyString())
								.executes(c -> ok(() -> com.sbrat.feature.misc.Reminders.add(StringArgumentType.getString(c, "reminder"))))))
				.then(literal("sendcoords")
						.executes(c -> ok(() -> sendCoords(false)))
						.then(literal("party").executes(c -> ok(() -> sendCoords(true)))))
				.then(literal("party").executes(c -> ok(() -> openLater(com.sbrat.feature.party.PartyPanelScreen::new))))
				.then(literal("wiki")
						.then(argument("term", StringArgumentType.greedyString())
								.executes(c -> ok(() -> wiki(StringArgumentType.getString(c, "term"))))))
				.then(literal("scamcheck")
						.then(argument("player", StringArgumentType.word()).suggests(PLAYER_NAMES)
								.executes(c -> ok(() -> com.sbrat.feature.safety.ScamGuard.manualCheck(StringArgumentType.getString(c, "player"))))))
				.then(literal("pv")
						.executes(c -> ok(() -> profileViewer(null)))
						.then(argument("player", StringArgumentType.word()).suggests(PLAYER_NAMES)
								.executes(c -> ok(() -> profileViewer(StringArgumentType.getString(c, "player"))))))
				.then(literal("apikey")
						.executes(c -> ok(Commands::apiKeyStatus))
						.then(literal("clear").executes(c -> ok(() -> {
							ApiKey.set("");
							ProfileApi.clearCache();
							Notify.chat("Your API key is removed.");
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
				"/sbr - open tools and settings (or just press R)",
				"/sbr hud - move, resize or hide your HUD boxes",
				"/sbr party - open the Party Panel (or press P)",
				"/sbr price <item> - what something's worth right now",
				"/sbr sendcoords [party] - post where you're standing",
				"/sbr remind <time> <message> - remind me later (10m, 1h30m, at 18:30, every 20m); /sbr remind list",
				"/sbr scamcheck <player> - is this player a known scammer or ratter?",
				"/pv [player] - look at someone's profile",
				"/bz <item> · /ahs <item> - search the Bazaar or AH (Tab fills in names)",
				"/wiki <term> - search the SkyBlock wiki",
				"/pd - disband your party",
				"Shortcuts: /f1-/f7 and /m1-/m7 for dungeons, /t1-/t5 for Kuudra, /w <place> to warp"};
		Notify.chat(Component.literal("Here's what SB-Rat can do from chat:").withStyle(ChatFormatting.YELLOW));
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

	/** Re-downloads prices, item data and the mayor (Tools › Refresh data). */
	public static void refresh() {
		Prices.refreshAll();
		ItemRepo.refresh();
		Election.refresh();
		Notify.chat("Grabbing fresh prices and item data. Give it a few seconds.");
	}

	public static void mayor() {
		Election.Official m = Election.mayor();
		if (m == null) {
			Notify.chat("The mayor info is still loading. Try again in a few seconds.");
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
		int parts = com.sbrat.feature.misc.CenturyCakes.dumpParts(net.minecraft.client.Minecraft.getInstance());
		if (parts > 0) Notify.chat("Wrote " + parts + " nearby head parts to the log.");
	}

	public static void printCalendar() {
		com.sbrat.feature.calendar.SkyblockTime.Date date = com.sbrat.feature.calendar.SkyblockTime.now();
		Notify.chat(Component.literal(date.dateString() + "  " + date.timeString()).withStyle(ChatFormatting.AQUA));
		long now = System.currentTimeMillis();
		java.util.List<com.sbrat.feature.calendar.CalendarEvents.Upcoming> up = com.sbrat.feature.calendar.CalendarEvents.upcoming(8);
		if (up.isEmpty()) {
			Notify.chat("No events to show yet. Open /calendar once and SB-Rat will remember them from then on.");
			return;
		}
		for (com.sbrat.feature.calendar.CalendarEvents.Upcoming u : up) {
			Notify.chat(Component.literal("  " + u.name()).withStyle(ChatFormatting.WHITE)
					.append(Component.literal(u.ongoing(now) ? " now" : " in " + com.sbrat.feature.calendar.SkyblockTime.durationShort(u.atRealMs() - now))
							.withStyle(u.ongoing(now) ? ChatFormatting.GREEN : ChatFormatting.YELLOW))
					.append(Component.literal(" (" + com.sbrat.feature.calendar.CalendarEvents.range(u) + ")").withStyle(ChatFormatting.GRAY)));
		}
		if (!com.sbrat.feature.calendar.CalendarEvents.hasMenuData()) {
			Notify.chat(Component.literal("  (open the in-game /calendar for Hypixel's full list)").withStyle(ChatFormatting.DARK_GRAY));
		}
	}

	private static void pvBackendStatus() {
		String url = com.sbrat.feature.pv.Backend.url();
		if (url.isEmpty()) {
			Notify.chat("No profile backend set. Deploy backend/ and run /sbrat pvbackend <url>, or bake it into the build (see backend/README.md).");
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
			Notify.chat("Your API key is saved (" + ApiKey.masked() + "). It lives in " + ApiKey.file() + " and is only ever sent to api.hypixel.net.");
		} else {
			Notify.chat("You haven't added an API key yet. Make a Personal app on developer.hypixel.net, then type /sbr apikey <key>.");
		}
	}

	private static void setApiKey(String key) {
		if (!ApiKey.looksValid(key)) {
			Notify.chat(Component.literal("Hmm, that doesn't look like a Hypixel API key. It should look like xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx.")
					.withStyle(ChatFormatting.RED));
			return;
		}
		ApiKey.set(key);
		ProfileApi.clearCache();
		Notify.chat("Got it, your API key is saved (" + ApiKey.masked() + "). Try /pv now. Keep this key to yourself.");
	}

	private static void wiki(String term) {
		String url = ItemHotkeys.wikiSearchUrl(term);
		java.net.URI uri = java.net.URI.create(url);
		openLater(parent -> com.sbrat.compat.Compat.confirmLinkScreen(open -> {
			if (open) com.sbrat.compat.Compat.openUri(uri);
			Minecraft.getInstance().setScreenAndShow(null);
		}, uri));
	}
}
