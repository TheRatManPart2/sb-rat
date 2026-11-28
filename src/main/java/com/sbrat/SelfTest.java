package com.sbrat;

import com.sbrat.config.ConfigScreens;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.item.PriceTooltip;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.feature.pv.Leveling;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileData;
import com.sbrat.feature.pv.ProfileViewerScreen;
import com.sbrat.feature.pv.Backend;
import com.sbrat.feature.safety.ScamGuard;
import com.sbrat.data.ApiKey;
import com.sbrat.data.Http;
import com.sbrat.util.Calc;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

/**
 * Development self-test, only active with -Dsbrat.selftest=true (./gradlew runClient -Pselftest).
 * Feeds sample Hypixel chat, action bar text and items through the real event handlers,
 * opens the settings and HUD screens, downloads live prices, writes results to
 * run/sbrat-selftest.txt and closes the game.
 */
public final class SelfTest {
	private static final List<String> results = new ArrayList<>();
	private static int failures;
	private static int step;
	private static int waitTicks = 100;
	private static long priceWaitStart;
	private static int pvTab;
	private static int settingsCat;

	private SelfTest() {}

	public static void maybeRegister() {
		if (!Boolean.getBoolean("sbrat.selftest")) return;
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			SkyTools.LOGGER.info("SB-Rat self-test starting");
			ClientTickEvents.END_CLIENT_TICK.register(SelfTest::tick);
		});
	}

	private static void check(String name, boolean ok, String detail) {
		results.add((ok ? "PASS " : "FAIL ") + name + (detail.isEmpty() ? "" : "  [" + detail + "]"));
		if (!ok) failures++;
	}

	private static void check(String name, BooleanSupplier test) {
		try {
			check(name, test.getAsBoolean(), "");
		} catch (Throwable t) {
			check(name, false, t.toString());
		}
	}

	private static Component chat(String raw) {
		Component modified = ClientReceiveMessageEvents.MODIFY_GAME.invoker().modifyReceivedGameMessage(Component.literal(raw), false);
		boolean shown = ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(modified, false);
		return shown ? modified : null;
	}

	private static Component actionBar(String raw) {
		return ClientReceiveMessageEvents.MODIFY_GAME.invoker().modifyReceivedGameMessage(Component.literal(raw), true);
	}

	private static void tick(Minecraft mc) {
		if (waitTicks > 0) {
			waitTicks--;
			return;
		}
		try {
			switch (step++) {
				case 0 -> logic();
				case 1 -> chatTests();
				case 2 -> {
					mc.setScreenAndShow(ConfigScreens.create(null));
					waitTicks = 10;
				}
				case 3 -> {
					check("classic settings screen opens", mc.gui.screen() != null
							&& mc.gui.screen().getClass().getName().contains("yacl"), String.valueOf(mc.gui.screen()));
					mc.setScreenAndShow(new com.sbrat.config.ui.SettingsScreen(null));
					waitTicks = 5;
				}
				case 4 -> {
					// Render every category (scrolled to the bottom) once.
					if (mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s && settingsCat < s.categoryCount()) {
						if (Boolean.getBoolean("sbrat.screenshots") && settingsCat > 0) shot(mc, "settings-" + (settingsCat - 1));
						s.showCategory(settingsCat++);
						step--;
						waitTicks = 3;
						return;
					}
					check("new settings renders every category", mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen
							&& settingsCat == 7, "categories shown " + settingsCat + ", screen " + mc.gui.screen());
					if (mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s) s.searchFor("tip");
					waitTicks = 3;
				}
				case 5 -> {
					check("settings search finds auto tip", mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s
							&& s.settingRowCount() >= 3, String.valueOf(mc.gui.screen()));
					com.sbrat.config.ui.Setting.StringList list = null;
					for (var c : com.sbrat.config.ui.SettingsRegistry.categories())
						for (var sec : c.sections())
							for (var st : sec.settings())
								if (list == null && st instanceof com.sbrat.config.ui.Setting.StringList l) list = l;
					mc.setScreenAndShow(new com.sbrat.config.ui.ListEditScreen(mc.gui.screen(), list));
					waitTicks = 5;
				}
				case 6 -> {
					check("list editor opens", mc.gui.screen() instanceof com.sbrat.config.ui.ListEditScreen, String.valueOf(mc.gui.screen()));
					mc.setScreenAndShow(new HudEditorScreen(null));
					waitTicks = 10;
				}
				case 7 -> {
					if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "hud-editor");
					check("HUD editor opens", mc.gui.screen() instanceof HudEditorScreen, String.valueOf(mc.gui.screen()));
					mc.setScreenAndShow(null);
					Prices.refreshAll();
					ItemRepo.refresh();
					priceWaitStart = System.currentTimeMillis();
				}
				case 8 -> {
					boolean loaded = Prices.bazaarCount() > 0 && Prices.binCount() > 0 && ItemRepo.count() > 0;
					if (!loaded && System.currentTimeMillis() - priceWaitStart < 45_000) {
						step--;
						waitTicks = 20;
						return;
					}
					priceTests(mc);
					Leveling.load();
					priceWaitStart = System.currentTimeMillis();
				}
				case 9 -> {
					if (!Leveling.ready() && System.currentTimeMillis() - priceWaitStart < 30_000) {
						step--;
						waitTicks = 10;
						return;
					}
					pvTests(mc);
					waitTicks = 10;
				}
				case 10 -> {
					if (mc.gui.screen() instanceof ProfileViewerScreen pv && pvTab < ProfileViewerScreen.tabCount()) {
						pv.showTab(pvTab++);
						step--;
						waitTicks = 4;
						return;
					}
					check("profile viewer renders every tab", mc.gui.screen() instanceof ProfileViewerScreen,
							"tabs shown: " + pvTab + ", screen " + mc.gui.screen());
					mc.setScreenAndShow(new ProfileViewerScreen("Notch"));
					waitTicks = 20;
				}
				case 11 -> {
					check("profile viewer without key opens", mc.gui.screen() instanceof ProfileViewerScreen, String.valueOf(mc.gui.screen()));
					mc.setScreenAndShow(null);
				}
				default -> finish(mc);
			}
		} catch (Throwable t) {
			check("step " + (step - 1), false, t.toString());
			SkyTools.LOGGER.error("Self-test step failed", t);
		}
	}

	private static void logic() {
		check("calc", () -> Calc.eval("1.5m*2+20k") == 3_020_000);
		check("calc parens", () -> Calc.eval("(2+3)^2 - 5") == 20);
		check("roman", () -> Numbers.roman("XIV") == 14 && Numbers.roman("L") == 50);
		check("parse", () -> Numbers.parse("1.2k") == 1200 && Numbers.parse("3,456") == 3456);
		check("coins", () -> Numbers.coins(1_234_567).equals("1.23M"));
		check("coins K/B/T", () -> Numbers.coins(950).equals("950") && Numbers.coins(12_345).equals("12.3K")
				&& Numbers.coins(4_560_000_000d).equals("4.56B") && Numbers.coins(2.5e12).equals("2.5T"));
		check("parse suffix", () -> Numbers.parse("1.5B") == 1.5e9 && Numbers.parse("12.3k") == 12_300);
		newFeatureTests();
		check("update isNewer", () -> com.sbrat.feature.misc.UpdateChecker.isNewer("0.2.0", "0.1.0")
				&& com.sbrat.feature.misc.UpdateChecker.isNewer("v1.0.0", "0.9.9")
				&& com.sbrat.feature.misc.UpdateChecker.isNewer("1.2.3", "1.2.0")
				&& !com.sbrat.feature.misc.UpdateChecker.isNewer("0.1.0", "0.1.0")
				&& !com.sbrat.feature.misc.UpdateChecker.isNewer("0.1.0", "0.2.0")
				&& !com.sbrat.feature.misc.UpdateChecker.isNewer("1.0.0-beta", "1.0.0"));

		check("skyblock epoch = Early Spring 1st Y1", () -> {
			var d = com.sbrat.feature.calendar.SkyblockTime.at(com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS);
			return d.year() == 1 && d.month() == 0 && d.day() == 1 && d.hour() == 0 && d.dateString().equals("Early Spring 1st, Year 1");
		});
		check("skyblock day/month/year rollover", () -> {
			var day2 = com.sbrat.feature.calendar.SkyblockTime.at(com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS + com.sbrat.feature.calendar.SkyblockTime.DAY_MS);
			var month2 = com.sbrat.feature.calendar.SkyblockTime.at(com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS + com.sbrat.feature.calendar.SkyblockTime.MONTH_MS);
			var year2 = com.sbrat.feature.calendar.SkyblockTime.at(com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS + com.sbrat.feature.calendar.SkyblockTime.YEAR_MS);
			return day2.day() == 2 && month2.month() == 1 && month2.day() == 1 && year2.year() == 2 && year2.month() == 0;
		});
		check("skyblock ordinals", () -> com.sbrat.feature.calendar.SkyblockTime.ordinal(1).equals("1st")
				&& com.sbrat.feature.calendar.SkyblockTime.ordinal(22).equals("22nd")
				&& com.sbrat.feature.calendar.SkyblockTime.ordinal(11).equals("11th")
				&& com.sbrat.feature.calendar.SkyblockTime.ordinal(3).equals("3rd"));
		check("skyblock next occurrence is future", () -> com.sbrat.feature.calendar.SkyblockTime.realMillisUntilNext(0, 1) > 0);
		check("remove matches keeps styles", () -> {
			Component c = Component.literal("§8[§9287§8] ").append(Component.literal("§b[MVP+] Steve§f: hi"));
			Component cut = Text.removeMatches(c, Pattern.compile("^(?:§.)*\\[(?:§.)*\\d+(?:§.)*](?:§.)* "));
			return Text.strip(cut).equals("[MVP+] Steve: hi");
		});

		CompoundTag pet = new CompoundTag();
		pet.putString("id", "PET");
		pet.putString("petInfo", "{\"type\":\"ENDER_DRAGON\",\"tier\":\"LEGENDARY\"}");
		check("pet price id", () -> SkyblockItems.priceId(pet).equals("ENDER_DRAGON;4"));

		CompoundTag book = new CompoundTag();
		book.putString("id", "ENCHANTED_BOOK");
		CompoundTag ench = new CompoundTag();
		ench.putInt("sharpness", 7);
		book.put("enchantments", ench);
		check("book price id", () -> SkyblockItems.priceId(book).equals("ENCHANTMENT_SHARPNESS_7"));

		CompoundTag rune = new CompoundTag();
		rune.putString("id", "RUNE");
		CompoundTag runes = new CompoundTag();
		runes.putInt("ZAP", 3);
		rune.put("runes", runes);
		check("rune price id", () -> SkyblockItems.priceId(rune).equals("RUNE_ZAP_3"));
	}

	/** Dev only (-Dsbrat.screenshots=true): saves a screenshot to run/screenshots/ for checking the look. */
	private static void shot(Minecraft mc, String name) {
		SkyTools.LOGGER.info("Self-test screenshot: {}", name);
		net.minecraft.client.Screenshot.grab(mc, true);
	}

	/** 0.2.0 features: commissions, scoreboard money, auction tax, autotip waves, chat channels, cooldowns, settings. */
	private static void newFeatureTests() {
		check("commissions parse", () -> {
			var list = com.sbrat.feature.mining.Commissions.parse(java.util.List.of("Commissions:",
					"Mithril Miner: 45%", "Goblin Slayer: DONE", "Royal Mines Titanium: 3/10", "garbage line"));
			return list.size() == 3 && Math.abs(list.get(0).fraction() - 0.45) < 1e-9 && list.get(1).done()
					&& Math.abs(list.get(2).fraction() - 0.3) < 1e-9;
		});
		check("scoreboard compact money keeps color", () -> {
			net.minecraft.network.chat.Component line = net.minecraft.network.chat.Component.literal("Purse: ")
					.append(net.minecraft.network.chat.Component.literal("12,345,678").withStyle(net.minecraft.ChatFormatting.GOLD))
					.append(net.minecraft.network.chat.Component.literal(" (+5)").withStyle(net.minecraft.ChatFormatting.YELLOW));
			net.minecraft.network.chat.Component out = com.sbrat.feature.hud.ScoreboardHud.compactNumbers(line);
			boolean[] goldNumber = {false};
			out.visit((style, text) -> {
				if (text.contains("12.35M") && style.getColor() != null
						&& style.getColor().getValue() == 0xFFAA00) goldNumber[0] = true;
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			return out.getString().equals("Purse: 12.35M (+5)") && goldNumber[0];
		});
		check("scoreboard small numbers untouched", () -> com.sbrat.feature.hud.ScoreboardHud.compactNumbers(
				net.minecraft.network.chat.Component.literal("Bits: 4,500")).getString().equals("Bits: 4,500"));
		check("AH tax tiers", () -> Math.abs(com.sbrat.data.AuctionStats.afterTax(500_000) - 495_000) < 1
				&& Math.abs(com.sbrat.data.AuctionStats.afterTax(5_000_000) - 4_900_000) < 1
				&& Math.abs(com.sbrat.data.AuctionStats.afterTax(50_000_000) - 48_500_000) < 1
				&& Math.abs(com.sbrat.data.AuctionStats.afterTax(200_000_000) - 193_000_000) < 1);
		check("coflnet stats parse", () -> {
			var s = com.sbrat.data.AuctionStats.parse("{\"min\":1,\"max\":9,\"median\":5000000,\"mean\":4,\"mode\":3,\"volume\":42}",
					"{\"lowest\":4900000,\"secondLowest\":5100000}", 1L);
			return s.median() == 5_000_000 && s.volume() == 42 && s.secondLowest() == 5_100_000;
		});
		check("coflnet stats bad bin json", () -> Double.isNaN(com.sbrat.data.AuctionStats.parse("{\"median\":5}", "oops", 1L).lowest()));
		long wave = 15 * 60_000L;
		long base = (1_800_000_000_000L / wave) * wave;
		check("autotip next wave after join", () -> com.sbrat.feature.misc.AutoTip.nextTipAfter(base + 450_000, 15, true) == base + wave + 30_000);
		check("autotip every wave", () -> com.sbrat.feature.misc.AutoTip.nextTipAfter(base + 30_000, 15, true) == base + wave + 30_000);
		check("autotip 30 min skips a wave", () -> com.sbrat.feature.misc.AutoTip.nextTipAfter(base + 30_000, 30, true) == base + 2 * wave + 30_000);
		check("autotip unaligned", () -> com.sbrat.feature.misc.AutoTip.nextTipAfter(base + 1234, 20, false) == base + 1234 + 20 * 60_000L);
		check("chat channel names", () -> com.sbrat.feature.chat.ChatChannels.fromServerName("PARTY") == com.sbrat.feature.chat.ChatChannels.Channel.PARTY
				&& com.sbrat.feature.chat.ChatChannels.fromServerName("SKYBLOCK CO-OP") == com.sbrat.feature.chat.ChatChannels.Channel.COOP
				&& com.sbrat.feature.chat.ChatChannels.fromServerName("ALL") == com.sbrat.feature.chat.ChatChannels.Channel.ALL);
		check("chat channel tags", () -> com.sbrat.feature.chat.ChatChannels.tagColor("Party > [MVP+] Bob: hi") == com.sbrat.feature.chat.ChatChannels.Channel.PARTY.color
				&& com.sbrat.feature.chat.ChatChannels.tagColor("Guild > Bob: hi") == com.sbrat.feature.chat.ChatChannels.Channel.GUILD.color
				&& com.sbrat.feature.chat.ChatChannels.tagColor("[287] Bob: hi") == 0);
		check("cooldown tracking", () -> {
			com.sbrat.feature.item.AbilityCooldowns.putForTest("pickaxe", "Mining Speed Boost", 120);
			var all = com.sbrat.feature.item.AbilityCooldowns.all();
			boolean ok = all.size() == 1 && all.get(0).name().equals("Mining Speed Boost") && all.get(0).secondsLeft() > 100;
			com.sbrat.feature.item.AbilityCooldowns.clear();
			return ok;
		});
		check("settings registry", () -> {
			var cats = com.sbrat.config.ui.SettingsRegistry.categories();
			int settings = 0;
			for (var c : cats) for (var s : c.sections()) settings += s.settings().size();
			return cats.size() == 7 && settings > 90;
		});
		check("settings toggle round trip", () -> {
			for (var c : com.sbrat.config.ui.SettingsRegistry.categories())
				for (var s : c.sections())
					for (var st : s.settings())
						if (st instanceof com.sbrat.config.ui.Setting.Toggle t && t.name.equals("Bazaar details")) {
							boolean before = t.get();
							t.flip();
							boolean flipped = t.get() != before && SkyToolsConfig.get().items.bazaarInfo == !before;
							t.flip();
							return flipped && t.get() == before;
						}
			return false;
		});
	}

	private static void chatTests() {
		SkyblockState.overrideForSelfTest("Hub");
		SkyToolsConfig c = SkyToolsConfig.get();

		check("filter: watchdog hidden", () -> chat("Watchdog has banned 1,234 players in the last 7 days.") == null);
		check("filter: lobby join hidden", () -> chat("§b[MVP§c+§b] Steve§6 joined the lobby!") == null);
		check("filter: blocks in the way hidden", () -> chat("§cThere are blocks in the way!") == null);
		check("filter: ability damage hidden", () -> chat("§7Your Implosion hit §c3 §7enemies for §c1,234,567 §7damage.") == null);
		check("filter: player chat kept", () -> chat("[287] [MVP+] Steve: hello") != null);

		boolean oldLevel = c.chat.hideSkyblockLevel;
		c.chat.hideSkyblockLevel = true;
		check("hide SkyBlock level", () -> {
			Component out = chat("§8[§9287§8] §b[MVP§c+§b] Steve§f: hello");
			return out != null && Text.strip(out).equals("[MVP+] Steve: hello");
		});
		c.chat.hideSkyblockLevel = oldLevel;

		c.chat.chatRules = new ArrayList<>(List.of("^Secret word (\\w+)$ => replace: &aThe word was $1", "^Hide me please$ => hide"));
		SkyToolsConfig.save();
		check("chat rule replace", () -> {
			Component out = chat("Secret word banana");
			return out != null && Text.strip(out).equals("The word was banana");
		});
		check("chat rule hide", () -> chat("Hide me please") == null);
		c.chat.chatRules = new ArrayList<>();
		SkyToolsConfig.save();

		check("copy fromStyle round-trip", () -> "hi there".equals(com.sbrat.feature.chat.CopyChat.fromStyle(
				net.minecraft.network.chat.Style.EMPTY.withInsertion("hi there")))
				&& com.sbrat.feature.chat.CopyChat.fromStyle(net.minecraft.network.chat.Style.EMPTY) == null);
		check("copy tag sets insertion", () -> "full message".equals(com.sbrat.feature.chat.CopyChat.tag(
				net.minecraft.network.chat.Component.literal("x"), "full message").getStyle().getInsertion()));

		check("hud scale default 1", () -> com.sbrat.core.HudManager.scaleOf("status") == 1f);
		com.sbrat.core.HudWidget status = com.sbrat.core.HudManager.widgets().stream()
				.filter(w -> w.id.equals("status")).findFirst().orElse(null);
		check("hud scale nudges and clamps", () -> {
			if (status == null) return false;
			com.sbrat.core.HudManager.nudgeScale(status, 1);
			boolean up = com.sbrat.core.HudManager.scaleOf("status") == 1.1f;
			for (int i = 0; i < 20; i++) com.sbrat.core.HudManager.nudgeScale(status, 1);
			boolean capped = com.sbrat.core.HudManager.scaleOf("status") == 2f;
			SkyToolsConfig.get().hudScales.clear();
			return up && capped;
		});

		check("alias f7", () -> ClientSendMessageEvents.MODIFY_COMMAND.invoker().modifySendCommandMessage("f7")
				.equals("joininstance catacombs_floor_seven"));
		check("alias pt", () -> ClientSendMessageEvents.MODIFY_COMMAND.invoker().modifySendCommandMessage("pt Bob")
				.equals("party transfer Bob"));
		check("non-alias untouched", () -> ClientSendMessageEvents.MODIFY_COMMAND.invoker().modifySendCommandMessage("warp hub")
				.equals("warp hub"));

		boolean oldHide = c.hud.hideActionBarStats;
		c.hud.hideActionBarStats = true;
		check("action bar stats removed", () -> {
			Component out = actionBar("§c1,234/2,000❤     §a567§a❈ Defense     §b300/400✎ Mana");
			return Text.strip(out).trim().isEmpty();
		});
		check("action bar keeps other text", () -> {
			Component out = actionBar("§c1,234/2,000❤     §3+12.5 Farming (1,234/5,000)     §b300/400✎ Mana");
			return Text.strip(out).contains("+12.5 Farming (1,234/5,000)") && !Text.strip(out).contains("❤");
		});
		c.hud.hideActionBarStats = oldHide;
	}

	private static void priceTests(Minecraft mc) {
		check("bazaar loaded", Prices.bazaarCount() > 1000, Prices.bazaarCount() + " products");
		check("lowest BIN loaded", Prices.binCount() > 1000, Prices.binCount() + " items");
		check("item list loaded", ItemRepo.count() > 3000, ItemRepo.count() + " items");
		check("bazaar price", Prices.bazaar("ENCHANTED_DIAMOND") != null, "");
		check("item search", () -> !ItemRepo.search("hyperion", 3).isEmpty()
				&& ItemRepo.search("hyperion", 3).get(0).id().equals("HYPERION"));

		List<Component> lines = new ArrayList<>();
		PriceTooltip.appendPrices("ENCHANTED_DIAMOND", "ENCHANTED_DIAMOND", 64, List::of, lines);
		String joined = String.join(" | ", lines.stream().map(Text::strip).toList());
		check("price tooltip", joined.contains("Bazaar Buy:") && joined.contains("for 64") && joined.contains("NPC Sell:"), joined);

		List<Component> ah = new ArrayList<>();
		double bin = Prices.lowestBin("HYPERION");
		SkyblockState.overrideForSelfTest("Hub");
		PriceTooltip.appendPrices("HYPERION", "HYPERION", 1, () -> List.of("Buy it now: " + Numbers.full(bin * 0.9) + " coins"), ah);
		String ahJoined = String.join(" | ", ah.stream().map(Text::strip).toList());
		check("lowest BIN tooltip", ahJoined.contains("Lowest BIN:"), ahJoined);
	}

	private static String legacyBlob() throws java.io.IOException {
		CompoundTag hyperion = new CompoundTag();
		hyperion.putShort("id", (short) 267);
		hyperion.putByte("Count", (byte) 1);
		hyperion.putShort("Damage", (short) 0);
		CompoundTag tag = new CompoundTag();
		CompoundTag display = new CompoundTag();
		display.putString("Name", "§6Hyperion");
		net.minecraft.nbt.ListTag lore = new net.minecraft.nbt.ListTag();
		lore.add(net.minecraft.nbt.StringTag.valueOf("§7Damage: §c+260"));
		display.put("Lore", lore);
		tag.put("display", display);
		CompoundTag extra = new CompoundTag();
		extra.putString("id", "HYPERION");
		tag.put("ExtraAttributes", extra);
		hyperion.put("tag", tag);
		net.minecraft.nbt.ListTag items = new net.minecraft.nbt.ListTag();
		items.add(hyperion);
		items.add(new CompoundTag());
		CompoundTag root = new CompoundTag();
		root.put("i", items);
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		net.minecraft.nbt.NbtIo.writeCompressed(root, out);
		return java.util.Base64.getEncoder().encodeToString(out.toByteArray());
	}

	private static void pvTests(Minecraft mc) throws Exception {
		check("level tables loaded", Leveling.ready(), "");
		check("farming 50", () -> Leveling.skill("FARMING", 55_172_425).level() == 50);
		check("catacombs 50", () -> Leveling.catacombs(569_809_640).level() == 50);
		check("catacombs 0", () -> Leveling.catacombs(10).level() == 0);
		check("slayer zombie 9", () -> Leveling.slayer("zombie", 1_000_000).level() == 9);
		check("pet level 1 at 0 xp", () -> Leveling.pet("ENDER_DRAGON", "LEGENDARY", 0).level() == 1);
		check("legendary pet 100", () -> Leveling.pet("ENDER_DRAGON", "LEGENDARY", 25_353_230).level() == 100);
		check("golden dragon past 100", () -> Leveling.pet("GOLDEN_DRAGON", "LEGENDARY", 30_000_000).level() == 102);

		check("legacy material skull", () -> LegacyItems.material("SKULL_ITEM", 3) == net.minecraft.world.item.Items.PLAYER_HEAD);
		check("legacy material glass", () -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(LegacyItems.material("STAINED_GLASS_PANE", 14)).getPath().equals("red_stained_glass_pane"));
		check("legacy material wood sword", () -> LegacyItems.material("WOOD_SWORD", 0) == net.minecraft.world.item.Items.WOODEN_SWORD);
		check("legacy material lapis", () -> LegacyItems.material("INK_SACK", 4) == net.minecraft.world.item.Items.LAPIS_LAZULI);

		String blob = legacyBlob();
		check("decode inventory blob", () -> {
			var list = LegacyItems.decode(blob);
			return list.size() == 2 && list.get(0).getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes")
					.getStringOr("id", "").equals("HYPERION") && list.get(1).isEmpty();
		});

		check("api key format", () -> ApiKey.looksValid("01234567-89ab-cdef-0123-456789abcdef") && !ApiKey.looksValid("hello"));
		check("key never sent elsewhere", () -> {
			try {
				Http.getWithHypixelKey(java.net.URI.create("https://example.com/"), "01234567-89ab-cdef-0123-456789abcdef").join();
				return false;
			} catch (java.util.concurrent.CompletionException e) {
				return e.getCause() instanceof IllegalArgumentException;
			}
		});

		String uuid = "0123456789abcdef0123456789abcdef";
		String json = """
				{"success":true,"profiles":[{"profile_id":"p1","cute_name":"Apple","selected":true,"game_mode":"ironman",
				 "banking":{"balance":1500000},
				 "members":{"UUID":{
				   "player_data":{"experience":{"SKILL_FARMING":55172425,"SKILL_MINING":1000}},
				   "currencies":{"coin_purse":12345.6,"essence":{"WITHER":{"current":500}}},
				   "leveling":{"experience":28750},"fairy_soul":{"total_collected":200},
				   "profile":{"first_join":1600000000000},
				   "dungeons":{"dungeon_types":{"catacombs":{"experience":569809640,"tier_completions":{"0":1,"7":12,"total":13}},
				     "master_catacombs":{"tier_completions":{"7":3}}},"player_classes":{"mage":{"experience":1000}},
				     "selected_dungeon_class":"mage","secrets":1234},
				   "slayer":{"slayer_bosses":{"zombie":{"xp":1000000,"boss_kills_tier_4":10}}},
				   "pets_data":{"pets":[{"type":"GOLDEN_DRAGON","tier":"LEGENDARY","exp":30000000,"active":true,"heldItem":"PET_ITEM_TIER_BOOST","candyUsed":0},
				     {"type":"BEE","tier":"RARE","exp":100,"active":false}]},
				   "accessory_bag_storage":{"highest_magical_power":1234,"selected_power":"silky"},
				   "inventory":{"inv_contents":{"type":0,"data":"BLOB"},"inv_armor":{"type":0,"data":"BLOB"},
				     "ender_chest_contents":{"type":0,"data":"BLOB"},"wardrobe_contents":{"type":0,"data":"BLOB"},
				     "wardrobe_equipped_slot":1,"personal_vault_contents":{"type":0,"data":"BLOB"},
				     "bag_contents":{"talisman_bag":{"type":0,"data":"BLOB"}},
				     "backpack_contents":{"0":{"type":0,"data":"BLOB"}},"backpack_icons":{"0":{"type":0,"data":"BLOB"}},
				     "sacks_counts":{"ENCHANTED_DIAMOND":10}}}}}]}
				""".replace("UUID", uuid).replace("BLOB", blob);
		var root = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
		var profiles = ProfileData.parseAll(root, uuid);
		check("profile parsed", profiles.size() == 1, "count " + profiles.size());
		if (profiles.isEmpty()) return;
		ProfileData p = profiles.get(0);
		check("profile fields", p.cuteName.equals("Apple") && p.gameMode.equals("ironman") && p.purse > 12345 && p.bank == 1_500_000
				&& p.fairySouls == 200 && p.magicalPower == 1234 && p.selectedClass.equals("mage") && p.secrets == 1234,
				p.cuteName + " " + p.gameMode + " " + p.purse + " " + p.bank);
		check("profile inventories", p.apiInventoryEnabled && p.inventory.size() == 2 && p.backpacks.size() == 1
				&& p.backpackIcons.size() == 1 && p.sacks.get("ENCHANTED_DIAMOND") == 10, "");
		check("profile pets sorted", p.pets.size() == 2 && p.pets.get(0).active(), "");
		check("profile completions", p.floorCompletions.get("7") == 12 && !p.floorCompletions.containsKey("total"), "");
		check("net worth", p.estimatedNetWorth() > 1_500_000 + 12_345 + Prices.lowestBin("HYPERION"),
				Numbers.coins(p.estimatedNetWorth()));

		check("scamguard flags external link", () -> ScamGuard.reason("check out freecoinz.ml/claim for free coins") != null);
		check("scamguard flags bait phrase", () -> ScamGuard.reason("I will double your coins just trust me") != null);
		check("scamguard ignores normal chat", () -> ScamGuard.reason("anyone selling a hyperion cheap?") == null);
		check("scamguard allows hypixel link", () -> ScamGuard.reason("read wiki.hypixel.net/Hyperion") == null);

		SkyToolsConfig.get().profileViewer.backendUrl = "https://sb-rat-backend.example.workers.dev/";
		check("backend url trims slash", () -> Backend.url().equals("https://sb-rat-backend.example.workers.dev") && Backend.configured());
		SkyToolsConfig.get().profileViewer.backendUrl = "";
		check("backend rejects non-https", () -> {
			try {
				Http.getFromBackend(java.net.URI.create("http://evil.example/v1/profiles?uuid=" + uuid)).join();
				return false;
			} catch (java.util.concurrent.CompletionException e) {
				return e.getCause() instanceof IllegalArgumentException;
			}
		});

		mc.setScreenAndShow(ProfileViewerScreen.preloaded(new ProfileApi.Result("TestPlayer", uuid, profiles)));
	}

	private static void finish(Minecraft mc) {
		results.add(0, (failures == 0 ? "ALL PASSED" : failures + " FAILED") + " (" + (results.size()) + " checks)");
		try {
			Files.write(FabricLoader.getInstance().getGameDir().resolve("sbrat-selftest.txt"), results);
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not write self-test results", e);
		}
		for (String r : results) SkyTools.LOGGER.info("[selftest] {}", r);
		mc.stop();
	}
}
