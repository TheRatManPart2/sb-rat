package com.skytools;

import com.skytools.config.ConfigScreens;
import com.skytools.config.SkyToolsConfig;
import com.skytools.core.ChatBus;
import com.skytools.core.HudEditorScreen;
import com.skytools.core.HudManager;
import com.skytools.core.Keybinds;
import com.skytools.core.Waypoints;
import com.skytools.data.Election;
import com.skytools.data.FireSales;
import com.skytools.data.ItemRepo;
import com.skytools.data.Prices;
import com.skytools.feature.chat.Alerts;
import com.skytools.feature.chat.ChatFilter;
import com.skytools.feature.chat.ChatRules;
import com.skytools.feature.chat.PlayerChat;
import com.skytools.feature.hud.FishingHelper;
import com.skytools.feature.hud.SkillTracker;
import com.skytools.feature.hud.StatBars;
import com.skytools.feature.hud.Widgets;
import com.skytools.feature.item.AbilityCooldowns;
import com.skytools.feature.item.ChestValue;
import com.skytools.feature.item.InventorySearch;
import com.skytools.feature.item.ItemHotkeys;
import com.skytools.feature.item.PriceTooltip;
import com.skytools.feature.item.SlotText;
import com.skytools.feature.misc.AutoTip;
import com.skytools.feature.misc.CommandAliases;
import com.skytools.feature.misc.MarkedPlayers;
import com.skytools.feature.safety.ScamGuard;
import com.skytools.util.SkyblockState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyTools implements ClientModInitializer {
	public static final String MOD_ID = "skytools";
	public static final Logger LOGGER = LoggerFactory.getLogger("SkyTools");

	private static boolean dataLoaded;

	@Override
	public void onInitializeClient() {
		SkyToolsConfig.load();
		Keybinds.register();
		ChatBus.register();
		HudManager.register();

		// Chat
		ChatFilter.init();
		ChatRules.init();
		PlayerChat.init();
		Alerts.init();
		CommandAliases.init();
		AutoTip.init();
		ScamGuard.init();

		// Items & inventories
		PriceTooltip.init();
		ChestValue.init();
		SlotText.init();
		AbilityCooldowns.init();
		InventorySearch.init();
		ItemHotkeys.init();

		// HUD (registration order = drawing order)
		Widgets.init();
		StatBars.init();
		SkillTracker.init();
		FishingHelper.init();

		ClientTickEvents.END_CLIENT_TICK.register(SkyTools::onTick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> AutoTip.onJoin());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> SkyblockState.reset());
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> Commands.register(dispatcher));

		SelfTest.maybeRegister();
		LOGGER.info("SkyTools loaded");
	}

	private static void onTick(Minecraft mc) {
		Commands.tick(mc);
		SkyblockState.tick(mc);

		if (SkyblockState.inSkyblock() && !dataLoaded) {
			// Only start downloading once you're actually on SkyBlock.
			dataLoaded = true;
			Prices.loadCache();
			ItemRepo.load();
			Election.refresh();
		}
		if (mc.player != null && mc.gui.screen() == null) {
			while (Keybinds.openConfig.consumeClick()) Commands.openLater(ConfigScreens::create);
			while (Keybinds.openHudEditor.consumeClick()) Commands.openLater(HudEditorScreen::new);
		}

		Prices.tick();
		Election.tick();
		FireSales.tick();
		Alerts.tick();
		AutoTip.tick(mc);
		FishingHelper.tick(mc);
		Waypoints.tick(mc);
		MarkedPlayers.tick(mc);
	}
}
