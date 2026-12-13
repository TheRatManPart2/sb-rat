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

	/** /sbr scammer — your own known-scammer list (warnings also use the community list). */
	private static void scammerList() {
		var entries = com.sbrat.feature.safety.KnownScammers.localEntries();
		Notify.chat(Component.literal("Your scammer list (" + entries.size() + "):").withStyle(ChatFormatting.YELLOW));
		if (entries.isEmpty()) {
			Notify.chat(Component.literal("  empty — add with /sbr scammer add <name> [reason]").withStyle(ChatFormatting.GRAY));
			return;
		}
		for (var e : entries) {
			String who = e.name() != null ? e.name() : e.uuid();
			Notify.chat(Component.literal("  " + who + (e.reason() != null ? " - " + e.reason() : "")).withStyle(ChatFormatting.GRAY));
		}
		Notify.chat(Component.literal("Remove with /sbr scammer remove <name>").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static void scammerAdd(String who, String reason) {
		Notify.chat(com.sbrat.feature.safety.KnownScammers.addLocal(who, reason));
	}

	private static void scammerRemove(String who) {
		Notify.chat(com.sbrat.feature.safety.KnownScammers.removeLocal(who));
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> d) {
		com.mojang.brigadier.tree.LiteralCommandNode<FabricClientCommandSource> root = d.register(literal("sbrat")
				.executes(c -> ok(Commands::openSettings))
				.then(literal("hud").executes(c -> ok(() -> openLater(HudEditorScreen::new))))
				.then(literal("help").executes(c -> ok(Commands::help)))
				.then(literal("debug").executes(c -> ok(Commands::debug)))
				.then(literal("reload").executes(c -> ok(() -> {
					SkyToolsConfig.load();
					Notify.chat("Config reloaded.");
				})))
				.then(literal("price")
						.then(argument("item", StringArgumentType.greedyString()).suggests(ITEM_NAMES)
								.executes(c -> ok(() -> PriceCommands.price(StringArgumentType.getString(c, "item"))))))
				.then(literal("sendcoords")
						.executes(c -> ok(() -> sendCoords(false)))
						.then(literal("party").executes(c -> ok(() -> sendCoords(true)))))
				.then(literal("party").executes(c -> ok(() -> openLater(com.sbrat.feature.party.PartyPanelScreen::new))))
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
								.executes(c -> ok(() -> setPvBackend(StringArgumentType.getString(c, "url"))))))
				.then(literal("scammer")
						.executes(c -> ok(Commands::scammerList))
						.then(literal("list").executes(c -> ok(Commands::scammerList)))
						.then(literal("add")
								.then(argument("who", StringArgumentType.word()).suggests(PLAYER_NAMES)
										.executes(c -> ok(() -> scammerAdd(StringArgumentType.getString(c, "who"), "")))
										.then(argument("reason", StringArgumentType.greedyString())
												.executes(c -> ok(() -> scammerAdd(StringArgumentType.getString(c, "who"), StringArgumentType.getString(c, "reason")))))))
						.then(literal("remove")
								.then(argument("who", StringArgumentType.word())
										.executes(c -> ok(() -> scammerRemove(StringArgumentType.getString(c, "who"))))))));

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
				"/sbr (or /sbrat) - Tools (storage, recipes, waypoints, lists...) and settings",
				"/sbr hud - move & resize HUD boxes", "/sbr party - Party Panel (or press P)",
				"/sbr price <item> · /sbr sendcoords [party]", "/sbr reload · /sbr debug",
				"/pv [player] - profile viewer · /wiki <term>",
				"/sbr scammer add|remove|list - your own known-scammer warnings",
				"/bz <item> · /ahs <item> - with Tab item autofill · /pd - party disband",
				"Shortcuts: /f1-/f7, /m1-/m7 (dungeons), /t1-/t5 (Kuudra), /w <place> = /warp <place>"};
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

	/** Re-downloads prices, item data and the mayor (Tools › Refresh data). */
	public static void refresh() {
		Prices.refreshAll();
		ItemRepo.refresh();
		Election.refresh();
		Notify.chat("Refreshing prices and item data...");
	}

	public static void mayor() {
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
			Notify.chat("No events yet. Open /calendar in game once and SB-Rat will pick them up.");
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
		java.net.URI uri = java.net.URI.create(url);
		openLater(parent -> com.sbrat.compat.Compat.confirmLinkScreen(open -> {
			if (open) com.sbrat.compat.Compat.openUri(uri);
			Minecraft.getInstance().setScreenAndShow(null);
		}, uri));
	}
}
