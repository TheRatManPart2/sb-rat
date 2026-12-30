package com.sbrat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Notify;
import com.sbrat.data.Election;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.item.ItemHotkeys;
import com.sbrat.feature.misc.PriceCommands;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileViewerScreen;
import com.sbrat.data.ApiKey;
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
				.then(literal("ratparty").executes(c -> ok(() -> com.sbrat.feature.chat.RatCelebration.start("Rat"))))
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
										.executes(c -> ok(() -> com.sbrat.feature.misc.Reminders.cancel(IntegerArgumentType.getInteger(c, "number"))))
										.then(argument("text", StringArgumentType.greedyString()) // the [Cancel] buttons
												.executes(c -> ok(() -> com.sbrat.feature.misc.Reminders.cancel(
														IntegerArgumentType.getInteger(c, "number"), StringArgumentType.getString(c, "text")))))))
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

		registerToolShortcuts(d);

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

	/**
	 * Every Tools entry in /sbr also works from chat, so the commands the docs and older versions mention
	 * (/sbr calendar, /sbr museum, /sbr crafting…) keep working. Registered on its own so /sbr picks them up too.
	 */
	private static void registerToolShortcuts(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("sbrat")
				.then(literal("settings").executes(c -> ok(Commands::openSettings))
						.then(argument("search", StringArgumentType.greedyString())
								.executes(c -> ok(() -> {
									String search = StringArgumentType.getString(c, "search");
									openLater(p -> new com.sbrat.config.ui.SettingsScreen(p, search));
								}))))
				.then(literal("bugreport").executes(c -> ok(com.sbrat.feature.misc.BugReport::copy)))
				.then(literal("calendar").executes(c -> ok(Commands::printCalendar)))
				.then(literal("setup")
						.executes(c -> ok(com.sbrat.config.SetupShare::copy))
						.then(literal("copy").executes(c -> ok(com.sbrat.config.SetupShare::copy)))
						.then(literal("paste").executes(c -> ok(com.sbrat.config.SetupShare::paste)))
						.then(literal("undo").executes(c -> ok(com.sbrat.config.SetupShare::undo))))
				.then(literal("mayor").executes(c -> ok(Commands::mayor)))
				.then(literal("museum").executes(c -> ok(com.sbrat.feature.item.Museum::show)))
				.then(money("accessories", com.sbrat.feature.money.MoneyScreen.Tab.ACCESSORIES))
				.then(money("craftflips", com.sbrat.feature.money.MoneyScreen.Tab.FLIPS))
				.then(money("upgrades", com.sbrat.feature.money.MoneyScreen.Tab.UPGRADES))
				.then(money("alert", com.sbrat.feature.money.MoneyScreen.Tab.ALERTS)
						.then(argument("item below or above price", StringArgumentType.greedyString()).suggests(ITEM_NAMES)
								.executes(c -> ok(() -> com.sbrat.feature.money.PriceAlerts.command(StringArgumentType.getString(c, "item below or above price"))))))
				.then(literal("hunting").executes(c -> ok(com.sbrat.feature.hunting.Hunting::guide)))
				.then(literal("flips")
						.executes(c -> ok(() -> PriceCommands.bazaarFlips(10)))
						.then(argument("count", IntegerArgumentType.integer(1, 30))
								.executes(c -> ok(() -> PriceCommands.bazaarFlips(IntegerArgumentType.getInteger(c, "count"))))))
				.then(literal("minions")
						.executes(c -> ok(() -> com.sbrat.feature.misc.Minions.showBest(0, 15)))
						.then(literal("mine").executes(c -> ok(com.sbrat.feature.misc.Minions::showMine)))
						.then(literal("forget").executes(c -> ok(com.sbrat.feature.misc.Minions::forget)))
						.then(argument("tier", IntegerArgumentType.integer(1, 12))
								.executes(c -> ok(() -> com.sbrat.feature.misc.Minions.showBest(IntegerArgumentType.getInteger(c, "tier"), 15)))))
				.then(crafting("crafting"))
				.then(crafting("recipe"))
				.then(crafting("recipes"))
				.then(literal("profit").executes(c -> ok(com.sbrat.feature.profit.ProfitTracker::show)))
				.then(literal("rng").executes(c -> ok(com.sbrat.feature.rng.RngMeter::show)))
				.then(literal("ready").executes(c -> ok(com.sbrat.feature.misc.ReadyAlerts::show)))
				.then(literal("storage").executes(c -> ok(() -> openLater(com.sbrat.feature.item.StorageOverlayScreen::new))))
				.then(literal("waypoints").executes(c -> ok(() -> openLater(com.sbrat.core.WaypointsScreen::new)))
						.then(literal("add").executes(c -> ok(() -> com.sbrat.core.Waypoints.addHere("")))
								.then(argument("name", StringArgumentType.greedyString())
										.executes(c -> ok(() -> com.sbrat.core.Waypoints.addHere(StringArgumentType.getString(c, "name"))))))
						// The [Keep] / [Waypoint] buttons in chat
						.then(literal("chat").then(argument("id", IntegerArgumentType.integer(1))
								.executes(c -> ok(() -> com.sbrat.core.ChatWaypoints.clicked(IntegerArgumentType.getInteger(c, "id")))))))
				.then(literal("customise").executes(c -> ok(() -> openLater(com.sbrat.feature.item.ItemCustomiseScreen::new))))
				.then(literal("souls").executes(c -> ok(com.sbrat.feature.misc.FairySouls::summary)))
				.then(literal("quest")
						.executes(c -> ok(com.sbrat.feature.misc.QuestGuides::list))
						.then(literal("next").executes(c -> ok(() -> com.sbrat.feature.misc.QuestGuides.move(1))))
						.then(literal("back").executes(c -> ok(() -> com.sbrat.feature.misc.QuestGuides.move(-1))))
						.then(literal("stop").executes(c -> ok(com.sbrat.feature.misc.QuestGuides::stop)))
						.then(argument("guide", StringArgumentType.word())
								.suggests((ctx, b) -> {
									String typed = b.getRemaining().toLowerCase(Locale.ROOT);
									for (String id : com.sbrat.feature.misc.QuestGuides.ids()) if (id.startsWith(typed)) b.suggest(id);
									return b.buildFuture();
								})
								.executes(c -> ok(() -> com.sbrat.feature.misc.QuestGuides.start(StringArgumentType.getString(c, "guide"))))))
				.then(literal("npc")
						.executes(c -> ok(com.sbrat.feature.misc.QuestHelper::clearNpc))
						.then(argument("name", StringArgumentType.greedyString())
								.suggests((ctx, b) -> {
									String typed = b.getRemaining().toLowerCase(Locale.ROOT);
									for (String n : com.sbrat.feature.misc.NpcLocations.names()) {
										if (n.toLowerCase(Locale.ROOT).startsWith(typed)) b.suggest(n);
									}
									return b.buildFuture();
								})
								.executes(c -> ok(() -> com.sbrat.feature.misc.QuestHelper.findNpc(StringArgumentType.getString(c, "name"))))))
				.then(literal("calc")
						.then(argument("expression", StringArgumentType.greedyString())
								.executes(c -> ok(() -> calc(StringArgumentType.getString(c, "expression"))))))
				.then(literal("update").executes(c -> ok(com.sbrat.feature.misc.UpdateChecker::manualCheck)))
				.then(literal("refresh").executes(c -> ok(Commands::refresh)))
				.then(literal("reset")
						.executes(c -> ok(() -> Notify.chat("Start a tracker over: /sbr reset <" + String.join(" | ", TRACKERS.keySet()) + ">")))
						.then(argument("tracker", StringArgumentType.word())
								.suggests((ctx, b) -> {
									String typed = b.getRemaining().toLowerCase(Locale.ROOT);
									for (String k : TRACKERS.keySet()) if (k.startsWith(typed)) b.suggest(k);
									return b.buildFuture();
								})
								.executes(c -> ok(() -> resetTracker(StringArgumentType.getString(c, "tracker"))))))
				.then(literal("discord").executes(c -> ok(() -> openLater(parent -> com.sbrat.compat.Compat.confirmLinkScreen(open -> {
					if (open) com.sbrat.compat.Compat.openUri(java.net.URI.create(com.sbrat.config.ui.SettingsRegistry.DISCORD_URL));
					Minecraft.getInstance().setScreenAndShow(null);
				}, java.net.URI.create(com.sbrat.config.ui.SettingsRegistry.DISCORD_URL)))))));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> money(String name, com.sbrat.feature.money.MoneyScreen.Tab tab) {
		return literal(name).executes(c -> ok(() -> openLater(p -> new com.sbrat.feature.money.MoneyScreen(p, tab))));
	}

	/** Trackers /sbr reset can start over, and what each one is called in chat. */
	private static final java.util.Map<String, Runnable> TRACKERS = new java.util.LinkedHashMap<>();
	static {
		TRACKERS.put("all", () -> TRACKERS.forEach((k, r) -> { if (!k.equals("all")) r.run(); }));
		TRACKERS.put("slayer", com.sbrat.feature.slayer.Slayers::resetSession);
		TRACKERS.put("fishing", com.sbrat.feature.fishing.Fishing::resetTracker);
		TRACKERS.put("trophy", com.sbrat.feature.fishing.TrophyFish::reset);
		TRACKERS.put("diana", () -> {
			com.sbrat.feature.events.Diana.clear();
			com.sbrat.feature.events.Burrows.clear();
		});
		TRACKERS.put("profit", com.sbrat.feature.profit.ProfitTracker::reset);
		TRACKERS.put("powder", com.sbrat.feature.mining.PowderTracker::clear);
		TRACKERS.put("shards", com.sbrat.feature.hunting.Hunting::clearShards);
		TRACKERS.put("foraging", com.sbrat.feature.foraging.Foraging::reset);
	}

	private static void resetTracker(String name) {
		Runnable r = TRACKERS.get(name.toLowerCase(Locale.ROOT));
		if (r == null) {
			Notify.chat(Component.literal("There's no \"" + name + "\" tracker. Pick one of: " + String.join(", ", TRACKERS.keySet()) + ".")
					.withStyle(ChatFormatting.RED));
			return;
		}
		r.run();
		Notify.chat(name.equalsIgnoreCase("all") ? "Every tracker starts over from now." : "The " + name.toLowerCase(Locale.ROOT) + " tracker starts over from now.");
	}

	/** /sbr crafting [item]: the crafting menu, searching for {@code item} when one is given. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> crafting(String name) {
		return literal(name)
				.executes(c -> ok(() -> openLater(p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, ""))))
				.then(argument("item", StringArgumentType.greedyString()).suggests(ITEM_NAMES)
						.executes(c -> ok(() -> openCrafting(StringArgumentType.getString(c, "item")))));
	}

	/** Opens straight on the item's recipe when the name matches one exactly, otherwise searches for it. */
	private static void openCrafting(String item) {
		String query = item.trim();
		String found = ItemRepo.idByName(query);
		openLater(p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, query, found));
	}

	/** /sbr calc 1.5m*64 - 20k: the same calculator as the inventory search bar. */
	private static void calc(String expression) {
		Double v = com.sbrat.feature.item.InventorySearch.calculate("=" + expression);
		if (v == null) {
			Notify.chat(Component.literal("Couldn't work that out. Try something like 1.5m*64 - 20k.").withStyle(ChatFormatting.RED));
			return;
		}
		String exact = v == Math.rint(v) && Math.abs(v) < 1e15 ? Numbers.full(v)
				: String.format(Locale.ROOT, "%,.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
		Notify.chat(Component.literal(expression.trim() + " = ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(exact).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(Math.abs(v) >= 1000 ? " (" + Numbers.coins(v) + ")" : "").withStyle(ChatFormatting.GRAY)));
	}

	private static void help() {
		String[] lines = {
				"/sbr - open tools and settings" + Keybinds.hint(Keybinds.openConfig, " (or just press %s)"),
				"/sbr settings <words> - find a setting",
				"/sbr hud - move, resize or hide your HUD boxes",
				"/sbr setup copy · paste · undo - share your HUD layout and theme as a code",
				"/sbr party - open the Party Panel" + Keybinds.hint(Keybinds.partyPanel, " (or press %s)"),
				"/sbr price <item> - what something's worth right now",
				"/sbr sendcoords [party] - post where you're standing",
				"/sbr remind <time> <message> - remind me later (10m, 1h30m, at 18:30, every 20m); /sbr remind list",
				"/sbr ratparty - preview the Rat pet drop celebration",
				"/sbr scamcheck <player> - is this player a known scammer or ratter?",
				"/pv [player] - look at someone's profile",
				"/bz <item> · /ahs <item> - search the Bazaar or AH (Tab fills in names)",
				"/wiki <term> - search the SkyBlock wiki",
				"/pd - disband your party",
				"/sbr calendar · mayor · museum · accessories · hunting · flips - the lists from Tools",
				"/sbr craftflips · upgrades - items that sell for more than their parts, and the cheapest way to more Accessory Power",
				"/sbr alert <item> below|above <price> - tell me when an item gets there (no item: the one you're holding)",
				"/sbr crafting [item] · storage · waypoints · customise - open a Tools screen",
				"/sbr waypoints add [name] - save a waypoint where you're standing",
				"/sbr minions [tier] · minions mine - best minions by coins/hour, and what yours make",
				"/sbr ready - what's in the Forge and how long your composter lasts",
				"/sbr profit - what slayer, fishing, Diana and pests made you, item by item",
				"/sbr rng - bosses and runs left until your RNG meter drops are guaranteed",
				"/sbr calc <sum> - quick math with k / m / b (1.5m*64 - 20k)",
				"/sbr reset <slayer|fishing|trophy|diana|profit|powder|shards|foraging|all> - start a tracker over",
				"/sbr quest [guide|next|back|stop] - step-by-step quest guides with waypoints",
				"/sbr npc <name> - a waypoint to any NPC (no name clears it)",
				"/sbr bugreport - copy a bug report to paste on Discord or GitHub (nothing private in it)",
				"/sbr souls · update · refresh · discord",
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
