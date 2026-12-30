package com.sbrat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.HudManager;
import com.sbrat.core.Keybinds;
import com.sbrat.data.Election;
import com.sbrat.data.FireSales;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.chat.Alerts;
import com.sbrat.feature.chat.ChatFilter;
import com.sbrat.feature.chat.ChatRules;
import com.sbrat.feature.chat.CopyChat;
import com.sbrat.feature.chat.PlayerChat;
import com.sbrat.feature.hud.FishingHelper;
import com.sbrat.feature.hud.SkillTracker;
import com.sbrat.feature.hud.StatBars;
import com.sbrat.feature.hud.Widgets;
import com.sbrat.feature.item.AbilityCooldowns;
import com.sbrat.feature.item.ChestValue;
import com.sbrat.feature.item.InventorySearch;
import com.sbrat.feature.item.ItemHotkeys;
import com.sbrat.feature.item.PriceTooltip;
import com.sbrat.feature.item.SlotText;
import com.sbrat.feature.misc.AutoTip;
import com.sbrat.feature.misc.CommandAliases;
import com.sbrat.feature.safety.ScamGuard;
import com.sbrat.util.SkyblockState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyTools implements ClientModInitializer {
	public static final String MOD_ID = "sbrat";
	public static final Logger LOGGER = LoggerFactory.getLogger("SB-Rat");

	private static boolean dataLoaded;

	@Override
	public void onInitializeClient() {
		com.sbrat.core.RecentErrors.init();
		SkyToolsConfig.load();
		com.sbrat.core.Theme.apply(SkyToolsConfig.get().look.theme);
		SkyToolsConfig.onReload(() -> com.sbrat.core.Theme.apply(SkyToolsConfig.get().look.theme));
		com.sbrat.feature.misc.AutoUpdater.init();
		Keybinds.register();
		ChatBus.register();
		HudManager.register();

		// Chat
		// Your own chat rules/filters get a time budget per line; tell you once if one keeps running out of it.
		com.sbrat.util.SafeRegex.onSlowPattern(pattern -> {
			LOGGER.warn("Chat rule/filter took too long and was skipped for a message: {}", pattern);
			com.sbrat.core.Notify.chatLater(net.minecraft.network.chat.Component.literal(
					"One of your chat rules or filters is too slow and was skipped for a message: " + pattern)
					.withStyle(net.minecraft.ChatFormatting.RED));
		});
		ChatFilter.init();
		ChatRules.init();
		PlayerChat.init();
		com.sbrat.feature.chat.SellTooltips.init();
		CopyChat.init();
		com.sbrat.feature.chat.ChatChannels.init();
		com.sbrat.feature.chat.PartyCommands.init();
		com.sbrat.feature.party.Party.init();
		com.sbrat.feature.party.PartyClasses.init();
		com.sbrat.util.Locraw.init();
		SkyblockState.init();
		com.sbrat.util.Profile.init();
		com.sbrat.feature.winter.JerryWorkshop.init();
		com.sbrat.feature.misc.CenturyCakes.init();
		com.sbrat.feature.misc.FairySouls.init();
		Alerts.init();
		com.sbrat.feature.chat.RatCelebration.init(); // after Alerts, so its title wins over the rare drop one
		CommandAliases.init();
		AutoTip.init();
		ScamGuard.init();

		// Items & inventories
		PriceTooltip.init();
		com.sbrat.feature.chat.DropTooltips.init(); // after the price tooltip: it may swap in the real item's whole tooltip
		ChestValue.init();
		com.sbrat.feature.item.TradeValue.init();
		com.sbrat.feature.misc.Minions.init();
		SlotText.init();
		AbilityCooldowns.init();
		com.sbrat.feature.mining.PickobulusPreview.init();
		InventorySearch.init();
		ItemHotkeys.init();
		com.sbrat.feature.item.MenuHotkeys.init();
		com.sbrat.feature.tooltip.TooltipScroll.init();

		// HUD (registration order = drawing order)
		Widgets.init();
		com.sbrat.feature.hud.ScoreboardHud.init();
		com.sbrat.feature.mining.Commissions.init();
		com.sbrat.feature.item.CooldownHud.init();
		StatBars.init();
		SkillTracker.init();
		FishingHelper.init();
		com.sbrat.feature.calendar.CalendarEvents.init();
		com.sbrat.feature.calendar.CalendarMenuExtras.init();
		com.sbrat.feature.dungeon.SalvageAll.init();
		com.sbrat.feature.item.ShiftDrag.init();
		com.sbrat.feature.calendar.EventsHud.init();
		com.sbrat.feature.misc.Reminders.init();

		com.sbrat.feature.dungeon.DungeonMap.init();
		com.sbrat.feature.dungeon.DungeonDoors.init();
		com.sbrat.feature.mining.CrystalHollowsMap.init();
		com.sbrat.feature.slayer.Slayers.init();
		com.sbrat.feature.slayer.SlayerKillsTooltip.init();
		com.sbrat.feature.rng.RngMeter.init();
		com.sbrat.feature.fishing.Fishing.init();
		com.sbrat.feature.fishing.TrophyFish.init();
		com.sbrat.feature.farming.Garden.init();
		com.sbrat.feature.farming.Trapper.init();
		com.sbrat.feature.foraging.Foraging.init();
		com.sbrat.feature.hunting.Hunting.init();
		com.sbrat.feature.hunting.Shards.init();
		com.sbrat.feature.mining.PowderTracker.init();
		com.sbrat.feature.combat.MobHighlights.init();
		com.sbrat.feature.events.Diana.init();
		com.sbrat.feature.events.Burrows.init();
		com.sbrat.feature.profit.ProfitTracker.init();
		com.sbrat.feature.events.HoppityEggs.init();
		com.sbrat.feature.dungeon.DungeonScore.init();
		com.sbrat.feature.dungeon.F7Roles.init();
		com.sbrat.feature.dungeon.DungeonTimers.init();
		com.sbrat.feature.dungeon.DungeonRecap.init(); // after the timers, which it reads
		com.sbrat.feature.dungeon.FireFreeze.init();
		com.sbrat.feature.mining.MetalDetector.init();
		com.sbrat.feature.mining.MiningAlerts.init();
		com.sbrat.feature.mining.MiningEvents.init();
		com.sbrat.feature.mining.WishingCompass.init();
		com.sbrat.feature.combat.HyperionParticles.init();
		com.sbrat.feature.mining.MineshaftCorpses.init();
		com.sbrat.feature.mining.TreasureChests.init();
		com.sbrat.feature.rift.Rift.init();
		com.sbrat.feature.rift.Mirrorverse.init();
		com.sbrat.feature.foraging.TemplePuzzles.init();
		com.sbrat.feature.item.ShopValue.init();
		com.sbrat.feature.item.QuickNav.init();
		com.sbrat.feature.item.SignCalculator.init();
		com.sbrat.feature.misc.SearchAbbreviations.init();
		com.sbrat.feature.item.StoragePreview.init();
		com.sbrat.feature.item.BazaarSellHint.init();
		com.sbrat.feature.item.CraftCost.init();
		com.sbrat.feature.item.Accessories.init();
		com.sbrat.feature.item.ItemLock.init();
		com.sbrat.feature.crimson.Minibosses.init();
		com.sbrat.feature.crimson.FactionQuests.init();
		com.sbrat.feature.crimson.FactionRep.init();
		com.sbrat.feature.crimson.Kuudra.init();
		com.sbrat.feature.misc.QuestHelper.init();
		com.sbrat.feature.crimson.Dojo.init();
		com.sbrat.feature.events.Carnival.init();
		com.sbrat.feature.events.FruitDigging.init();
		com.sbrat.feature.item.Museum.init();

		// Solvers (highlight only — you still click everything yourself)
		com.sbrat.feature.solver.ContainerSolvers.init();
		com.sbrat.feature.dungeon.Puzzles.init();
		com.sbrat.feature.dungeon.Devices.init();
		com.sbrat.feature.dungeon.WaterBoard.init();
		com.sbrat.feature.dungeon.SecretWaypoints.init();
		com.sbrat.feature.mining.DwarvenNpcs.init();
		com.sbrat.feature.tooltip.ShiftHint.init(); // last, so the hint is the bottom line

		ClientTickEvents.END_CLIENT_TICK.register(SkyTools::onTick);
		ClientTickEvents.START_CLIENT_TICK.register(mc -> tickSafely("key clash", () -> com.sbrat.core.Keybinds.suppressSocialMenu(mc)));
		com.sbrat.core.WorldOverlays.register();
		com.sbrat.core.ScreenOverlays.init();
		com.sbrat.feature.misc.Zoom.init();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> SkyToolsConfig.finishSaving());
		Runtime.getRuntime().addShutdownHook(new Thread(SkyToolsConfig::finishSaving, "SB-Rat settings (closing)"));
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> AutoTip.onJoin());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> SkyblockState.reset());
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> Commands.register(dispatcher));

		// The self-test is a development tool (./gradlew runClient -Pselftest). Release jars leave it out, along with
		// its "sbrat:selftest" entry in fabric.mod.json (see build.gradle), so there it finds nothing to run.
		if (Boolean.getBoolean("sbrat.selftest")) {
			net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypoints("sbrat:selftest", Runnable.class).forEach(Runnable::run);
		}
		com.sbrat.feature.misc.Addons.start();
		LOGGER.info("SB-Rat loaded");
	}

	private static void tickSafely(String what, Runnable r) {
		try {
			r.run();
		} catch (RuntimeException e) {
			com.sbrat.core.ErrorLog.once(what + " tick", e);
		}
	}

	/** Client ticks so far, to tell when an update has started properly (see UpdateGuard). */
	private static int ticksRun;

	private static void onTick(Minecraft mc) {
		com.sbrat.util.ClientTicks.next();
		if (mc.level == null) {
			com.sbrat.util.NameTags.forget();
			HudManager.forget();
		}
		if (ticksRun < 600) {
			ticksRun++;
			// Running 30 s, or in a world: this version works, so a fresh update counts as good.
			if (ticksRun == 600 || mc.player != null) {
				ticksRun = 600;
				com.sbrat.update.UpdateGuard.confirmStarted();
			}
		}
		tickSafely("update check", com.sbrat.feature.misc.UpdateChecker::tickRecheck);
		tickSafely("commands", () -> Commands.tick(mc));
		tickSafely("rat warnings", () -> com.sbrat.feature.safety.RatWarnings.tick(mc));
		tickSafely("quest helper", () -> com.sbrat.feature.misc.QuestHelper.tick(mc));
		tickSafely("skyblock state", () -> SkyblockState.tick(mc));
		tickSafely("HUD presets", () -> com.sbrat.core.HudPresets.tick(mc));
		tickSafely("chat channels", () -> com.sbrat.feature.chat.ChatChannels.tick(mc));

		if (SkyblockState.inSkyblock() && !dataLoaded) {
			// Only start downloading once you're actually on SkyBlock.
			dataLoaded = true;
			tickSafely("price cache", Prices::loadCache);
			tickSafely("item repo", ItemRepo::load);
			tickSafely("missing enchants", com.sbrat.feature.item.MissingEnchants::load);
			tickSafely("fairy souls", com.sbrat.feature.misc.FairySouls::load);
			tickSafely("election", Election::refresh);
			tickSafely("update check", com.sbrat.feature.misc.UpdateChecker::checkOnce);
		}
		// P: party panel. Minecraft's Social Interactions screen is also on P by default and opens first in the
		// same tick, so replace it when both fired together.
		while (Keybinds.partyPanel.consumeClick()) {
			var open = mc.gui.screen();
			if (mc.player != null && (open == null || open instanceof net.minecraft.client.gui.screens.social.SocialInteractionsScreen)) {
				Commands.openLater(com.sbrat.feature.party.PartyPanelScreen::new);
			}
		}
		if (mc.player != null && mc.gui.screen() == null) {
			while (Keybinds.openConfig.consumeClick()) Commands.openSettings();
			while (Keybinds.openHudEditor.consumeClick()) Commands.openLater(HudEditorScreen::new);
			while (Keybinds.addWaypoint.consumeClick()) com.sbrat.core.Waypoints.addHere("");
			while (Keybinds.customiseItem.consumeClick()) if (SkyblockState.inSkyblock()) Commands.openLater(com.sbrat.feature.item.ItemCustomiseScreen::new);
			while (Keybinds.craftingMenu.consumeClick()) Commands.openLater(p -> new com.sbrat.feature.item.RecipeBrowserScreen(p, ""));
		}

		tickSafely("prices", Prices::tick);
		tickSafely("item list", ItemRepo::tick);
		tickSafely("price alerts", () -> com.sbrat.feature.money.PriceAlerts.tick(mc));
		tickSafely("election", Election::tick);
		tickSafely("fire sales", FireSales::tick);
		tickSafely("alerts", Alerts::tick);
		tickSafely("rat party", () -> com.sbrat.feature.chat.RatCelebration.tick(mc));
		tickSafely("calendar", com.sbrat.feature.calendar.CalendarEvents::tick);
		tickSafely("ender nodes", () -> com.sbrat.feature.misc.EnderNodes.tick(mc));
		tickSafely("menu hotkeys", com.sbrat.feature.item.MenuHotkeys::tick);
		tickSafely("storage memory", () -> com.sbrat.feature.item.StoragePreview.tick(mc));
		tickSafely("auto tip", () -> AutoTip.tick(mc));
		tickSafely("fishing helper", () -> FishingHelper.tick(mc));
		tickSafely("solvers", () -> com.sbrat.feature.solver.ContainerSolvers.tick(mc));
		tickSafely("puzzles", () -> com.sbrat.feature.dungeon.Puzzles.tick(mc));
		tickSafely("room puzzles", () -> com.sbrat.feature.dungeon.RoomPuzzles.tick(mc));
		tickSafely("water board", () -> com.sbrat.feature.dungeon.WaterBoard.tick(mc));
		tickSafely("devices", () -> com.sbrat.feature.dungeon.Devices.tick(mc));
		tickSafely("slayer", () -> com.sbrat.feature.slayer.Slayers.tick(mc));
		tickSafely("rng meter", () -> com.sbrat.feature.rng.RngMeter.tick(mc));
		tickSafely("fishing", () -> com.sbrat.feature.fishing.Fishing.tick(mc));
		tickSafely("profit", () -> com.sbrat.feature.profit.ProfitTracker.tick(mc));
		tickSafely("sea creatures", () -> com.sbrat.feature.fishing.SeaCreatures.tick(mc));
		tickSafely("garden", () -> com.sbrat.feature.farming.Garden.tick(mc));
		tickSafely("pest locator", () -> com.sbrat.feature.farming.PestLocator.tick(mc));
		tickSafely("egglocator", () -> com.sbrat.feature.events.HoppityEggs.tick(mc));
		tickSafely("burrows", () -> com.sbrat.feature.events.Burrows.tick(mc));
		tickSafely("trapper", () -> com.sbrat.feature.farming.Trapper.tick(mc));
		tickSafely("white gifts", () -> com.sbrat.feature.winter.JerryWorkshop.tick(mc));
		tickSafely("century cakes", () -> com.sbrat.feature.misc.CenturyCakes.tick(mc));
		tickSafely("zoom", () -> com.sbrat.feature.misc.Zoom.tick(mc));
		tickSafely("hunting", () -> com.sbrat.feature.hunting.Hunting.tick(mc));
		tickSafely("market autofill", () -> com.sbrat.feature.misc.MarketCommands.tick(mc));
		tickSafely("powder", () -> com.sbrat.feature.mining.PowderTracker.tick(mc));
		tickSafely("mining events", () -> com.sbrat.feature.mining.MiningEvents.tick(mc));
		tickSafely("mob highlights", () -> com.sbrat.feature.combat.MobHighlights.tick(mc));
		tickSafely("dojo", () -> com.sbrat.feature.crimson.Dojo.tick(mc));
		tickSafely("carnival", () -> com.sbrat.feature.events.Carnival.tick(mc));
		tickSafely("fruit digging", () -> com.sbrat.feature.events.FruitDigging.tick(mc));
		tickSafely("item customisation", () -> com.sbrat.feature.item.ItemCustomiser.tick(mc));
		tickSafely("fishing alerts", () -> com.sbrat.feature.fishing.FishingAlerts.tick(mc));
		tickSafely("bait", () -> com.sbrat.feature.fishing.Bait.tick(mc));
		tickSafely("wishing compass", () -> com.sbrat.feature.mining.WishingCompass.tick(mc));
		tickSafely("mineshaft corpses", () -> com.sbrat.feature.mining.MineshaftCorpses.tick(mc));
		tickSafely("titanium glow", () -> com.sbrat.feature.mining.TitaniumGlow.tick(mc));
		tickSafely("bedrock warning", () -> com.sbrat.feature.mining.BedrockWarning.tick(mc));
		tickSafely("treasure chests", () -> com.sbrat.feature.mining.TreasureChests.tick(mc));
		tickSafely("previous servers", () -> com.sbrat.feature.misc.PreviousServers.tick(mc));
		tickSafely("hotspots", () -> com.sbrat.feature.fishing.Hotspots.tick(mc));
		tickSafely("kuudra", () -> com.sbrat.feature.crimson.Kuudra.tick(mc));
		tickSafely("dungeon score", () -> com.sbrat.feature.dungeon.DungeonScore.tick(mc));
		tickSafely("f7 roles", () -> com.sbrat.feature.dungeon.F7Roles.tick(mc));
		tickSafely("server ticks", () -> com.sbrat.util.ServerTicks.tick(mc));
		tickSafely("dungeon timers", () -> com.sbrat.feature.dungeon.DungeonTimers.tick(mc));
		tickSafely("dungeon recap", () -> com.sbrat.feature.dungeon.DungeonRecap.tick(mc));
		tickSafely("fire freeze", () -> com.sbrat.feature.dungeon.FireFreeze.tick(mc));
		tickSafely("secret waypoints", () -> com.sbrat.feature.dungeon.SecretWaypoints.tick(mc));
		tickSafely("scam guard", () -> ScamGuard.tick(mc));
		tickSafely("reminders", () -> com.sbrat.feature.misc.Reminders.tick(mc));
		tickSafely("ready alerts", () -> com.sbrat.feature.misc.ReadyAlerts.tick(mc));
		tickSafely("cookie", () -> com.sbrat.feature.misc.CookieWarning.tick(mc));
		tickSafely("rift", () -> com.sbrat.feature.rift.Rift.tick(mc));
		tickSafely("mirrorverse", () -> com.sbrat.feature.rift.Mirrorverse.tick(mc));
		tickSafely("temple puzzles", () -> com.sbrat.feature.foraging.TemplePuzzles.tick(mc));
		tickSafely("commissions", () -> com.sbrat.feature.mining.Commissions.tick(mc));
		tickSafely("cooldown hud", () -> com.sbrat.feature.item.CooldownHud.tick(mc));
		tickSafely("crystal hollows map", () -> com.sbrat.feature.mining.CrystalHollowsMap.tick(mc));
		tickSafely("dungeon doors", () -> com.sbrat.feature.dungeon.DungeonDoors.tick(mc));
		tickSafely("locraw", () -> com.sbrat.util.Locraw.tick(mc));
	}
}
