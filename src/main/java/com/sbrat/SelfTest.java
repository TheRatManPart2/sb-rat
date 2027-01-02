package com.sbrat;

import com.sbrat.compat.Keys;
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
import net.minecraft.core.BlockPos;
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
public final class SelfTest implements Runnable {
	private static final List<String> results = new ArrayList<>();
	private static int failures;
	private static int step;
	private static int waitTicks = 100;
	private static long priceWaitStart;
	private static int pvTab;
	private static int settingsCat;
	private static int wpStep;

	/** Created by Fabric for the "sbrat:selftest" entrypoint (development builds only). */
	public SelfTest() {}

	/** Starts the self-test once the game has loaded. Only called with -Dsbrat.selftest=true. */
	@Override
	public void run() {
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
			SkyTools.LOGGER.error("Self-test check '{}' threw", name, t);
			check(name, false, t.toString());
		}
	}

	/** A test item: vanilla item id, display name ("" = none), count, enchantment glint. */
	private static com.sbrat.feature.solver.ContainerSolver.Cell st(String id, String name, int count, boolean glint) {
		return com.sbrat.feature.solver.ContainerSolver.Cell.test(id, name, count, glint, java.util.List.of());
	}

	/** Feeds a message through Fabric's events in the same order the game does: ALLOW_GAME, then MODIFY_GAME. */
	private static Component chat(String raw) {
		Component message = Component.literal(raw);
		if (!ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(message, false)) return null;
		return ClientReceiveMessageEvents.MODIFY_GAME.invoker().modifyReceivedGameMessage(message, false);
	}

	/** The opposite order, to prove filtering still works if a Fabric version ever swaps them. */
	private static Component chatModifyFirst(String raw) {
		Component message = Component.literal(raw);
		Component modified = ClientReceiveMessageEvents.MODIFY_GAME.invoker().modifyReceivedGameMessage(message, false);
		return ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(modified, false) ? modified : null;
	}

	private static Component actionBar(String raw) {
		Component message = Component.literal(raw);
		ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(message, true);
		return ClientReceiveMessageEvents.MODIFY_GAME.invoker().modifyReceivedGameMessage(message, true);
	}

	private static int iconStep;

	private static void tick(Minecraft mc) {
		if (waitTicks > 0) {
			waitTicks--;
			return;
		}
		try {
			switch (step++) {
				case 0 -> logic();
				case 1 -> chatTests();
				case 2 -> waitTicks = 2;
				case 3 -> {
					boolean classicGone;
					try {
						Class.forName("com.sbrat.config.ConfigScreens");
						classicGone = false;
					} catch (ClassNotFoundException e) {
						classicGone = true;
					}
					check("classic settings screen removed", classicGone, "");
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
							&& settingsCat == 12, "categories shown " + settingsCat + ", screen " + mc.gui.screen());
					if (mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s) {
						// jump to the last section of the category with the most sections, like clicking it in the sidebar
						var cats = com.sbrat.config.ui.SettingsRegistry.categories();
						int best = 0;
						for (int i = 1; i < cats.size(); i++) if (cats.get(i).sections().size() > cats.get(best).sections().size()) best = i;
						int last = cats.get(best).sections().size() - 1;
						s.showSection(best, last);
						check("settings sidebar jumps to a section", s.shownSection() == last, "shown " + s.shownSection() + ", wanted " + last);
						s.searchFor("slayer miniboss");
						String opened = s.openPicked();
						check("settings search goes to a setting", opened.toLowerCase(java.util.Locale.ROOT).contains("miniboss"), "opened \"" + opened + "\"");
						s.searchFor("tip");
					}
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
					com.sbrat.core.ChatWaypoints.onChat("Party > [MVP+] Bob: x: 10, y: 70, z: -5 Inquisitor here!");
					mc.setScreenAndShow(new com.sbrat.core.WaypointsScreen(null));
					waitTicks = 5;
				}
				case 7 -> {
					if (wpStep == 0) {
						check("waypoints screen chat tab renders", mc.gui.screen() instanceof com.sbrat.core.WaypointsScreen ws
								&& ws.tab() == 0, String.valueOf(mc.gui.screen()));
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "waypoints-chat");
						if (mc.gui.screen() instanceof com.sbrat.core.WaypointsScreen ws) ws.showTab(1);
						wpStep = 1;
						step--;
						waitTicks = 4;
						return;
					}
					if (wpStep == 1) {
						check("waypoints screen saved tab renders", mc.gui.screen() instanceof com.sbrat.core.WaypointsScreen ws
								&& ws.tab() == 1, String.valueOf(mc.gui.screen()));
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "waypoints-saved");
						if (mc.gui.screen() instanceof com.sbrat.core.WaypointsScreen ws) ws.showTab(0);
						com.sbrat.core.ChatWaypoints.clear();
						com.sbrat.feature.party.Party.read(Component.literal("Party Members (3)"), "Party Members (3)");
						for (String l : new String[]{"Party Leader: [MVP+] Bob ●", "Party Members: Carl ● [VIP] Dave ●"})
							com.sbrat.feature.party.Party.read(Component.literal(l), l);
						mc.setScreenAndShow(new com.sbrat.feature.party.PartyPanelScreen(null));
						wpStep = 2;
						step--;
						waitTicks = 5;
						return;
					}
					if (wpStep == 2) {
						check("party panel renders", mc.gui.screen() instanceof com.sbrat.feature.party.PartyPanelScreen
								&& com.sbrat.feature.party.Party.members().size() == 3, String.valueOf(mc.gui.screen()));
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "party-panel");
						com.sbrat.feature.party.Party.resetForTest();
						mc.setScreenAndShow(new com.sbrat.feature.item.QuickNavEditScreen(null, 1));
						wpStep = 3;
						step--;
						waitTicks = 5;
						return;
					}
					if (wpStep == 3) {
						check("inventory button editor renders", mc.gui.screen() instanceof com.sbrat.feature.item.QuickNavEditScreen, String.valueOf(mc.gui.screen()));
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "inventory-buttons");
						if (mc.gui.screen() instanceof com.sbrat.feature.item.QuickNavEditScreen q && iconStep < 2) { // then its two pickers
							q.showPicker(iconStep++ == 0 ? "sword" : null);
							step--;
							waitTicks = 5;
							return;
						}
						mc.setScreenAndShow(new com.sbrat.feature.item.ItemCustomiseScreen(null));
						wpStep = 4;
						step--;
						waitTicks = 5;
						return;
					}
					if (wpStep == 4) {
						check("item customise screen renders", mc.gui.screen() instanceof com.sbrat.feature.item.ItemCustomiseScreen, String.valueOf(mc.gui.screen()));
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "customise-items");
						mc.setScreenAndShow(new HudEditorScreen(null));
						wpStep = 5;
						step--;
						waitTicks = 10;
						return;
					}
					if (wpStep == 5) {
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "hud-editor");
						check("HUD editor opens", mc.gui.screen() instanceof HudEditorScreen, String.valueOf(mc.gui.screen()));
						var bag = new SkyToolsConfig.AccessoryBag();
						bag.count = 1;
						bag.pages.put(1, java.util.stream.Stream.of("SPEED_RING", "BAT_TALISMAN", "SEA_CREATURE_RING", "HEGEMONY_ARTIFACT", "FEATHER_TALISMAN")
								.map(id -> com.sbrat.feature.item.Accessories.Owned.plain(id, false).save()).toList());
						SkyToolsConfig.get().items.accessoryBags.put(com.sbrat.util.Profile.name(), bag);
						mc.setScreenAndShow(new com.sbrat.feature.money.MoneyScreen(null, com.sbrat.feature.money.MoneyScreen.Tab.FLIPS));
						wpStep = 6;
						step--;
						waitTicks = 400; // prices, and some auction sales
						return;
					}
					if (mc.gui.screen() instanceof com.sbrat.feature.money.MoneyScreen ms) {
						var tabs = com.sbrat.feature.money.MoneyScreen.Tab.values();
						check("money screen renders: " + ms.tab(), () -> ms.tab() == tabs[wpStep - 6]);
						if (Boolean.getBoolean("sbrat.screenshots")) shot(mc, "money-" + ms.tab());
						if (wpStep == 6) { // the item list has loaded by now
							com.sbrat.feature.money.PriceAlerts.add("Hyperion", false, 5e8);
							com.sbrat.feature.money.PriceAlerts.add("Enchanted Diamond", true, 2000);
						}
						if (++wpStep - 6 < tabs.length) {
							ms.show(tabs[wpStep - 6]);
							step--;
							waitTicks = 10;
							return;
						}
						SkyToolsConfig.get().items.accessoryBags.clear();
						SkyToolsConfig.get().items.priceAlertList.clear();
					}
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
		// One jar runs on several Minecraft versions: every version-dependent lookup must have found its target.
		String compatMissing = com.sbrat.compat.Compat.missing();
		check("compat lookups all found", compatMissing == null, String.valueOf(compatMissing));
		check("key codes read from Minecraft", Keys.KEY_ESCAPE >= 0 && Keys.KEY_ESCAPE != Keys.KEY_RETURN, "escape=" + Keys.KEY_ESCAPE);
		check("sidebar with Hypixel's hidden junk codes", () -> {
			// Real lines from an F5 run: Hypixel hides "§" + a non-colour letter inside each line.
			String floorLine = com.sbrat.util.SkyblockState.plainLine(" §cThe Catac§vombs §7(F5)");
			String dateLine = com.sbrat.util.SkyblockState.plainLine("§712/06/26 §8m97§zA 506,-592");
			return com.sbrat.util.SkyblockState.floorIn(floorLine).equals("F5")
					&& com.sbrat.util.SkyblockState.isLocationLine(floorLine)
					&& com.sbrat.util.SkyblockState.serverIn(dateLine).equals("m97A")
					&& com.sbrat.util.SkyblockState.plainLine("Cleared: 67% §q(140)").equals("Cleared: 67% (140)")
					&& com.sbrat.util.SkyblockState.plainLine("§y").isEmpty()
					&& com.sbrat.feature.hud.ScoreboardHud.isFooter("§ewww.hypixel.ne§gt")
					&& com.sbrat.util.Text.strip("a§").equals("a") && com.sbrat.util.Text.strip("§aGreen").equals("Green");
		});
		check("calc", () -> Calc.eval("1.5m*2+20k") == 3_020_000);
		check("calc parens", () -> Calc.eval("(2+3)^2 - 5") == 20);
		check("roman", () -> Numbers.roman("XIV") == 14 && Numbers.roman("L") == 50);
		check("parse", () -> Numbers.parse("1.2k") == 1200 && Numbers.parse("3,456") == 3456);
		check("coins", () -> Numbers.coins(1_234_567).equals("1.23M"));
		check("coins K/B/T", () -> Numbers.coins(950).equals("950") && Numbers.coins(12_345).equals("12.3K")
				&& Numbers.coins(4_560_000_000d).equals("4.56B") && Numbers.coins(2.5e12).equals("2.5T"));
		check("parse suffix", () -> Numbers.parse("1.5B") == 1.5e9 && Numbers.parse("12.3k") == 12_300);
		newFeatureTests();
		check("update isNewer", () -> com.sbrat.feature.misc.UpdateChecker.isNewer("0.2.0", "0.1.0") && com.sbrat.feature.misc.UpdateChecker.isNewer("0.20.10", "0.20.9")
				&& com.sbrat.feature.misc.UpdateChecker.isNewer("v1.0.0", "0.9.9") && com.sbrat.feature.misc.UpdateChecker.isNewer("v1.0.0", "0.31.1")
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

	/** Runs the real out-of-game helper as its own Java process (the Windows path) on temp files. */
	private static boolean helperProcessTest() throws Exception {
		java.nio.file.Path helper = com.sbrat.feature.misc.AutoUpdater.extractHelper();
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("sbrat-helper-test");
		java.nio.file.Path old = dir.resolve("sbrat-0.2.0.jar");
		java.nio.file.Path fin = dir.resolve("sbrat-9.9.9.jar");
		java.nio.file.Path pending = dir.resolve("sbrat-9.9.9.jar" + com.sbrat.update.FinishUpdate.PENDING_SUFFIX);
		java.nio.file.Files.writeString(old, "old");
		java.nio.file.Files.writeString(pending, "new");
		String javaExe = ProcessHandle.current().info().command().orElseThrow();
		// pid of a process that has already exited, so the helper doesn't wait
		Process done = new ProcessBuilder(javaExe, "-version").redirectErrorStream(true).start();
		done.getInputStream().readAllBytes();
		done.waitFor();
		Process p = new ProcessBuilder(javaExe, "-cp", helper.toString(), "com.sbrat.update.FinishUpdate",
				Long.toString(done.pid()), old.toString(), pending.toString(), fin.toString()).redirectErrorStream(true).start();
		String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		boolean exited = p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
		boolean ok = exited && out.contains("installed") && !java.nio.file.Files.exists(old) && java.nio.file.Files.exists(fin);
		java.nio.file.Files.deleteIfExists(fin);
		java.nio.file.Files.deleteIfExists(old);
		java.nio.file.Files.deleteIfExists(pending);
		java.nio.file.Files.deleteIfExists(dir);
		if (!ok) SkyTools.LOGGER.warn("Helper test output: {}", out);
		return ok;
	}

	private static void chatWaypointTests() {
		SkyToolsConfig.Chat cc = SkyToolsConfig.get().chat;
		com.sbrat.core.ChatWaypoints.clear();
		check("chat waypoint from party with label", () -> {
			var e = com.sbrat.core.ChatWaypoints.onChat("Party > [MVP+] Bob: x: 10, y: 70, z: -5 Inquisitor here!");
			return e != null && e.source == com.sbrat.core.ChatWaypoints.Source.PARTY && e.pos.getX() == 10
					&& e.label().equals("Bob · Inquisitor here!");
		});
		check("same spot updates instead of stacking", () -> {
			com.sbrat.core.ChatWaypoints.onChat("Party > Alice: x: 11, y: 70, z: -4");
			var all = com.sbrat.core.ChatWaypoints.all();
			return all.size() == 1 && all.get(0).sender.equals("Alice");
		});
		check("chat waypoint source switches", () -> {
			cc.chatWaypointsFromGuild = false;
			boolean blocked = com.sbrat.core.ChatWaypoints.onChat("Guild > Carl: x: 500, y: 70, z: 500") == null;
			cc.chatWaypointsFromGuild = true;
			boolean allowed = com.sbrat.core.ChatWaypoints.onChat("Guild > Carl: x: 500, y: 70, z: 500") != null;
			boolean ownDm = com.sbrat.core.ChatWaypoints.onChat("To Carl: x: 1, y: 2, z: 3") == null;
			return blocked && allowed && ownDm;
		});
		check("chat waypoint keywords", () -> {
			cc.chatWaypointKeywords = new ArrayList<>(List.of("inquis", "corpse"));
			boolean skip = com.sbrat.core.ChatWaypoints.onChat("[287] Dan: x: 900, y: 70, z: 900 come here") == null;
			boolean hit = com.sbrat.core.ChatWaypoints.onChat("[287] Dan: x: 900, y: 70, z: 900 INQUIS!!") != null;
			cc.chatWaypointKeywords = new ArrayList<>();
			return skip && hit;
		});
		check("chat waypoints: plain numbers, several at once, no NPCs", () -> {
			int before = com.sbrat.core.ChatWaypoints.all().size();
			var e = com.sbrat.core.ChatWaypoints.onChat("Party > [MVP+] Bob: temple -300 100 400, divan -500 90 600");
			boolean two = e != null && e.label().equals("Bob · temple") && com.sbrat.core.ChatWaypoints.all().size() == before + 2;
			boolean npc = com.sbrat.core.ChatWaypoints.onChat("[NPC] Odawa: x: 700, y: 70, z: 700") == null;
			boolean price = com.sbrat.core.ChatWaypoints.onChat("[287] Dan: selling 200 100 300") == null;
			var all = com.sbrat.core.ChatWaypoints.all();
			for (int i = before; i < all.size(); i++) com.sbrat.core.ChatWaypoints.remove(all.get(i).id);
			return two && npc && price;
		});
		check("chat waypoint buttons", () -> {
			var line = Component.literal("Party > Bob: x: 1500, y: 70, z: 1500 chest");
			var kept = com.sbrat.core.ChatWaypoints.onChat(line.getString());
			boolean keep = com.sbrat.core.ChatWaypoints.addButton(line).getString().endsWith(" [Keep]")
					&& com.sbrat.core.ChatWaypoints.addButton(line).getString().equals(line.getString());
			com.sbrat.core.ChatWaypoints.remove(kept.id);
			cc.chatWaypointsFromParty = false;
			boolean skipped = com.sbrat.core.ChatWaypoints.onChat(line.getString()) == null
					&& com.sbrat.core.ChatWaypoints.addButton(line).getString().endsWith(" [Waypoint]");
			cc.chatWaypointsFromParty = true;
			int before = com.sbrat.core.ChatWaypoints.all().size();
			com.sbrat.core.ChatWaypoints.clicked(kept.id); // gone from the list, so the button adds it again
			boolean back = com.sbrat.core.ChatWaypoints.all().size() == before + 1;
			com.sbrat.core.ChatWaypoints.remove(kept.id);
			return keep && skipped && back;
		});
		check("saved waypoints copy, paste, next name", () -> {
			var list = com.sbrat.core.Waypoints.forCurrentIsland();
			var old = new ArrayList<>(list);
			list.clear();
			com.sbrat.core.Waypoints.add("Waypoint 2", new BlockPos(1, 2, 3), 0x55FFFF);
			boolean name = com.sbrat.core.Waypoints.nextName().equals("Waypoint 3");
			String text = com.sbrat.core.Waypoints.copyText();
			boolean again = com.sbrat.core.Waypoints.paste(text)[0] == 0;
			list.clear();
			boolean pasted = com.sbrat.core.Waypoints.paste(text + "\n-20 70 30 shop")[0] == 2
					&& list.get(0).color == 0x55FFFF && list.get(1).name.equals("shop") && !list.get(1).hidden;
			list.clear();
			list.addAll(old);
			SkyToolsConfig.save();
			return name && again && pasted;
		});
		check("chat waypoint hide, keep, delete", () -> {
			var list = com.sbrat.core.ChatWaypoints.all();
			int before = list.size();
			var first = list.get(0);
			com.sbrat.core.ChatWaypoints.toggleHidden(first.id);
			boolean hidden = com.sbrat.core.ChatWaypoints.all().get(0).hidden;
			int saved = com.sbrat.core.Waypoints.forCurrentIsland().size();
			com.sbrat.core.ChatWaypoints.save(first.id);
			boolean kept = com.sbrat.core.Waypoints.forCurrentIsland().size() == saved + 1
					&& com.sbrat.core.ChatWaypoints.all().size() == before - 1;
			com.sbrat.core.Waypoints.removeAt(com.sbrat.core.Waypoints.forCurrentIsland().size() - 1);
			var next = com.sbrat.core.ChatWaypoints.all().get(0);
			com.sbrat.core.ChatWaypoints.remove(next.id);
			boolean deleted = com.sbrat.core.ChatWaypoints.all().size() == before - 2;
			com.sbrat.core.ChatWaypoints.clear();
			return hidden && kept && deleted;
		});
	}

	private static net.fabricmc.loader.api.Version ver(String v) {
		try {
			return net.fabricmc.loader.api.Version.parse(v);
		} catch (net.fabricmc.loader.api.VersionParsingException e) {
			throw new IllegalArgumentException(e);
		}
	}

	private static com.google.gson.JsonArray modrinthListing(String... versions) {
		com.google.gson.JsonArray out = new com.google.gson.JsonArray();
		for (String v : versions) out.add(com.google.gson.JsonParser.parseString(v));
		return out;
	}

	private static String modrinthVersion(String number, String type, String mc, String published, String url) {
		return "{\"version_number\":\"" + number + "\",\"version_type\":\"" + type + "\",\"status\":\"listed\","
				+ "\"game_versions\":[\"" + mc + "\"],\"loaders\":[\"fabric\"],\"date_published\":\"" + published + "\","
				+ "\"files\":[{\"primary\":true,\"filename\":\"fabric-api-" + number + ".jar\",\"url\":\"" + url + "\",\"size\":1000,"
				+ "\"hashes\":{\"sha512\":\"" + "ab".repeat(64) + "\"}}]}";
	}

	/** Library updater (Fabric API, Kotlin, Catharsis from Modrinth): picking a version, reading jars, requirements, swap. */
	private static void libraryUpdaterTests() {
		var api = com.sbrat.feature.misc.LibraryUpdater.LIBRARIES.get(0);
		long now = System.currentTimeMillis();
		String old = "2020-01-01T00:00:00Z";
		String cdn = "https://cdn.modrinth.com/data/x/versions/y/fabric-api.jar";
		check("modrinth host allow-list", () -> com.sbrat.data.Http.isModrinthFileHost(java.net.URI.create(cdn))
				&& !com.sbrat.data.Http.isModrinthFileHost(java.net.URI.create("http://cdn.modrinth.com/x.jar"))
				&& !com.sbrat.data.Http.isModrinthFileHost(java.net.URI.create("https://cdn.modrinth.com.evil.example/x.jar"))
				&& !com.sbrat.data.Http.isModrinthFileHost(java.net.URI.create("https://github.com/x.jar")));
		check("library update picks newest release for this Minecraft version", () -> {
			var c = com.sbrat.feature.misc.LibraryUpdater.pick(api, modrinthListing(
					modrinthVersion("0.162.0+26.2", "release", "26.2", old, cdn),
					modrinthVersion("0.163.0+26.2", "release", "26.2", old, cdn),
					modrinthVersion("0.170.0+26.3", "release", "26.3", old, cdn),
					modrinthVersion("0.164.0+26.2", "beta", "26.2", old, cdn)), ver("0.161.0+26.2"), "26.2", now);
			return c != null && c.versionNumber().equals("0.163.0+26.2") && c.fileName().equals("fabric-api-0.163.0+26.2.jar");
		});
		check("library update matches the running Minecraft version", () -> {
			var c = com.sbrat.feature.misc.LibraryUpdater.pick(api, modrinthListing(
					modrinthVersion("0.162.0+26.2", "release", "26.2", old, cdn),
					modrinthVersion("0.170.0+26.3", "release", "26.3", old, cdn)), ver("0.165.0+26.3"), "26.3", now);
			return c != null && c.versionNumber().equals("0.170.0+26.3");
		});
		check("library update refuses bad versions", () -> {
			var lib = api;
			return com.sbrat.feature.misc.LibraryUpdater.pick(lib, modrinthListing(
							modrinthVersion("0.160.0+26.2", "release", "26.2", old, cdn)), ver("0.161.0+26.2"), "26.2", now) == null
					&& com.sbrat.feature.misc.LibraryUpdater.pick(lib, modrinthListing(
							modrinthVersion("0.162.0+26.2", "release", "26.2", java.time.Instant.ofEpochMilli(now - 3_600_000).toString(), cdn)),
					ver("0.161.0+26.2"), "26.2", now) == null
					&& com.sbrat.feature.misc.LibraryUpdater.pick(lib, modrinthListing(
							modrinthVersion("0.162.0+26.2", "release", "26.2", old, "https://evil.example/fabric-api.jar")),
					ver("0.161.0+26.2"), "26.2", now) == null
					&& com.sbrat.feature.misc.LibraryUpdater.pick(lib, modrinthListing(
							modrinthVersion("0.162.0+26.2", "alpha", "26.2", old, cdn)), ver("0.161.0+26.2"), "26.2", now) == null;
		});
		check("library update allows betas only when already on a beta", () -> {
			var cath = com.sbrat.feature.misc.LibraryUpdater.LIBRARIES.get(2);
			var c = com.sbrat.feature.misc.LibraryUpdater.pick(cath, modrinthListing(
					modrinthVersion("1.0.0-beta.24", "beta", "26.2", old, cdn)), ver("1.0.0-beta.23"), "26.2", now);
			return c != null && c.versionNumber().equals("1.0.0-beta.24");
		});
		check("library jar requirements", () -> {
			var info = com.sbrat.feature.misc.LibraryUpdater.readJar(zipWith(
					"{\"id\":\"catharsis\",\"version\":\"1.0.0-beta.24\",\"depends\":{\"minecraft\":\"~26.2\","
							+ "\"fabric-language-kotlin\":\">=1.14.0\",\"bundled-thing\":\"*\"}}"));
			java.util.Map<String, net.fabricmc.loader.api.Version> game = new java.util.HashMap<>(java.util.Map.of(
					"minecraft", ver("26.2"), "fabric-language-kotlin", ver("1.14.2+kotlin.2.4.21")));
			boolean ok = com.sbrat.feature.misc.LibraryUpdater.requirementsMet(info,
					id -> java.util.Optional.ofNullable(game.get(id)).or(() -> id.equals("bundled-thing") ? java.util.Optional.of(ver("1.0.0")) : java.util.Optional.empty()));
			game.put("minecraft", ver("26.3"));
			boolean wrongMc = !com.sbrat.feature.misc.LibraryUpdater.requirementsMet(info,
					id -> java.util.Optional.ofNullable(game.get(id)).or(() -> java.util.Optional.of(ver("1.0.0"))));
			game.put("minecraft", ver("26.2"));
			game.remove("fabric-language-kotlin");
			boolean missing = !com.sbrat.feature.misc.LibraryUpdater.requirementsMet(info, id -> java.util.Optional.ofNullable(game.get(id)));
			return ok && wrongMc && missing && info.id().equals("catharsis");
		});
		check("library swap on disk", () -> {
			try {
				java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("sbrat-lib-test");
				java.nio.file.Path oldJar = dir.resolve("fabric-api-0.161.0+26.2.jar");
				java.nio.file.Path fin = dir.resolve("fabric-api-0.162.0+26.2.jar");
				java.nio.file.Path pending = dir.resolve(fin.getFileName() + com.sbrat.update.FinishUpdate.PENDING_SUFFIX);
				java.nio.file.Files.writeString(oldJar, "old");
				java.nio.file.Files.writeString(pending, "new");
				boolean refusesSbrat = !com.sbrat.update.FinishUpdate.safeLibrary(dir.resolve("sbrat-0.2.0.jar"), pending, fin);
				boolean refusesOutside = !com.sbrat.update.FinishUpdate.safeLibrary(oldJar, pending, dir.getParent().resolve(fin.getFileName()));
				boolean ok = com.sbrat.update.FinishUpdate.apply(oldJar, pending, fin, 1);
				boolean result = ok && refusesSbrat && refusesOutside && !java.nio.file.Files.exists(oldJar)
						&& java.nio.file.Files.readString(fin).equals("new");
				java.nio.file.Files.deleteIfExists(fin);
				java.nio.file.Files.deleteIfExists(dir);
				return result;
			} catch (java.io.IOException e) {
				return false;
			}
		});
	}

	private static boolean swapTest() throws java.io.IOException {
		java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("sbrat-update-test");
		java.nio.file.Path old = dir.resolve("sbrat-0.2.0.jar");
		java.nio.file.Path fin = dir.resolve("sbrat-9.9.9.jar");
		java.nio.file.Path pending = dir.resolve("sbrat-9.9.9.jar" + com.sbrat.update.FinishUpdate.PENDING_SUFFIX);
		java.nio.file.Files.writeString(old, "old");
		java.nio.file.Files.writeString(pending, "new");
		boolean refusesOutside = !com.sbrat.update.FinishUpdate.safe(old, pending, dir.getParent().resolve("sbrat-9.9.9.jar"));
		boolean ok = com.sbrat.update.FinishUpdate.apply(old, pending, fin, 1);
		boolean result = ok && refusesOutside && !java.nio.file.Files.exists(old) && !java.nio.file.Files.exists(pending)
				&& java.nio.file.Files.readString(fin).equals("new");
		java.nio.file.Files.deleteIfExists(fin);
		java.nio.file.Files.deleteIfExists(dir);
		return result;
	}

	private static com.google.gson.JsonObject fakeRelease(String tag, String published, String jarUrl) {
		String v = tag.startsWith("v") ? tag.substring(1) : tag;
		return fakeRelease(tag, published, jarUrl, "sbrat-" + v + ".jar");
	}

	private static com.google.gson.JsonObject fakeRelease(String tag, String published, String jarUrl, String jarName) {
		String json = "{\"tag_name\":\"" + tag + "\",\"draft\":false,\"prerelease\":false,\"published_at\":\"" + published + "\","
				+ "\"assets\":[{\"name\":\"" + jarName + "\",\"size\":1000,\"browser_download_url\":\"" + jarUrl + "\"},"
				+ "{\"name\":\"SHA256SUMS.txt\",\"size\":80,\"browser_download_url\":\"https://github.com/TheRatManPart2/sb-rat/releases/download/"
				+ tag + "/SHA256SUMS.txt\"}]}";
		return com.google.gson.JsonParser.parseString(json).getAsJsonObject();
	}

	private static boolean refusedNoJar(Runnable r) {
		try {
			r.run();
			return false;
		} catch (com.sbrat.feature.misc.AutoUpdater.Refused e) {
			return e.noJarForMinecraft && !e.tooNew;
		}
	}

	private static boolean refused(Runnable r, boolean expectTooNew) {
		try {
			r.run();
			return false;
		} catch (com.sbrat.feature.misc.AutoUpdater.Refused e) {
			return e.tooNew == expectTooNew;
		}
	}

	private static byte[] zipWith(String fabricModJson) {
		try {
			java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
			try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
				zip.putNextEntry(new java.util.zip.ZipEntry("fabric.mod.json"));
				zip.write(fabricModJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
				zip.closeEntry();
			}
			return bytes.toByteArray();
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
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
		check("tall tooltip shows only its own lines, name on top", () -> {
			List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> all = new ArrayList<>();
			for (int i = 0; i < 80; i++) {
				all.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
						Component.literal("Line " + i).getVisualOrderText()));
			}
			var shown = com.sbrat.feature.tooltip.TooltipScroll.window(all, Minecraft.getInstance().font, 240);
			boolean onlyOwn = true;
			for (var c : shown) onlyOwn &= all.stream().anyMatch(a -> a == c);
			var small = all.subList(0, 5);
			return shown.size() > 5 && shown.size() < all.size() && shown.get(0) == all.get(0) && shown.get(1) == all.get(1)
					&& onlyOwn && com.sbrat.feature.tooltip.TooltipScroll.window(small, Minecraft.getInstance().font, 240) == small;
		});
		// --- 0.3.0: balance display, footer, waypoint labels, auto-updater ---
		check("coins never 1000K", () -> Numbers.coins(999_999).equals("1M") && Numbers.coins(999_960).equals("1M")
				&& Numbers.coins(999_999_999).equals("1B") && Numbers.coins(1_000).equals("1K") && Numbers.coins(-2_500_000).equals("-2.5M"));
		check("scoreboard money split by hidden team name", () -> {
			Component line = Component.literal("Purse: ").append(Component.literal("§612,34"))
					.append(Component.literal("§7§r")).append(Component.literal("§65,678 §e(+5)"));
			Component out = com.sbrat.feature.hud.ScoreboardHud.compactNumbers(line);
			boolean[] gold = {false};
			out.visit((style, text) -> {
				if (text.contains("12.35M") && style.getColor() != null && style.getColor().getValue() == 0xFFAA00) gold[0] = true;
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			return Text.strip(out).equals("Purse: 12.35M (+5)") && gold[0];
		});
		check("bank formatting", () -> com.sbrat.feature.hud.Widgets.formatBank("1,234,567,890").equals("1.23B")
				&& com.sbrat.feature.hud.Widgets.formatBank("1.2B / 300M").equals("1.2B / 300M")
				&& com.sbrat.feature.hud.Widgets.formatBank("").isEmpty());
		check("footer detected in every spelling", () -> com.sbrat.feature.hud.ScoreboardHud.isFooter("www.hypixel.net")
				&& com.sbrat.feature.hud.ScoreboardHud.isFooter("§ewww.hy§6p§eixel.net")
				&& com.sbrat.feature.hud.ScoreboardHud.isFooter("ᴡᴡᴡ.ʜʏᴘɪxᴇʟ.ɴᴇᴛ")
				&& com.sbrat.feature.hud.ScoreboardHud.isFooter("ｗｗｗ．ｈｙｐｉｘｅｌ．ｎｅｔ")
				&& !com.sbrat.feature.hud.ScoreboardHud.isFooter("Purse: 12,345")
				&& !com.sbrat.feature.hud.ScoreboardHud.isFooter("⏣ Hub"));
		check("waypoint labels same readable size at any distance", () -> {
			float far = com.sbrat.core.Waypoints.labelScale(64, 100) / 64f;
			float mid = com.sbrat.core.Waypoints.labelScale(16, 100) / 16f;
			float near = com.sbrat.core.Waypoints.labelScale(3, 100) / 3f;
			// on-screen size = scale / distance; equal everywhere, and like a name tag (0.4 world scale) at ~6.7 blocks
			return Math.abs(far - mid) < 1e-6 && Math.abs(near - far) < 1e-6 && Math.abs(0.4f / far - 6.67f) < 0.1f
					&& com.sbrat.core.Waypoints.labelScale(64, 200) > com.sbrat.core.Waypoints.labelScale(64, 100);
		});
		check("release host allow-list", () -> com.sbrat.data.Http.isReleaseHost(java.net.URI.create("https://release-assets.githubusercontent.com/x"))
				&& com.sbrat.data.Http.isReleaseHost(java.net.URI.create("https://github.com/a/b"))
				&& !com.sbrat.data.Http.isReleaseHost(java.net.URI.create("http://github.com/a/b"))
				&& !com.sbrat.data.Http.isReleaseHost(java.net.URI.create("https://github.com.evil.example/x"))
				&& !com.sbrat.data.Http.isReleaseHost(java.net.URI.create("https://evil@github.com/x")));
		check("data redirects stay on known hosts", () -> {
			java.net.URI from = java.net.URI.create("https://sky.coflnet.com/api/prices/neu");
			return com.sbrat.data.Http.redirectTarget(from, "/api/prices/neu2") != null
					&& com.sbrat.data.Http.redirectTarget(from, "https://raw.githubusercontent.com/x") != null
					&& com.sbrat.data.Http.redirectTarget(from, "http://sky.coflnet.com/x") == null
					&& com.sbrat.data.Http.redirectTarget(from, "https://evil.example/x") == null
					&& com.sbrat.data.Http.redirectTarget(from, "https://u:p@sky.coflnet.com/x") == null
					&& com.sbrat.data.Http.redirectTarget(from, "https://sky.coflnet.com:8443/x") == null
					&& com.sbrat.data.Http.redirectTarget(from, null) == null;
		});
		check("slow chat rule can't freeze the game", () ->
				!com.sbrat.util.SafeRegex.find(com.sbrat.util.SafeRegex.compile("(.*a){20}c"), "a".repeat(40)));
		check("update plan accepts a proper release", () -> {
			var p = com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9", "2020-01-01T00:00:00Z",
					"https://github.com/TheRatManPart2/sb-rat/releases/download/v9.9.9/sbrat-9.9.9.jar"), "0.2.0", System.currentTimeMillis(), false);
			return p.version().equals("9.9.9") && p.jarName().equals("sbrat-9.9.9.jar");
		});
		check("update plan picks the jar for this Minecraft version", () -> {
			String dl = "https://github.com/TheRatManPart2/sb-rat/releases/download/v9.9.9/";
			var p = com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9", "2020-01-01T00:00:00Z",
					dl + "sbrat-9.9.9-mc26.3.jar", "sbrat-9.9.9-mc26.3.jar"), "0.2.0", "26.3", System.currentTimeMillis(), false);
			return p.jarName().equals("sbrat-9.9.9-mc26.3.jar")
					// a 26.2 install must not take a release that only has a 26.3 jar, and says why
					&& refusedNoJar(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9", "2020-01-01T00:00:00Z",
							dl + "sbrat-9.9.9-mc26.3.jar", "sbrat-9.9.9-mc26.3.jar"), "0.2.0", "26.2", System.currentTimeMillis(), false))
					&& refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9", "2020-01-01T00:00:00Z",
							dl + "sbrat-9.9.9-mc../x.jar", "sbrat-9.9.9-mc../x.jar"), "0.2.0", "../x", System.currentTimeMillis(), false), false);
		});
		check("update plan refuses bad releases", () -> {
			long now = System.currentTimeMillis();
			String good = "https://github.com/TheRatManPart2/sb-rat/releases/download/v9.9.9/sbrat-9.9.9.jar";
			return refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9", "2020-01-01T00:00:00Z",
							"https://evil.example/sbrat-9.9.9.jar"), "0.2.0", now, false), false)
					&& refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9/../x", "2020-01-01T00:00:00Z", good), "0.2.0", now, false), false)
					&& refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v0.1.0", "2020-01-01T00:00:00Z",
							"https://github.com/TheRatManPart2/sb-rat/releases/download/v0.1.0/sbrat-0.1.0.jar"), "0.2.0", now, false), false)
					&& refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("v9.9.9",
							java.time.Instant.ofEpochMilli(now - 3_600_000).toString(), good), "0.2.0", now, false), true);
		});
		check("update picks the newest proper release, skipping a capital-V tag", () -> {
			var list = com.google.gson.JsonParser.parseString("[{\"tag_name\":\"V9.9.9\"},{\"tag_name\":\"v9.0.0\",\"prerelease\":true},"
					+ "{\"tag_name\":\"v1.2.3\"},{\"tag_name\":\"v1.10.0\"},{\"tag_name\":\"v1.9.9\",\"draft\":true}]").getAsJsonArray();
			var best = com.sbrat.feature.misc.UpdateChecker.newestRelease(list);
			return best != null && best.get("tag_name").getAsString().equals("v1.10.0")
					&& refused(() -> com.sbrat.feature.misc.AutoUpdater.plan(fakeRelease("V9.9.9", "2020-01-01T00:00:00Z",
							"https://github.com/TheRatManPart2/sb-rat/releases/download/V9.9.9/sbrat-9.9.9.jar", "sbrat-9.9.9.jar"), "0.2.0", System.currentTimeMillis(), false), false);
		});
		check("update refuses a jar that needs things you don't have", () -> {
			var ok = com.google.gson.JsonParser.parseString("{\"depends\":{\"fabricloader\":\">=0.1.0\",\"java\":[\">=1\"]}}").getAsJsonObject();
			var newLoader = com.google.gson.JsonParser.parseString("{\"depends\":{\"fabricloader\":\">=999.0.0\"}}").getAsJsonObject();
			var missing = com.google.gson.JsonParser.parseString("{\"depends\":{\"no-such-mod-xyz\":\"*\"}}").getAsJsonObject();
			return com.sbrat.feature.misc.AutoUpdater.unmetDependency(ok) == null
					&& String.valueOf(com.sbrat.feature.misc.AutoUpdater.unmetDependency(newLoader)).startsWith("Fabric Loader")
					&& String.valueOf(com.sbrat.feature.misc.AutoUpdater.unmetDependency(missing)).contains("not installed");
		});
		check("checksum file parsing", () -> {
			String hex = "981b5912f5e10b2ec989dcf0621b8e2a96840802b794f40a8f6ee06437eb74eb";
			return hex.equals(com.sbrat.feature.misc.AutoUpdater.expectedHash(hex + "  sbrat-0.2.0.jar\n", "sbrat-0.2.0.jar"))
					&& com.sbrat.feature.misc.AutoUpdater.expectedHash(hex + "  other.jar\n", "sbrat-0.2.0.jar") == null
					&& com.sbrat.feature.misc.AutoUpdater.expectedHash("nothex  sbrat-0.2.0.jar", "sbrat-0.2.0.jar") == null;
		});
		check("jar identity check", () -> {
			byte[] ok = zipWith("{\"id\":\"sbrat\",\"version\":\"9.9.9\"}");
			byte[] wrongId = zipWith("{\"id\":\"evil\",\"version\":\"9.9.9\"}");
			com.sbrat.feature.misc.AutoUpdater.checkJar(ok, "9.9.9");
			boolean rejectsId = false, rejectsVersion = false, rejectsJunk = false;
			try { com.sbrat.feature.misc.AutoUpdater.checkJar(wrongId, "9.9.9"); } catch (IllegalStateException e) { rejectsId = true; }
			try { com.sbrat.feature.misc.AutoUpdater.checkJar(ok, "9.9.8"); } catch (IllegalStateException e) { rejectsVersion = true; }
			try { com.sbrat.feature.misc.AutoUpdater.checkJar(new byte[]{1, 2, 3}, "9.9.9"); } catch (IllegalStateException e) { rejectsJunk = true; }
			return rejectsId && rejectsVersion && rejectsJunk;
		});
		check("update swap on disk", () -> {
			try {
				return swapTest();
			} catch (java.io.IOException e) {
				return false;
			}
		});
		check("update helper runs as its own process", () -> {
			try {
				return helperProcessTest();
			} catch (Exception e) {
				SkyTools.LOGGER.warn("Helper test failed", e);
				return false;
			}
		});
		libraryUpdaterTests();
		check("settings registry", () -> {
			var cats = com.sbrat.config.ui.SettingsRegistry.categories();
			int settings = 0;
			for (var c : cats) for (var s : c.sections()) settings += s.settings().size();
			return cats.size() == 12 && settings > 130;
		});
		// --- 0.5.0: waypoint labels, starred mobs, Crystal Hollows map, bundled Catharsis ---
		check("waypoint label sits just above its box", () -> {
			double near = com.sbrat.core.Waypoints.labelAnchorY(71, com.sbrat.core.Waypoints.labelScale(5, 100));
			double far = com.sbrat.core.Waypoints.labelAnchorY(71, com.sbrat.core.Waypoints.labelScale(200, 100));
			float farScale = com.sbrat.core.Waypoints.labelScale(200, 100);
			// the text's bottom edge (anchor minus its height) is always 0.25 above the box top
			return Math.abs((far - 9.0 * farScale / 16.0) - 71.25) < 1e-6 && near > 71.25 && near < 72.0;
		});
		check("starred mob tags", () -> com.sbrat.feature.dungeon.StarredMobs.isStarredTag("✯ Zombie Commander 1.2M❤")
				&& !com.sbrat.feature.dungeon.StarredMobs.isStarredTag("Zombie Soldier 50k❤")
				&& !com.sbrat.feature.dungeon.StarredMobs.isStarredTag("✯ Skeleton Master 0❤"));
		check("ender node particle faces", () -> {
			var up = com.sbrat.feature.misc.EnderNodes.faceOf(10.5, 65.25, -3.5);
			var west = com.sbrat.feature.misc.EnderNodes.faceOf(9.75, 64.5, -3.5);
			return up != null && up.getKey().equals(new net.minecraft.core.BlockPos(10, 64, -4)) && up.getValue() == net.minecraft.core.Direction.UP
					&& west != null && west.getKey().equals(new net.minecraft.core.BlockPos(10, 64, -4)) && west.getValue() == net.minecraft.core.Direction.WEST
					&& com.sbrat.feature.misc.EnderNodes.faceOf(10.5, 64.5, -3.5) == null;
		});
		check("ender node far boxes", () -> {
			long t = 1_000_000;
			return com.sbrat.feature.misc.EnderNodes.shows(t - 2000, t, 10, 96)        // recent, close
					&& !com.sbrat.feature.misc.EnderNodes.shows(t - 10_000, t, 10, 96) // particles stopped while close: gone
					&& com.sbrat.feature.misc.EnderNodes.shows(t - 10_000, t, 50, 96)  // out of particle range: kept
					&& !com.sbrat.feature.misc.EnderNodes.shows(t - 10_000, t, 120, 96) // past the ESP range
					&& !com.sbrat.feature.misc.EnderNodes.shows(t - 200_000, t, 50, 96) // too old
					&& !com.sbrat.feature.misc.EnderNodes.shows(0, t, 50, 96);
		});
		check("goblin esp tags", () -> com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv25] Goblin 2,000❤", 1) == 1
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv20] Weakling 500❤", 1) == 1
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv50] Golden Goblin 1M❤", 1) == com.sbrat.feature.mining.GoblinEsp.GOLDEN
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv50] Diamond Goblin 1M❤", 1) == com.sbrat.feature.mining.GoblinEsp.DIAMOND
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv25] Goblin 0❤", 1) == -1
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("Goblin Burrows", 1) == -1
				&& com.sbrat.feature.mining.GoblinEsp.colorFor("[Lv10] Ice Walker 800❤", 1) == -1);
		check("crystal hollows zones", () -> com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(300, 120, 300).equals("Jungle")
				&& com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(700, 120, 300).equals("Mithril Deposits")
				&& com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(300, 120, 700).equals("Goblin Holdout")
				&& com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(700, 120, 700).equals("Precursor Remnants")
				&& com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(512, 120, 512).equals("Crystal Nucleus")
				&& com.sbrat.feature.mining.CrystalHollowsMap.zoneAt(300, 40, 300).equals("Magma Fields"));
		check("crystal hollows map scale", () -> com.sbrat.feature.mining.CrystalHollowsMap.toMap(202) == 0
				&& com.sbrat.feature.mining.CrystalHollowsMap.toMap(823) == 100
				&& com.sbrat.feature.mining.CrystalHollowsMap.toMap(5000) == 100
				&& Math.abs(com.sbrat.feature.mining.CrystalHollowsMap.toMap(512) - 50) <= 1);
		check("catharsis and kotlin load alongside SB-Rat", () -> FabricLoader.getInstance().isModLoaded("catharsis")
				&& FabricLoader.getInstance().isModLoaded("fabric-language-kotlin"));
		// --- 0.6.0: item countdowns, commissions, search/calculator bar, HUD editor delete ---
		check("cooldown colors red, orange, yellow", () -> com.sbrat.feature.item.AbilityCooldowns.countdownColor(0.9) == 0xFFFF5555
				&& com.sbrat.feature.item.AbilityCooldowns.countdownColor(0.5) == 0xFFFFAA00
				&& com.sbrat.feature.item.AbilityCooldowns.countdownColor(0.1) == 0xFFFFFF55);
		check("ready cooldown stays known (shows R)", () -> {
			com.sbrat.feature.item.AbilityCooldowns.putForTest("TEST_ITEM", "Test", 0.0005);
			try { Thread.sleep(5); } catch (InterruptedException ignored) { }
			var e = com.sbrat.feature.item.AbilityCooldowns.entryById("TEST_ITEM");
			boolean ok = e != null && e.secondsLeft() == 0;
			com.sbrat.feature.item.AbilityCooldowns.clear();
			return ok;
		});
		check("a cooldown is ready once, and keeps its start when corrected", () -> {
			var e = new com.sbrat.feature.item.AbilityCooldowns.Entry("pickaxe", "Test", 1_000, 121_000);
			var late = com.sbrat.feature.item.AbilityCooldowns.readyNow(e, 123_000);
			var early = com.sbrat.feature.item.AbilityCooldowns.readyNow(e, 100_000);
			var fixed = com.sbrat.feature.item.AbilityCooldowns.corrected(e, "pickaxe", "Test", 4, 119_000);
			var over = com.sbrat.feature.item.AbilityCooldowns.corrected(e, "pickaxe", "Test", 1, 122_000);
			return late.readyAt() == 121_000 && early.readyAt() == 100_000
					&& fixed.startedAt() == 1_000 && fixed.readyAt() == 123_000 && over.startedAt() == 122_000;
		});
		check("commission % and #/#", () -> {
			var m = SkyToolsConfig.get().mining;
			boolean before = m.commissionAsCount;
			m.commissionRequirements.put("Mithril Miner", 350);
			var c = new com.sbrat.feature.mining.Commissions.Commission("Mithril Miner", "45%", 0.45, false);
			var unknown = new com.sbrat.feature.mining.Commissions.Commission("Mystery Job", "20%", 0.2, false);
			m.commissionAsCount = false;
			boolean pct = com.sbrat.feature.mining.Commissions.display(c).equals("45%");
			m.commissionAsCount = true;
			boolean count = com.sbrat.feature.mining.Commissions.display(c).equals("157/350")
					&& com.sbrat.feature.mining.Commissions.display(unknown).equals("20%")
					&& com.sbrat.feature.mining.Commissions.display(new com.sbrat.feature.mining.Commissions.Commission("X", "DONE", 1, true)).equals("DONE");
			m.commissionAsCount = before;
			m.commissionRequirements.remove("Mithril Miner");
			return pct && count;
		});
		check("commission amounts learned from the menu", () -> {
			var m = SkyToolsConfig.get().mining;
			boolean a = com.sbrat.feature.mining.Commissions.learn(List.of("Commission #1", "Goblin Slayer", "Kill 100 Goblins.", "Progress: 40%"),
					List.of("Goblin Slayer", "Mithril Miner"));
			boolean b = com.sbrat.feature.mining.Commissions.learn(List.of("Commission #2", "Lava Springs Mithril", "Progress: 120/250"),
					List.of("Mithril Miner", "Lava Springs Mithril"));
			boolean ok = a && b && Integer.valueOf(100).equals(m.commissionRequirements.get("Goblin Slayer"))
					&& Integer.valueOf(250).equals(m.commissionRequirements.get("Lava Springs Mithril"))
					&& !m.commissionRequirements.containsKey("Mithril Miner");
			m.commissionRequirements.remove("Goblin Slayer");
			m.commissionRequirements.remove("Lava Springs Mithril");
			return ok;
		});
		check("commission area waypoints", () -> {
			return "Lava Springs".equals(com.sbrat.feature.mining.Commissions.areaNameFor("Lava Springs Mithril"))
					&& "Royal Mines".equals(com.sbrat.feature.mining.Commissions.areaNameFor("Royal Mines Titanium"))
					&& "Goblin Burrows".equals(com.sbrat.feature.mining.Commissions.areaNameFor("Goblin Slayer"))
					&& "Great Ice Wall".equals(com.sbrat.feature.mining.Commissions.areaNameFor("Glacite Walker Slayer"))
					&& "Upper Mines".equals(com.sbrat.feature.mining.Commissions.areaNameFor("Treasure Hoarder Puncher"))
					&& com.sbrat.feature.mining.Commissions.areaNameFor("Elusive Goblin Slayer") == null
					&& com.sbrat.feature.mining.Commissions.areaNameFor("Goblin Raid Slayer") == null
					&& com.sbrat.feature.mining.Commissions.areaNameFor("Mithril Miner") == null;
		});
		check("event ready flash", () -> {
			var e = com.sbrat.feature.mining.MiningEvents.parse(List.of("Commissions:", "Event: GOBLIN RAID", " Ends In: 12m"));
			var soon = com.sbrat.feature.mining.MiningEvents.parse(List.of("Event: RAFFLE", "Starts In: 3m"));
			var comms = List.of(new com.sbrat.feature.mining.Commissions.Commission("Mithril Miner", "40%", 0.4, false),
					new com.sbrat.feature.mining.Commissions.Commission("Goblin Raid Slayer", "0%", 0, false));
			boolean parsed = e != null && e.running() && e.name().equals("GOBLIN RAID") && e.time().equals("ends in 12m")
					&& soon != null && !soon.running()
					&& com.sbrat.feature.mining.MiningEvents.parse(List.of("Mithril: 5")) == null;
			boolean match = "Goblin Raid Slayer".equals(com.sbrat.feature.mining.MiningEvents.commissionFor("GOBLIN RAID", comms))
					&& com.sbrat.feature.mining.MiningEvents.commissionFor("RAFFLE", comms) == null;
			var lines = com.sbrat.feature.mining.MiningEvents.contextLines(e, "Goblin Raid Slayer");
			boolean text = lines.size() == 3 && lines.get(0).getString().startsWith("Goblin Raid")
					&& lines.get(2).getString().contains("Goblin Raid Slayer");
			return parsed && match && text;
		});
		check("two commissions in one area both show on its waypoint", () -> {
			var labels = com.sbrat.feature.mining.Commissions.activeAreaLabels(List.of(
					new com.sbrat.feature.mining.Commissions.Commission("Upper Mines Mithril", "40%", 0.4, false),
					new com.sbrat.feature.mining.Commissions.Commission("Treasure Hoarder Puncher", "20%", 0.2, false),
					new com.sbrat.feature.mining.Commissions.Commission("Lava Springs Titanium", "DONE", 1, true),
					new com.sbrat.feature.mining.Commissions.Commission("Goblin Slayer", "10%", 0.1, false)));
			String upper = labels.get("Upper Mines");
			return upper != null && upper.contains("Upper Mines Mithril 40%") && upper.contains("Treasure Hoarder Puncher 20%")
					&& "Goblin Burrows · 10%".equals(labels.get("Goblin Burrows")) && !labels.containsKey("Lava Springs");
		});
		check("closest Emissary picked for claiming", () ->
				"Emissary · Dwarven Base Camp".equals(com.sbrat.feature.mining.Commissions.closestEmissaryName(new net.minecraft.world.phys.Vec3(0, 125, 230)))
						&& "Emissary · Royal Mines".equals(com.sbrat.feature.mining.Commissions.closestEmissaryName(new net.minecraft.world.phys.Vec3(160, 150, 30)))
						&& "Emissary · Lava Springs".equals(com.sbrat.feature.mining.Commissions.closestEmissaryName(new net.minecraft.world.phys.Vec3(60, 197, -15))));
		check("commission area marker colors", () -> {
			String zone = com.sbrat.feature.mining.Commissions.eventZone(List.of("Event: GOBLIN RAID", " Zone: Rampart's Quarry", " Ends In: 27h"));
			return "Rampart's Quarry".equals(zone)
					&& com.sbrat.feature.mining.Commissions.eventZone(List.of("Zone: Royal Mines")).isEmpty()
					&& com.sbrat.feature.mining.Commissions.areaColor("Rampart's Quarry", false, zone) == com.sbrat.feature.mining.Commissions.EVENT_COLOR
					&& com.sbrat.feature.mining.Commissions.areaColor("Lava Springs", true, zone) == com.sbrat.feature.mining.Commissions.ACTIVE_COLOR
					&& com.sbrat.feature.mining.Commissions.areaColor("Royal Mines", false, "") == 0xFF5555;
		});
		check("commission at 100% counts as done", () -> com.sbrat.feature.mining.Commissions.parse(
				List.of("Commissions:", "Mithril Miner: 100%")).get(0).done());
		check("inventory calculator", () -> {
			Double a = com.sbrat.feature.item.InventorySearch.calculate("1.5m*64");
			Double b = com.sbrat.feature.item.InventorySearch.calculate("2x3");
			Double c = com.sbrat.feature.item.InventorySearch.calculate("=64");
			return a != null && a == 96_000_000 && b != null && b == 6 && c != null && c == 64
					&& com.sbrat.feature.item.InventorySearch.calculate("hyperion") == null
					&& com.sbrat.feature.item.InventorySearch.calculate("64") == null
					&& com.sbrat.feature.item.InventorySearch.calculate("axe") == null;
		});
		check("container screen accessor applies", () -> {
			try {
				Class.forName("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen");
				return com.sbrat.mixin.ContainerScreenAccessor.class.isAssignableFrom(
						Class.forName("net.minecraft.client.gui.screens.inventory.AbstractContainerScreen"));
			} catch (ClassNotFoundException e) {
				return false;
			}
		});
		check("every HUD box can be turned on and off from the editor", () -> {
			String stuck = "";
			for (var w : com.sbrat.core.HudManager.widgets()) {
				boolean before = w.enabled();
				w.setEnabled(false);
				boolean off = !w.enabled();
				w.setEnabled(true);
				if (!off || !w.enabled()) stuck += w.id + " ";
				w.setEnabled(before);
			}
			if (!stuck.isEmpty()) SkyTools.LOGGER.error("HUD boxes the editor can't switch: {}", stuck);
			return stuck.isEmpty();
		});
		check("a setup code puts back the layout, theme and boxes", () -> {
			String mine = com.sbrat.config.SetupShare.current().write();
			java.util.function.Predicate<String> known = id -> com.sbrat.core.HudManager.widgets().stream().anyMatch(w -> w.id.equals(id));
			var other = com.sbrat.config.SetupCode.read("SBR1;theme=Ocean;font=Minecraft;bg=0;smart=1;on=clock;off=pet;at=clock,R7,T9,150;in=DUNGEONS;hide=clock", known);
			com.sbrat.config.SetupShare.use(other);
			SkyToolsConfig c = SkyToolsConfig.get();
			var at = c.hudPositions.get("clock");
			boolean used = c.look.theme.equals("Ocean") && !c.hud.backgrounds && c.hud.clock && !c.hud.pet && at != null && at.right && at.x == 7
					&& com.sbrat.core.HudManager.scaleOf("clock") == 1.5f && c.hudPresets.get("DUNGEONS").hidden.get("clock");
			com.sbrat.config.SetupShare.use(com.sbrat.config.SetupCode.read(mine, known));
			return used && com.sbrat.config.SetupShare.current().write().equals(mine);
		});
		check("event reminders follow your picks", () -> {
			SkyToolsConfig c = SkyToolsConfig.defaults();
			boolean first = com.sbrat.feature.calendar.CalendarEvents.reminds(c, "Traveling Zoo") && !com.sbrat.feature.calendar.CalendarEvents.reminds(c, "Dark Auction") && com.sbrat.feature.calendar.CalendarEvents.reminds(c, "Something new");
			com.sbrat.feature.calendar.CalendarEvents.setReminds(c, "Dark Auction", true);
			com.sbrat.feature.calendar.CalendarEvents.setReminds(c, com.sbrat.feature.calendar.CalendarEvents.OTHERS, false);
			long now = 10_000_000_000L, min = 60_000L;
			boolean due = com.sbrat.feature.calendar.CalendarEvents.due(now, now + 4 * min, 5, null) && !com.sbrat.feature.calendar.CalendarEvents.due(now, now + 6 * min, 5, null)
					&& !com.sbrat.feature.calendar.CalendarEvents.due(now, now - 1, 5, null) && !com.sbrat.feature.calendar.CalendarEvents.due(now, now + 4 * min, 5, now + 3 * min)
					&& com.sbrat.feature.calendar.CalendarEvents.due(now, now + 4 * min, 5, now - 56 * min);
			return first && due && com.sbrat.feature.calendar.CalendarEvents.reminds(c, "Dark Auction") && !com.sbrat.feature.calendar.CalendarEvents.reminds(c, "Something new");
		});
		check("dungeon recap", () -> {
			var won = com.sbrat.feature.dungeon.DungeonRecap.build(new com.sbrat.feature.dungeon.DungeonRecap.Recap("F7", true, 321_000, 333_000, 304, "S+", 82, 0),
					true, new com.sbrat.feature.solver.DungeonChests.RunProfit("Obsidian", 1_240_000, true)).stream().map(Component::getString).toList();
			var lost = com.sbrat.feature.dungeon.DungeonRecap.build(new com.sbrat.feature.dungeon.DungeonRecap.Recap("F7", false, -1, -1, 140, "", 30, 4),
					true, null).stream().map(Component::getString).toList();
			return won.equals(List.of("F7 done", "Time: 5:21  -12.0s", "Score: 304 S+", "Secrets: 82%", "Deaths: 0", "Chest profit: +1.24M  Obsidian"))
					&& lost.equals(List.of("F7 over", "Score: about 140 C", "Secrets: 30%", "Deaths: 4"));
		});
		check("play it safe turns outlines off and brings them back", () -> {
			SkyToolsConfig c = SkyToolsConfig.defaults();
			c.mining.goblinEsp = false; // off by hand: must stay off
			com.sbrat.config.SafePlay.set(c, true);
			boolean safe = com.sbrat.config.SafePlay.isOn(c) && !c.slayer.minibossEsp && !c.dungeons.starredMobsThroughWalls
					&& c.dungeons.starredMobs && c.misc.waypointsThroughWalls;
			c.slayer.minibossEsp = true; // turned back on by hand: not safe any more
			boolean noticed = !com.sbrat.config.SafePlay.isOn(c);
			com.sbrat.config.SafePlay.set(c, true);
			com.sbrat.config.SafePlay.set(c, false);
			return safe && noticed && c.slayer.minibossEsp && c.dungeons.starredMobsThroughWalls && !c.mining.goblinEsp
					&& !com.sbrat.config.SafePlay.isOn(c) && c.misc.playItSafeTurnedOff.isEmpty();
		});
		check("play it safe covers settings added in an update", () -> {
			SkyToolsConfig c = SkyToolsConfig.defaults();
			com.sbrat.config.SafePlay.set(c, true);
			c.misc.playItSafeVersion = 0; // saved before the Voidgloom lines existed
			c.slayer.beaconLine = true;
			com.sbrat.config.SafePlay.update(c);
			boolean off = !c.slayer.beaconLine && !c.slayer.headLine && com.sbrat.config.SafePlay.isOn(c);
			c.slayer.beaconLine = true; // by hand, after the update: stays on
			com.sbrat.config.SafePlay.update(c);
			boolean kept = c.slayer.beaconLine;
			com.sbrat.config.SafePlay.set(c, false);
			return off && kept && c.slayer.headLine;
		});
		{
			SkyTools.LOGGER.warn("Self-test problem with {}: {}", "Bob_the_player", new java.io.IOException("/home/bob").toString());
			com.sbrat.core.ErrorLog.once("Self-test box", new IllegalStateException("purse 123456789"));
			String r = com.sbrat.feature.misc.BugReport.text();
			SkyTools.LOGGER.info("Bug report:\n{}", r);
			String missing = "";
			for (String want : List.of("Minecraft ", "Self-test problem with {}: {} (IOException)", "Self-test box failed: IllegalStateException", "com.sbrat.SelfTest")) {
				if (!r.contains(want)) missing += "no \"" + want + "\" ";
			}
			for (String leak : List.of("Bob_the_player", "/home/", "123456789", Minecraft.getInstance().getUser().getName())) {
				if (r.contains(leak)) missing += "has \"" + leak + "\" ";
			}
			check("bug report has the versions and errors but nothing private", missing.isEmpty(), missing);
		}
		check("menu hotkeys know the number row on this Minecraft", () -> Keys.KEY_1 > 0 && Keys.KEY_9 > 0 && Keys.KEY_0 > 0
				&& Keys.KEY_MINUS > 0 && Keys.KEY_EQUALS > 0 && !com.sbrat.compat.Compat.isKeyDown(Keys.KEY_1));
		check("repeated errors are logged once", () -> {
			var e = new IllegalStateException("test");
			return com.sbrat.core.ErrorLog.firstTime("self-test", e) && !com.sbrat.core.ErrorLog.firstTime("self-test", e)
					&& com.sbrat.core.ErrorLog.firstTime("self-test", new ArithmeticException());
		});
		check("item data and lore read once per item", () -> {
			// items can't be built before a world loads, so check the components they're read from
			CompoundTag tag = new CompoundTag();
			tag.putString("id", "TEST_STICK");
			var data = net.minecraft.world.item.component.CustomData.of(tag);
			var lore = new net.minecraft.world.item.component.ItemLore(List.of(Component.literal("§7A stick."), Component.literal("§6§lLEGENDARY")));
			boolean first = SkyblockItems.dataOf(data).getStringOr("id", "").equals("TEST_STICK") && SkyblockItems.rarityOf(lore).equals("LEGENDARY")
					&& SkyblockItems.linesOf(lore).equals(List.of("A stick.", "LEGENDARY"));
			boolean same = SkyblockItems.dataOf(data) == SkyblockItems.dataOf(data) && SkyblockItems.linesOf(lore) == SkyblockItems.linesOf(lore);
			tag.putString("id", "OTHER_STICK");
			var other = net.minecraft.world.item.component.CustomData.of(tag);
			return first && same && SkyblockItems.dataOf(other).getStringOr("id", "").equals("OTHER_STICK")
					&& SkyblockItems.dataOf(data).getStringOr("id", "").equals("TEST_STICK");
		});
		valueTest();
		check("missing enchants respects groups and ultimates", () -> {
			com.sbrat.feature.item.MissingEnchants.parse("{\"enchants\":{\"SWORD\":[\"sharpness\",\"smite\",\"bane_of_arthropods\",\"critical\","
					+ "\"ultimate_wise\",\"ultimate_one_for_all\"]},\"enchant_pools\":[[\"sharpness\",\"smite\",\"bane_of_arthropods\"],"
					+ "[\"ultimate_wise\",\"ultimate_one_for_all\"]]}");
			String type = com.sbrat.feature.item.MissingEnchants.typeOf(List.of("Damage: +260", "", "a LEGENDARY DUNGEON SWORD a"));
			var noUlt = com.sbrat.feature.item.MissingEnchants.missing("SWORD", java.util.Set.of("sharpness"));
			var withUlt = com.sbrat.feature.item.MissingEnchants.missing("SWORD", java.util.Set.of("smite", "ultimate_wise"));
			return "SWORD".equals(type) && noUlt.equals(List.of("an Ultimate enchant", "Critical")) && withUlt.equals(List.of("Critical"));
		});
		check("dungeon door blocks and keys", () -> {
			var D = com.sbrat.feature.dungeon.DungeonDoors.class;
			boolean blocks = com.sbrat.feature.dungeon.DungeonDoors.kindOf("coal_block") == com.sbrat.feature.dungeon.DungeonDoors.Kind.WITHER
					&& com.sbrat.feature.dungeon.DungeonDoors.kindOf("red_terracotta") == com.sbrat.feature.dungeon.DungeonDoors.Kind.BLOOD
					&& com.sbrat.feature.dungeon.DungeonDoors.kindOf("stone_bricks") == null;
			com.sbrat.feature.dungeon.DungeonDoors.resetForTest();
			com.sbrat.feature.dungeon.DungeonDoors.handleChat("[287] Bob: I has obtained Wither Key lol");
			boolean ignoresChat = !com.sbrat.feature.dungeon.DungeonDoors.witherKeyReady();
			com.sbrat.feature.dungeon.DungeonDoors.handleChat("[MVP+] Bob has obtained Wither Key!");
			boolean wither = com.sbrat.feature.dungeon.DungeonDoors.witherKeyReady();
			com.sbrat.feature.dungeon.DungeonDoors.handleChat("Bob opened a WITHER door!");
			boolean used = !com.sbrat.feature.dungeon.DungeonDoors.witherKeyReady();
			com.sbrat.feature.dungeon.DungeonDoors.handleChat("A Blood Key was picked up!");
			boolean blood = com.sbrat.feature.dungeon.DungeonDoors.bloodKeyReady();
			com.sbrat.feature.dungeon.DungeonDoors.handleChat("The BLOOD DOOR has been opened!");
			boolean bloodUsed = !com.sbrat.feature.dungeon.DungeonDoors.bloodKeyReady();
			com.sbrat.feature.dungeon.DungeonDoors.resetForTest();
			return D != null && blocks && ignoresChat && wither && used && blood && bloodUsed;
		});
		check("command list: removed ones gone, the rest there", () -> {
			var d = new com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>();
			Commands.register(d);
			var top = new java.util.HashSet<String>();
			for (var n : d.getRoot().getChildren()) top.add(n.getName());
			var sub = new java.util.HashSet<String>();
			for (var n : d.getRoot().getChild("sbrat").getChildren()) sub.add(n.getName());
			boolean removed = !top.contains("rboop") && java.util.Collections.disjoint(sub,
					java.util.Set.of("copy", "mark", "marks", "classic", "config", "bzflips", "secrets"));
			boolean kept = top.containsAll(java.util.Set.of("sbrat", "sbr", "pd", "pv", "bz", "ahs"))
					&& sub.containsAll(java.util.Set.of("hud", "help", "party", "price", "sendcoords", "pv", "debug", "reload",
							// the commands listed in the README
							"crafting", "storage", "waypoints", "calendar", "mayor", "museum", "accessories", "hunting", "flips", "minions", "craftflips", "upgrades", "alert",
							"calc", "quest", "npc", "souls", "update", "refresh", "setup"));
			return removed && kept;
		});
		check("winter sea creature popups", () -> "REINDRAKE".equals(com.sbrat.feature.winter.JerryWorkshop.creatureFor("A Reindrake forms from the depths."))
				&& "YETI".equals(com.sbrat.feature.winter.JerryWorkshop.creatureFor("What is this creature!?"))
				&& "NUTCRACKER".equals(com.sbrat.feature.winter.JerryWorkshop.creatureFor("You found a forgotten Nutcracker laying beneath the ice."))
				&& "REINDRAKE".equals(com.sbrat.feature.winter.JerryWorkshop.creatureFor("WOAH! A Reindrake was summoned from the depths!"))
				&& com.sbrat.feature.winter.JerryWorkshop.creatureFor("[287] Bob: a reindrake spawned lol") == null
				&& com.sbrat.feature.winter.JerryWorkshop.creatureFor("It's a snowman! He looks harmless.") == null);
		check("gift names", () -> com.sbrat.feature.winter.JerryWorkshop.isGiftName("White Gift")
				&& com.sbrat.feature.winter.JerryWorkshop.isGiftName("Red Gift") && com.sbrat.feature.winter.JerryWorkshop.isGiftName("Jerry's Present")
				&& !com.sbrat.feature.winter.JerryWorkshop.isGiftName("Gifted Ticket") && !com.sbrat.feature.winter.JerryWorkshop.isGiftName("Enchanted Ice"));
		check("locraw reply read", () -> {
			com.sbrat.util.Locraw.read("{\"server\":\"mini123A\",\"gametype\":\"SKYBLOCK\",\"mode\":\"winter\",\"map\":\"Jerry's Workshop\"}");
			boolean ok = com.sbrat.util.Locraw.mode().equals("winter") && com.sbrat.util.Locraw.map().equals("Jerry's Workshop");
			com.sbrat.util.Locraw.read("{\"server\":\"lobby1\",\"gametype\":\"BEDWARS\",\"mode\":\"x\"}");
			return ok && com.sbrat.util.Locraw.mode().equals("winter"); // other games ignored
		});
		check("fairy souls: tick off the nearest", () -> {
			com.sbrat.feature.misc.FairySouls.parse("{\"//\":\"note\",\"winter\":[\"10,70,10\",\"200,80,200\",\"-50,90,30\"],\"Max Souls\":289}");
			var f = com.sbrat.feature.misc.FairySouls.foundOn("winter");
			f.clear();
			var near = new net.minecraft.world.phys.Vec3(11, 70, 9);
			boolean ticked = com.sbrat.feature.misc.FairySouls.markFoundNear("winter", near);
			boolean farIgnored = !com.sbrat.feature.misc.FairySouls.markFoundNear("winter", new net.minecraft.world.phys.Vec3(1000, 70, 1000));
			var left = com.sbrat.feature.misc.FairySouls.missing("winter", near);
			boolean ok = ticked && farIgnored && left.size() == 2 && f.contains("10,70,10")
					&& com.sbrat.feature.misc.FairySouls.isSoulMessage("SOUL! You found a Fairy Soul!")
					&& com.sbrat.feature.misc.FairySouls.isSoulMessage("You have already found that Fairy Soul!")
					&& com.sbrat.feature.misc.FairySouls.all("rift").size() == 1; // built-in extra NEU doesn't list
			f.clear();
			return ok;
		});
		// ---- 0.8.0: solvers, slayer, fishing, farming, foraging ----
		check("harp marks the button under the lowest note", () -> {
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			for (int c = 1; c <= 7; c++) stacks.set(36 + c, st("white_terracotta", "| Click!", 1, false));
			stacks.set(28, st("lime_wool", "", 1, false)); // right above button 37: click now
			stacks.set(12, st("red_wool", "", 1, false));  // two rows above button 39
			var notes = com.sbrat.feature.solver.Harp.notes(com.sbrat.feature.solver.ContainerSolver.Board.of(stacks));
			return notes.size() == 2 && notes.get(0)[0] == 37 && notes.get(0)[1] == 0 && notes.get(1)[0] == 39 && notes.get(1)[1] == 2
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Harp - Amazing Grace") instanceof com.sbrat.feature.solver.Harp
					&& !(com.sbrat.feature.solver.ContainerSolvers.forTitle("Harpy") instanceof com.sbrat.feature.solver.Harp);
		});
		check("spirit leap menu names and deaths", () -> com.sbrat.feature.solver.LeapMenu.playerName("[MVP+] Steve").equals("Steve")
				&& com.sbrat.feature.solver.LeapMenu.playerName("Steve").equals("Steve")
				&& com.sbrat.feature.solver.LeapMenu.deadInTab(java.util.List.of("[42] Steve (DEAD)"), "Steve")
				&& !com.sbrat.feature.solver.LeapMenu.deadInTab(java.util.List.of("[42] Steve2 (DEAD)", "[40] Steve (Mage XL)"), "Steve")
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Spirit Leap") instanceof com.sbrat.feature.solver.LeapMenu
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Teleport to Player") instanceof com.sbrat.feature.solver.LeapMenu);
		check("sharpshooter, vacuum, crafting room mirror", () -> com.sbrat.feature.dungeon.Devices.sharpWasHit("emerald_block", "blue_terracotta")
				&& !com.sbrat.feature.dungeon.Devices.sharpWasHit("blue_terracotta", "emerald_block")
				&& com.sbrat.feature.farming.PestLocator.isVacuum("INFINI_VACUUM_HOOVERIUS") && !com.sbrat.feature.farming.PestLocator.isVacuum("HOE")
				&& Math.abs(com.sbrat.feature.rift.Mirrorverse.mirror(new net.minecraft.world.phys.Vec3(0, 0, -120)).z - (-113)) < 1e-9
				&& com.sbrat.feature.rift.Mirrorverse.safeBlocks().size() == 200);
		check("chronomatron remembers the chain", () -> {
			var s = new com.sbrat.feature.solver.Experiments.Chronomatron();
			s.reset();
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			stacks.set(20, st("red_terracotta", "", 1, false));
			stacks.set(21, st("blue_terracotta", "", 1, false));
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			// round 1: red lights up, then the timer starts
			s.slotChanged(20, st("red_terracotta", "", 1, true));
			s.slotChanged(49, st("clock", "Timer: 10s", 1, false));
			var o1 = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, o1);
			boolean round1 = o1.marks.containsKey(20) && !o1.marks.containsKey(21);
			s.clicked(20, 0, board);
			s.slotChanged(49, st("clock", "Remember the pattern!", 1, false));
			// round 2: red again (known), then blue (new)
			s.slotChanged(20, st("red_terracotta", "", 1, true));
			s.slotChanged(20, st("red_terracotta", "", 1, false));
			s.slotChanged(21, st("blue_terracotta", "", 1, true));
			s.slotChanged(49, st("clock", "Timer: 9s", 1, false));
			var o2 = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, o2);
			s.clicked(20, 0, board);
			var o3 = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, o3);
			return round1 && s.chain().equals(java.util.List.of("red", "blue")) && o2.marks.containsKey(20) && o3.marks.containsKey(21);
		});
		check("ultrasequencer shows hidden numbers", () -> {
			var s = new com.sbrat.feature.solver.Experiments.Ultrasequencer();
			s.reset();
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			stacks.set(49, st("glowstone", "Remember the pattern!", 1, false));
			stacks.set(10, st("lime_dye", "1", 1, false));
			stacks.set(12, st("lime_dye", "2", 2, false));
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			s.tick(board);
			stacks.set(49, st("clock", "Timer: 5s", 1, false));
			stacks.set(10, st("lime_stained_glass_pane", " ", 1, false));
			stacks.set(12, st("lime_stained_glass_pane", " ", 1, false));
			s.tick(board);
			var o = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, o);
			boolean first = s.showing() && o.reveals.containsKey(10) && o.reveals.containsKey(12) && o.marks.containsKey(10);
			s.clicked(10, 0, board);
			return first && s.next() == 2;
		});
		check("superpairs remembers cards", () -> {
			var s = new com.sbrat.feature.solver.Experiments.Superpairs();
			s.reset();
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			stacks.set(10, st("cyan_stained_glass", "Click any button!", 1, false));
			stacks.set(16, st("cyan_stained_glass", "Click any button!", 1, false));
			s.tick(board);
			stacks.set(10, st("diamond", "Diamond", 1, false));
			s.tick(board);
			stacks.set(10, st("cyan_stained_glass", "Click any button!", 1, false));
			stacks.set(16, st("diamond", "Diamond", 1, false));
			s.tick(board);
			stacks.set(16, st("cyan_stained_glass", "Click any button!", 1, false));
			var o = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, o);
			return o.reveals.size() == 2 && o.marks.containsKey(10) && o.marks.containsKey(16);
		});
		check("terminal solvers", () -> {
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(45);
			stacks.set(10, st("red_stained_glass_pane", " ", 3, false));
			stacks.set(11, st("red_stained_glass_pane", " ", 1, false));
			stacks.set(12, st("lime_stained_glass_pane", " ", 2, false));
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			var order = new com.sbrat.feature.solver.Terminals.Order();
			var o = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			order.draw(board, o);
			boolean orderOk = order.matches("Click in order!") && o.marks.containsKey(11) && !o.marks.containsKey(12);
			var sw = new com.sbrat.feature.solver.Terminals.StartsWith();
			boolean swMatch = sw.matches("What starts with: 'B'?");
			var s2 = com.sbrat.feature.solver.ContainerSolver.Board.blank(45);
			s2.set(10, st("bone", "Bone", 1, false));
			s2.set(11, st("apple", "Apple", 1, false));
			var o2 = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			sw.draw(com.sbrat.feature.solver.ContainerSolver.Board.of(s2), o2);
			// a click hides an item, but not in the next terminal; a nether star shines without being done
			var s2b = com.sbrat.feature.solver.ContainerSolver.Board.of(s2);
			sw.clicked(10, 0, s2b);
			var hidden = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			sw.draw(s2b, hidden);
			s2.set(10, st("nether_star", "Nether Star", 1, true));
			s2.set(11, st("nether_wart", "Nether Wart", 1, true));
			sw.matches("What starts with: 'N'?");
			var next = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			sw.draw(com.sbrat.feature.solver.ContainerSolver.Board.of(s2), next);
			if (!hidden.marks.isEmpty() || !next.marks.containsKey(10) || next.marks.containsKey(11)) return false;
			var s3 = com.sbrat.feature.solver.ContainerSolver.Board.blank(45);
			s3.set(10, st("red_stained_glass_pane", " ", 1, false));
			s3.set(11, st("red_stained_glass_pane", " ", 1, false));
			s3.set(12, st("red_stained_glass_pane", " ", 1, false));
			s3.set(13, st("orange_stained_glass_pane", " ", 1, false));
			s3.set(14, st("blue_stained_glass_pane", " ", 1, false));
			var clicks = com.sbrat.feature.solver.Terminals.SameColor.clicks(com.sbrat.feature.solver.ContainerSolver.Board.of(s3));
			return orderOk && swMatch && o2.marks.containsKey(10) && !o2.marks.containsKey(11)
					&& com.sbrat.feature.solver.Terminals.SelectColor.target("LIGHT BLUE").equals("light_blue")
					&& com.sbrat.feature.solver.Terminals.SelectColor.target("SILVER").equals("light_gray")
					&& clicks.get(13) == -1 && clicks.get(14) == 1 && !clicks.containsKey(10)
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Select all the RED items!") instanceof com.sbrat.feature.solver.Terminals.SelectColor
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Chronomatron (Supreme)") instanceof com.sbrat.feature.solver.Experiments.Chronomatron;
		});
		check("dungeon chest profit", () -> com.sbrat.feature.solver.DungeonChests.cost(java.util.List.of("Contents", " Wither Essence x20", "", "Cost", "250,000 Coins", "")) == 250_000
				&& com.sbrat.feature.solver.DungeonChests.cost(java.util.List.of("Cost", "FREE")) == 0
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Catacombs - Floor VII") instanceof com.sbrat.feature.solver.DungeonChests.Croesus
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Master Mode Catacombs - Floor VII") instanceof com.sbrat.feature.solver.DungeonChests.Croesus
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Bedrock Chest") instanceof com.sbrat.feature.solver.DungeonChests.RewardChest
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Paid Chest Chest") instanceof com.sbrat.feature.solver.DungeonChests.KuudraChest
				&& com.sbrat.feature.solver.DungeonChests.cost(java.util.List.of("Cost", "Infernal Kuudra Key", "")) >= 3_000_000
				&& com.sbrat.feature.solver.DungeonChests.kuudraKeyPrice("Not a key") == 0
				&& com.sbrat.feature.solver.DungeonChests.contents(java.util.List.of("Contents", "Not a real item", "", "Cost", "250,000 Coins")).stream().noneMatch(com.sbrat.feature.solver.ChestRanking.Item::priced)
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Kuudra - Infernal") instanceof com.sbrat.feature.solver.DungeonChests.Croesus
				&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Croesus") instanceof com.sbrat.feature.solver.DungeonChests.CroesusRuns
				&& com.sbrat.feature.solver.DungeonChests.CroesusRuns.state(java.util.List.of("No Chests Opened!")) == 1
				&& com.sbrat.feature.solver.DungeonChests.opened(java.util.List.of("", "Already opened!")));
		check("trivia, weirdos, blaze", () -> {
			var p = com.sbrat.feature.dungeon.Puzzles.class;
			boolean trivia = com.sbrat.feature.dungeon.Puzzles.answersFor("What is the status of Livid?").equals(java.util.List.of("Master Necromancer"))
					&& com.sbrat.feature.dungeon.Puzzles.feedTrivia("     What is the name of Rick's brother?").equals(java.util.List.of("Pat"))
					&& com.sbrat.feature.dungeon.Puzzles.answersFor("What SkyBlock year is it?").getFirst().startsWith("Year ");
			com.sbrat.feature.dungeon.Puzzles.feedTrivia("[STATUE] Oruo the Omniscient: Yikes");
			boolean weirdos = com.sbrat.feature.dungeon.Puzzles.WEIRDO.matcher("[NPC] Baxter: My chest has the reward and I'm telling the truth!").matches()
					&& com.sbrat.feature.dungeon.Puzzles.WEIRDO.matcher("[NPC] Hope: Both of them are telling the truth. Also, Ardis has the reward in their chest!").matches()
					&& !com.sbrat.feature.dungeon.Puzzles.WEIRDO.matcher("[NPC] Baxter: The reward is in my chest!").matches();
			boolean blaze = com.sbrat.feature.dungeon.Puzzles.blazeHealth("[Lv15] Blaze 3,200/3,200❤") == 3200
					&& com.sbrat.feature.dungeon.Puzzles.blazeHealth("Zombie 100/100❤") == -1;
			return p != null && trivia && weirdos && blaze;
		});
		check("creeper beams (with the middle one), weirdo chest, rooms, tic tac toe", () -> {
			var c = new net.minecraft.world.phys.Vec3(0.5, 75.75, 0.5);
			var targets = java.util.List.of(new net.minecraft.core.BlockPos(5, 76, 0), new net.minecraft.core.BlockPos(-5, 75, 0),
					new net.minecraft.core.BlockPos(0, 76, 6), new net.minecraft.core.BlockPos(0, 75, -5),
					new net.minecraft.core.BlockPos(10, 80, 10), new net.minecraft.core.BlockPos(12, 80, 10));
			var beams = com.sbrat.feature.dungeon.Puzzles.solveBeams(c, targets);
			// The middle beam: the ceiling lantern straight above down to the one the creeper stands on.
			var withBase = new java.util.ArrayList<>(targets);
			withBase.add(new net.minecraft.core.BlockPos(0, 74, 0));
			withBase.add(new net.minecraft.core.BlockPos(0, 86, 0));
			var all = com.sbrat.feature.dungeon.Puzzles.solveBeams(c, withBase);
			boolean middle = all.size() == 3 && all.stream().anyMatch(p -> p[0].getX() == 0 && p[0].getZ() == 0 && p[1].getX() == 0 && p[1].getZ() == 0);
			// Three Weirdos: the middle one's own chest, not the neighbour's that's also within reach.
			var npc = new net.minecraft.core.BlockPos(15, 69, 25);
			var own = com.sbrat.feature.dungeon.Puzzles.ownChest(npc, java.util.List.of(new net.minecraft.core.BlockPos(14, 69, 24),
					new net.minecraft.core.BlockPos(16, 69, 25), new net.minecraft.core.BlockPos(18, 69, 24)));
			boolean weirdo = new net.minecraft.core.BlockPos(16, 69, 25).equals(own);
			boolean rooms = com.sbrat.feature.dungeon.RoomFrame.sameRoom(new net.minecraft.core.BlockPos(-185, 74, -185), new net.minecraft.core.BlockPos(-200, 69, -170))
					&& !com.sbrat.feature.dungeon.RoomFrame.sameRoom(new net.minecraft.core.BlockPos(-185, 69, -185), new net.minecraft.core.BlockPos(-167, 69, -185));
			if (!middle || !weirdo || !rooms) return false;
			char[][] block = {{'X', 'X', 0}, {0, 'O', 0}, {0, 0, 0}};
			int[] b = com.sbrat.feature.dungeon.Puzzles.bestMove(block);
			char[][] win = {{'X', 'X', 0}, {'O', 'O', 0}, {0, 0, 'X'}};
			int[] w = com.sbrat.feature.dungeon.Puzzles.bestMove(win);
			return beams.size() == 2 && b != null && b[0] == 0 && b[1] == 2 && w != null && w[0] == 1 && w[1] == 2;
		});
		check("room frame: grid, rotation, doors", () -> {
			boolean grid = com.sbrat.feature.dungeon.RoomFrame.corner(-185) == -200 && com.sbrat.feature.dungeon.RoomFrame.corner(-201) == -232
					&& com.sbrat.feature.dungeon.RoomFrame.corner(-169) == -200 && com.sbrat.feature.dungeon.RoomFrame.corner(-168) == -168;
			boolean ok = grid;
			for (var d : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH,
					net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST}) {
				var f = new com.sbrat.feature.dungeon.RoomFrame(-200, -136, d);
				var rel = new net.minecraft.core.BlockPos(3, 70, 7);
				ok &= f.relative(f.actual(3, 70, 7)).equals(rel) && f.contains(f.actual(3, 70, 7)) && !f.contains(f.actual(15, 70, -1));
			}
			var east = new com.sbrat.feature.dungeon.RoomFrame(-200, -136, net.minecraft.core.Direction.EAST);
			var north = new com.sbrat.feature.dungeon.RoomFrame(-200, -136, net.minecraft.core.Direction.NORTH);
			return ok && east.actual(15, 70, -1).equals(new net.minecraft.core.BlockPos(-169, 70, -121))
					&& north.actual(15, 70, -1).equals(new net.minecraft.core.BlockPos(-185, 70, -137));
		});
		check("ice fill, ice path, boulder, teleport maze", () -> {
			boolean[][] ice = {{true, false, false}, {false, false, false}, {false, false, true}};
			var fill = com.sbrat.feature.dungeon.RoomPuzzles.solveIceFill(ice);
			boolean fillOk = fill.size() == 7 && java.util.Arrays.equals(fill.getFirst(), new int[]{2, 1}) && java.util.Arrays.equals(fill.getLast(), new int[]{0, 1});
			var slide = com.sbrat.feature.dungeon.RoomPuzzles.solveIcePath(new boolean[17][17], 16, 8);
			boolean slideOk = slide.size() == 2 && java.util.Arrays.equals(slide.getLast(), new int[]{0, 8});
			char[][] boulders = new char[7][7];
			for (char[] row : boulders) java.util.Arrays.fill(row, '.');
			java.util.Arrays.fill(boulders[5], 'B');
			var walk = com.sbrat.feature.dungeon.RoomPuzzles.solveBoulder(boulders); // must push one boulder up
			boolean boulderOk = !walk.isEmpty() && walk.getFirst()[0] == 6 && walk.getLast()[0] == 0;
			var pads = java.util.List.of(new net.minecraft.core.BlockPos(15, 69, 12), new net.minecraft.core.BlockPos(15, 69, 14),
					new net.minecraft.core.BlockPos(4, 69, 6), new net.minecraft.core.BlockPos(26, 69, 6), new net.minecraft.core.BlockPos(4, 69, 28));
			var center = new net.minecraft.world.phys.Vec3(15.5, 69, 15.5);
			var none = com.sbrat.feature.dungeon.RoomPuzzles.finalPad(pads, java.util.Set.of(pads.get(2)), center);
			var last = com.sbrat.feature.dungeon.RoomPuzzles.finalPad(pads, java.util.Set.of(pads.get(2), pads.get(3)), center);
			return fillOk && slideOk && boulderOk && none == null && pads.get(4).equals(last);
		});
		check("accessory helper", () -> com.sbrat.feature.item.Accessories.family("SPEED_RING").equals("SPEED")
				&& com.sbrat.feature.item.Accessories.missing(java.util.stream.Stream.of("SPEED_TALISMAN", "SPEED_ARTIFACT", "WOLF_PAW", "CAT_TALISMAN")
								.map(com.sbrat.data.AccessoryBook::get).toList(),
						java.util.List.of(com.sbrat.feature.item.Accessories.Owned.plain("SPEED_RING", false), com.sbrat.feature.item.Accessories.Owned.plain("CAT_TALISMAN", true)))
						.stream().map(com.sbrat.data.AccessoryBook.Accessory::id).toList().equals(java.util.List.of("SPEED_ARTIFACT", "WOLF_PAW")));
		check("head textures, thunder sparks, bait", () -> {
			String b64 = java.util.Base64.getEncoder().encodeToString(
					"{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/ABC123def\"}}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
			boolean tex = com.sbrat.util.SkyblockItems.textureHash(b64).equals("abc123def")
					&& com.sbrat.util.SkyblockItems.textureHash("%%%not base64").isEmpty();
			Object[] bait = com.sbrat.feature.fishing.Bait.read(" Carrot Bait ", java.util.List.of("Fishing bait", "Bait Remaining: 1,049"));
			Object[] none = com.sbrat.feature.fishing.Bait.read("SkyBlock Menu", java.util.List.of("View all of your SkyBlock progress"));
			return tex && "Carrot Bait".equals(bait[0]) && (int) bait[1] == 1049 && "".equals(none[0]);
		});
		check("dojo tests", () -> {
			var d = com.sbrat.feature.crimson.Dojo.class;
			com.sbrat.feature.crimson.Dojo.reset();
			com.sbrat.feature.crimson.Dojo.onChat("Test of Force OBJECTIVES"); // not in the arena yet
			boolean ignored = com.sbrat.feature.crimson.Dojo.test().isEmpty();
			com.sbrat.feature.crimson.Dojo.onChat(com.sbrat.feature.crimson.Dojo.START);
			com.sbrat.feature.crimson.Dojo.onChat("Test of Mastery OBJECTIVES");
			boolean started = com.sbrat.feature.crimson.Dojo.test().equals("Mastery");
			com.sbrat.feature.crimson.Dojo.onChat("CHALLENGE COMPLETED");
			boolean ended = com.sbrat.feature.crimson.Dojo.test().isEmpty();
			return d != null && ignored && started && ended && com.sbrat.feature.crimson.Dojo.isNegative("-1,500")
					&& !com.sbrat.feature.crimson.Dojo.isNegative("+500") && !com.sbrat.feature.crimson.Dojo.isNegative("500");
		});
		check("carnival and faction quests", () -> {
			int[] gold = com.sbrat.feature.events.Carnival.zombieType(net.minecraft.world.item.Items.GOLDEN_HELMET);
			var quests = com.sbrat.feature.crimson.FactionQuests.parse(java.util.List.of("Area: Crimson Isle", "Faction Quests:",
					" ✔ Kill Ashfang", " ✖ Catch Lava Horse x2", "", " ✖ Not a quest"));
			return gold != null && gold[0] == 80 && com.sbrat.feature.events.Carnival.zombieType(net.minecraft.world.item.Items.STONE) == null
					&& quests.size() == 2 && quests.get(0).done() && quests.get(1).amount() == 2 && !quests.get(1).done()
					&& quests.get(1).name().equals("Catch Lava Horse");
		});
		check("quest helper", () -> {
			var obj = com.sbrat.feature.misc.QuestHelper.parse(java.util.List.of("12/21/26 m12A", "", "⏣ Village", "",
					"Objective", "Talk to the Carpenter", "", "www.hypixel.net"));
			var wrapped = com.sbrat.feature.misc.QuestHelper.parse(java.util.List.of("Objective", "Give 10 Wheat to", "Farmer John"));
			return obj.equals(java.util.List.of("Talk to the Carpenter"))
					&& com.sbrat.feature.misc.QuestHelper.npcFor(obj).equals("Carpenter")
					&& com.sbrat.feature.misc.QuestHelper.npcFor(wrapped).equals("Farmer John")
					&& com.sbrat.feature.misc.QuestHelper.npcFor(java.util.List.of("Collect 10 Oak Wood (3/10)")).isEmpty()
					&& com.sbrat.feature.misc.QuestHelper.parse(java.util.List.of("Purse: 100", "")).isEmpty()
					&& com.sbrat.feature.misc.QuestHelper.nameMatches("Carpenter", "Carpenter")
					&& !com.sbrat.feature.misc.QuestHelper.nameMatches("CLICK", "Carpenter");
		});
		check("quest guides and npc locations", () -> {
			var dean = com.sbrat.feature.misc.NpcLocations.find("crimson_isle", "dean");
			var mentioned = com.sbrat.feature.misc.NpcLocations.mentionedIn("Bring the letter to Queen Nyx", "crimson_isle");
			var guides = com.sbrat.feature.misc.QuestGuides.all();
			boolean located = true;
			for (var g : guides) {
				for (var s : g.steps()) {
					// Captain Ahone isn't in NEU's NPC list; his name tag is still found when he's in sight.
					if (s.npc().isEmpty() || s.at() != null || s.npc().equals("Captain Ahone")) continue;
					if (com.sbrat.feature.misc.NpcLocations.find(s.island(), s.npc()) == null) located = false;
				}
			}
			var mage = com.sbrat.feature.misc.QuestGuides.byId("mage");
			var nyx = com.sbrat.feature.misc.QuestHelper.forStep(mage.steps().get(1));
			return dean != null && dean.pos().getZ() == -882 && mentioned != null && mentioned.name().equals("Queen Nyx")
					&& guides.size() >= 10 && located
					&& com.sbrat.feature.misc.QuestGuides.advanceFor(mage, 0, "Queen Nyx") == 1
					&& com.sbrat.feature.misc.QuestGuides.advanceFor(mage, 0, "Dean") == -1
					&& com.sbrat.feature.misc.QuestGuides.advanceFor(mage, 1, "Dean") == -1
					&& com.sbrat.feature.misc.QuestGuides.startingWith("Lapis Miner", "mining_2", java.util.Set.of()).id().equals("helpful_miner")
					&& com.sbrat.feature.misc.QuestGuides.NPC_CHAT.matcher("[NPC] Dean: Perfect, well then").matches()
					&& nyx != null && nyx.pos() != null && nyx.island().equals("crimson_isle")
					&& com.sbrat.feature.misc.QuestHelper.wrap("aaa bbb ccc", 7).equals(java.util.List.of("aaa bbb", "ccc"));
		});
		secretWaypointTests();
		fruitDiggingTests();
		menuAndLookTests();
		check("attribute shard helper", () -> {
			var d = com.sbrat.feature.hunting.Shards.parse("{\"attribute_levelling\":{\"COMMON\":[1,3,5,6,7,8,10,14,18,24]},"
					+ "\"attributes\":[{\"bazaarName\":\"SHARD_GROVE\",\"displayName\":\"Grove\",\"rarity\":\"COMMON\",\"abilityName\":\"Nature Elemental\"}]}");
			var byName = com.sbrat.feature.hunting.Shards.find("Grove Shard", java.util.List.of(), d);
			var byAbility = com.sbrat.feature.hunting.Shards.find("Nature Elemental V", java.util.List.of(), d);
			var byLore = com.sbrat.feature.hunting.Shards.find("Something", java.util.List.of("Nature Elemental III (Forest)"), d);
			int[] costs = d.levels().get("COMMON");
			return byName != null && byName.bazaarId().equals("SHARD_GROVE") && byAbility == byName && byLore == byName
					&& com.sbrat.feature.hunting.Shards.level("Nature Elemental V", java.util.List.of()) == 5
					&& com.sbrat.feature.hunting.Shards.level("Grove", java.util.List.of("Nature Elemental IX (Forest)")) == 9
					&& com.sbrat.feature.hunting.Shards.toMax(costs, 8, 2) == 2 + 24
					&& com.sbrat.feature.hunting.Shards.toMax(costs, 0, 0) == 96 && com.sbrat.feature.hunting.Shards.toMax(costs, 10, 0) == 0
					&& com.sbrat.feature.hunting.Shards.stillToBuy(96, 40) == 56 && com.sbrat.feature.hunting.Shards.stillToBuy(26, 30) == 0
					&& com.sbrat.feature.hunting.Shards.MENU.matcher("(2/3) Hunting Box").matches() && com.sbrat.feature.hunting.Shards.MENU.matcher("Attribute Menu").matches()
					&& com.sbrat.feature.hunting.Shards.OWNED.matcher("Owned: 1,729 Shards").matches()
					&& com.sbrat.feature.hunting.Shards.SYPHON.matcher("Syphon 3 shards to level up!").matches();
		});
		check("museum and anvil", () -> {
			var data = com.sbrat.feature.item.Museum.parse("{\"sets_to_items\":{\"SUPERIOR_DRAGON_ARMOR\":[\"SUPERIOR_DRAGON_HELMET\",\"SUPERIOR_DRAGON_BOOTS\"],"
					+ "\"FARM_SUIT\":[\"FARM_SUIT_HELMET\"]},\"set_exceptions\":{},\"itemToXp\":{\"SUPERIOR_DRAGON_ARMOR\":30,\"HYPERION\":5},\"mapped_ids\":{\"STARRED_BAT_WAND\":\"BAT_WAND\"}}");
			boolean museum = com.sbrat.feature.item.Museum.setId("Superior Dragon Armor", data).equals("SUPERIOR_DRAGON_ARMOR")
					&& com.sbrat.feature.item.Museum.setId("Farm Suit", data).equals("FARM_SUIT")
					&& com.sbrat.feature.item.Museum.setId("Nonsense", data).isEmpty()
					&& data.pieceToSet().get("SUPERIOR_DRAGON_BOOTS").equals("SUPERIOR_DRAGON_ARMOR")
					&& com.sbrat.feature.item.Museum.validSlot(10) && com.sbrat.feature.item.Museum.validSlot(43)
					&& !com.sbrat.feature.item.Museum.validSlot(9) && !com.sbrat.feature.item.Museum.validSlot(44)
					&& com.sbrat.feature.item.Museum.isMuseum("Museum ➜ Weapons") && !com.sbrat.feature.item.Museum.isMuseum("Bob's Museum")
					&& data.mappedIds().get("STARRED_BAT_WAND").equals("BAT_WAND") && data.xp().get("SUPERIOR_DRAGON_ARMOR") == 30 && data.xp().get("HYPERION") == 5
					&& com.sbrat.feature.item.Museum.estimateLines(new com.sbrat.feature.item.Museum.Estimate(Double.NaN, 0, 0), 5).get(1).getString().contains("not on the AH")
					&& com.sbrat.feature.item.Museum.estimateLines(new com.sbrat.feature.item.Museum.Estimate(1_000_000, 0, 0), 0).size() == 2
					&& com.sbrat.feature.item.Museum.estimateLines(new com.sbrat.feature.item.Museum.Estimate(1_000_000, 4, 4), 10).get(2).getString().contains("per XP")
					&& com.sbrat.feature.item.Museum.estimateLines(new com.sbrat.feature.item.Museum.Estimate(1_000_000, 4, 4), 10).get(1).getString().contains("4 pieces")
					&& com.sbrat.feature.item.Museum.estimateLines(new com.sbrat.feature.item.Museum.Estimate(1_000_000, 3, 4), 10).get(1).getString().contains("3 of 4");
			String a = com.sbrat.feature.solver.MoreMenus.Anvil.combineKey("ENCHANTED_BOOK", java.util.Map.of("sharpness", 5));
			boolean anvil = a.equals(com.sbrat.feature.solver.MoreMenus.Anvil.combineKey("ENCHANTED_BOOK", java.util.Map.of("sharpness", 5)))
					&& !a.equals(com.sbrat.feature.solver.MoreMenus.Anvil.combineKey("ENCHANTED_BOOK", java.util.Map.of("sharpness", 4)))
					&& com.sbrat.feature.solver.MoreMenus.Anvil.combineKey("HYPERION", java.util.Map.of()).equals("HYPERION");
			return museum && anvil;
		});
		check("recipe browser search", () -> {
			java.util.function.BiFunction<String, String, com.sbrat.data.ItemRepo.Info> info = (id, name) ->
					new com.sbrat.data.ItemRepo.Info(id, name, "COMMON", 0, "", "STONE", 0, "", "", "", false, false, false);
			var found = com.sbrat.feature.item.RecipeBrowserScreen.search(java.util.List.of(info.apply("ENCHANTED_DIAMOND", "Enchanted Diamond"),
					info.apply("DIAMOND", "Diamond"), info.apply("STONE", "Stone")), "dia");
			return found.equals(java.util.List.of("DIAMOND", "ENCHANTED_DIAMOND"));
		});
		check("diana next-burrow guess", () -> {
			var burrow = com.sbrat.feature.events.Diana.BURROW;
			return com.sbrat.feature.events.Burrows.isSpade("ANCESTRAL_SPADE") && com.sbrat.feature.events.Burrows.isSpade("ARCHAIC_SPADE")
					&& com.sbrat.feature.events.Burrows.isSpade("DEIFIC_SPADE") && !com.sbrat.feature.events.Burrows.isSpade("")
					&& burrow.matcher("You dug out a Griffin Burrow! (3/8)").find()
					&& burrow.matcher("You finished the Griffin burrow chain! (10/10)").find();
		});
		check("diana waypoint cleanup", () -> {
			// a live burrow stays, a silent one next to you goes, a far one is kept for a while, stray crits go quickly
			return !com.sbrat.feature.events.Burrows.expired(true, 1000, 60_000, 5) && com.sbrat.feature.events.Burrows.expired(true, 11_000, 11_000, 5)
					&& !com.sbrat.feature.events.Burrows.expired(true, 60_000, 0, 5) // no spade in hand: burrows are silent
					&& !com.sbrat.feature.events.Burrows.expired(true, 60_000, 60_000, 80) && com.sbrat.feature.events.Burrows.expired(true, 601_000, 0, 80)
					&& com.sbrat.feature.events.Burrows.expired(false, 31_000, 0, 80);
		});
		check("crop milestone ETA", () -> com.sbrat.feature.solver.MoreMenus.CropMilestones.milestoneLeft(
						java.util.List.of("Harvest Wheat crops!", "Progress to Tier 15: 42.4%", "------------- 21.2k/50k")) == 28800
				&& com.sbrat.feature.solver.MoreMenus.CropMilestones.milestoneLeft(java.util.List.of("Max tier reached!")) == -1
				&& com.sbrat.feature.farming.Garden.cropOfTool("THEORETICAL_HOE_WARTS_2").equals("Nether Wart")
				&& com.sbrat.feature.farming.Garden.cropOfTool("COCO_CHOPPER").equals("Cocoa Beans")
				&& com.sbrat.feature.farming.Garden.cropOfTool("CACTUS_KNIFE_3").equals("Cactus")
				&& com.sbrat.feature.farming.Garden.cropOfTool("THEORETICAL_HOE_WILD_ROSE_1").equals("Wild Rose")
				&& com.sbrat.feature.farming.Garden.cropOfTool("ASPECT_OF_THE_END").isEmpty()
				&& com.sbrat.feature.farming.Garden.eta(72.4).equals("1h 12m") && com.sbrat.feature.farming.Garden.eta(0.2).equals("1m"));
		check("shard tracker", () -> {
			com.sbrat.feature.hunting.Hunting.clearShards();
			com.sbrat.feature.hunting.Hunting.onChat("CAPTURE! You caught a Mudfish and gained a Mudfish Shard!");
			com.sbrat.feature.hunting.Hunting.onChat("CAPTURE! You caught an Ent and gained 3x Ent Shard!");
			com.sbrat.feature.hunting.Hunting.onChat("[MVP+] Bob: CAPTURE! You caught a Mudfish and gained a Mudfish Shard!");
			boolean ok = com.sbrat.feature.hunting.Hunting.shards("Mudfish") == 1 && com.sbrat.feature.hunting.Hunting.shards("Ent") == 3;
			com.sbrat.feature.hunting.Hunting.clearShards();
			return ok;
		});
		check("crimson minibosses and dojo", () -> "Barbarian Duke X".equals(com.sbrat.feature.crimson.Minibosses.minibossDown("  BARBARIAN DUKE X DOWN!  "))
				&& "Mage Outlaw".equals(com.sbrat.feature.crimson.Minibosses.minibossDown("MAGE OUTLAW DOWN!"))
				&& com.sbrat.feature.crimson.Minibosses.minibossDown("Bob: BLADESOUL DOWN!") == null
				&& com.sbrat.feature.combat.MobHighlights.disciplineColor("Zombie Gold", "GOLD_SWORD") == 0xFFD700
				&& com.sbrat.feature.combat.MobHighlights.disciplineColor("Zombie Gold", "IRON_SWORD") == -1
				&& com.sbrat.feature.combat.MobHighlights.disciplineColor("Zombie Diamond", "ASPECT_OF_THE_END") == -1);
		check("recipes, craft cost, storage overlay", () -> {
			var r = com.sbrat.data.Recipes.parse("{\"recipe\":{\"A1\":\"ENCHANTED_DIAMOND:32\",\"A2\":\"\",\"B1\":\"ENCHANTED_DIAMOND:32\",\"C3\":\"STICK:1\"}}");
			boolean parsed = r.get("ENCHANTED_DIAMOND") == 64 && r.get("STICK") == 1 && r.size() == 2
					&& com.sbrat.data.Recipes.parse("{\"displayname\":\"x\"}").isEmpty() && com.sbrat.data.Recipes.parse("oops").isEmpty();
			String line = com.sbrat.feature.item.CraftCost.line(new double[]{1_000_000, 0}, 1_300_000).getString();
			var d = new com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>();
			Commands.register(d);
			boolean cmds = d.getRoot().getChild("sbrat").getChild("storage") != null && d.getRoot().getChild("sbrat").getChild("crafting") != null;
			var multi = com.sbrat.data.Recipes.parseAll("{\"recipes\":[{\"type\":\"crafting\",\"B2\":\"DIAMOND_BLOCK:32\",\"count\":9}]}", "ENCHANTED_DIAMOND");
			boolean crafting = multi.size() == 1 && multi.get(0).makes() == 9
					&& com.sbrat.feature.item.RecipeBrowserScreen.craftsFor(10, 9) == 2 && com.sbrat.feature.item.RecipeBrowserScreen.craftsFor(9, 9) == 1
					&& com.sbrat.core.Keybinds.craftingMenu != null
					&& com.sbrat.core.Keybinds.craftingMenu.getDefaultKey().getValue() == com.sbrat.compat.Keys.KEY_O;
			return parsed && crafting && line.startsWith("Craft cost: ") && line.contains("crafting saves") && cmds
					&& com.sbrat.feature.item.StorageOverlayScreen.matches(net.minecraft.world.item.ItemStack.EMPTY, "");
		});
		check("dungeon score, slayer rng, mining event, cookie, burrows", () -> {
			var full = new com.sbrat.feature.dungeon.DungeonScore.Input("F7", 100, 100, 30, 5, 0, 0, 500, true, false);
			var mid = new com.sbrat.feature.dungeon.DungeonScore.Input("F7", 50, 80, 24, 0, 2, 1, 1000, false, false);
			int s1 = com.sbrat.feature.dungeon.DungeonScore.score(full), s2 = com.sbrat.feature.dungeon.DungeonScore.score(mid);
			boolean score = s1 == 307 && com.sbrat.feature.dungeon.DungeonScore.rank(s1).equals("S+") && s2 == 233 && com.sbrat.feature.dungeon.DungeonScore.rank(s2).equals("A");
			var rng = com.sbrat.feature.slayer.Slayers.RNG.matcher("RNG Meter - 728,269 Stored XP");
			boolean slayer = rng.find() && rng.group(1).equals("728,269");
			boolean event = com.sbrat.feature.mining.PowderTracker.miningEvent(java.util.List.of("Event: GOBLIN RAID", " Ends In: 27h")).equals("Goblin raid (ends in 27h)")
					&& com.sbrat.feature.mining.PowderTracker.miningEvent(java.util.List.of("Mithril: 5")).isEmpty();
			boolean cookie = "not active".equals(com.sbrat.feature.misc.CookieWarning.problem("x\nCookie Buff\nNot active! Obtain booster cookies from the community shop"))
					&& "ends in 5h 2m".equals(com.sbrat.feature.misc.CookieWarning.problem("Cookie Buff\n5h 2m"))
					&& com.sbrat.feature.misc.CookieWarning.problem("Cookie Buff\n3d 4h") == null;
			boolean burrow = com.sbrat.feature.events.Burrows.isBurrow(5, 6, 0) && com.sbrat.feature.events.Burrows.isBurrow(10, 0, 10) && !com.sbrat.feature.events.Burrows.isBurrow(9, 2, 9);
			return score && slayer && event && cookie && burrow;
		});
		check("rng meter lines", () -> {
			var m = new SkyToolsConfig.RngMeterState();
			m.goal = "Warden Heart";
			m.need = 2_500_000;
			m.stored = 2_499_000;
			boolean some = com.sbrat.feature.rng.RngMeter.row("zombie", m, 500).getString().equals("Warden Heart: 3 bosses  (2.5M/2.5M)");
			m.stored = 2_500_000;
			boolean full = com.sbrat.feature.rng.RngMeter.row("zombie", m, 500).getString().contains("next boss");
			m.goal = "";
			return some && full && com.sbrat.feature.rng.RngMeter.row("F7", m, 0).getString().equals("RNG Meter: 2,500,000 score");
		});
		check("party slayer spawn alert", () -> {
			var party = java.util.List.of("Me", "Bob_123", "alice");
			return "Bob_123".equals(com.sbrat.feature.slayer.Slayers.partySpawner("Spawned by: bob_123", "Me", party))
					&& "alice".equals(com.sbrat.feature.slayer.Slayers.partySpawner("Spawned by: Alice ", "Me", party))
					&& com.sbrat.feature.slayer.Slayers.partySpawner("Spawned by: Me", "Me", party) == null
					&& com.sbrat.feature.slayer.Slayers.partySpawner("Spawned by: Stranger", "Me", party) == null
					&& com.sbrat.feature.slayer.Slayers.partySpawner("☠ Revenant Horror 1.5M❤", "Me", party) == null;
		});
		check("bazaar sell hint", () -> {
			var bz = new com.sbrat.data.Prices.Bazaar(110, 100, 0, 0, 0, 0);
			String h = com.sbrat.feature.item.BazaarSellHint.hint(100, bz);
			var flat = new com.sbrat.data.Prices.Bazaar(100.05, 100, 0, 0, 0, 0);
			return h != null && h.contains("sell offer gets +") && com.sbrat.feature.item.BazaarSellHint.hint(0, bz) == null
					&& com.sbrat.feature.item.BazaarSellHint.hint(10, flat).contains("sell instantly");
		});
		check("kuudra supplies, danger, spots", () -> {
			var s = com.sbrat.feature.crimson.Kuudra.supplySpot(0, 0, -115f);
			int[] counts = com.sbrat.feature.crimson.Kuudra.spotCounts();
			return Math.abs(s.x - 4.5) < 1e-6 && Math.abs(s.z) < 1e-6 && s.y == 75
					&& com.sbrat.feature.crimson.Kuudra.dangerColor("red_terracotta") != 0 && com.sbrat.feature.crimson.Kuudra.dangerColor("stone") == 0
					&& counts[0] == 3 && counts[1] == 18;
		});
		check("kuudra phases and drop-offs", () -> {
			var k = com.sbrat.feature.crimson.Kuudra.class;
			com.sbrat.feature.crimson.Kuudra.reset();
			com.sbrat.feature.crimson.Kuudra.onChat("[NPC] Elle: ARGH! All of the supplies fell into the lava! You need to retrieve them quickly!");
			boolean sup = com.sbrat.feature.crimson.Kuudra.phase() == com.sbrat.feature.crimson.Kuudra.Phase.SUPPLIES;
			com.sbrat.feature.crimson.Kuudra.onChat("[MVP+] Rat recovered one of Elle's supplies! (3/6)");
			boolean three = com.sbrat.feature.crimson.Kuudra.placed() == 3;
			com.sbrat.feature.crimson.Kuudra.onChat("[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!");
			boolean fuel = com.sbrat.feature.crimson.Kuudra.phase() == com.sbrat.feature.crimson.Kuudra.Phase.FUEL;
			com.sbrat.feature.crimson.Kuudra.onChat("Party > Squeakers: KUUDRA DOWN!"); // someone typing it
			fuel &= com.sbrat.feature.crimson.Kuudra.phase() == com.sbrat.feature.crimson.Kuudra.Phase.FUEL;
			com.sbrat.feature.crimson.Kuudra.reset();
			com.sbrat.feature.crimson.Kuudra.onChat("[NPC] Elle: ARGH! All of the supplies fell into the lava! You need to retrieve them quickly!");
			boolean again = com.sbrat.feature.crimson.Kuudra.placed() == 0;
			com.sbrat.feature.crimson.Kuudra.reset();
			return k != null && sup && three && fuel && again && com.sbrat.feature.crimson.Kuudra.isDropOff("BRING SUPPLY CHEST HERE")
					&& !com.sbrat.feature.crimson.Kuudra.isDropOff("SUPPLIES RECEIVED");
		});
		check("faction reputation", () -> {
			var two = com.sbrat.feature.crimson.FactionRep.parse(java.util.List.of("Area: Crimson Isle", "Mage Reputation:", " 4,250"));
			var one = com.sbrat.feature.crimson.FactionRep.parse(java.util.List.of("Barbarian Reputation: 12,500"));
			return two != null && two.faction().equals("Mage") && two.rep() == 4250 && one != null && one.rep() == 12500
					&& com.sbrat.feature.crimson.FactionRep.parse(java.util.List.of("Faction Quests:")) == null
					&& com.sbrat.feature.crimson.FactionRep.titleFor(4250).equals("Trusted")
					&& com.sbrat.feature.crimson.FactionRep.titleFor(999).equals("Neutral")
					&& com.sbrat.feature.crimson.FactionRep.titleFor(12000).equals("Hero");
		});
		check("fossil excavator solver", () -> {
			boolean counts = com.sbrat.feature.solver.FossilSolver.tileCounts().equals(java.util.List.of(13, 8, 16, 14, 10, 13, 11, 12));
			char[] open = new char[54];
			java.util.Arrays.fill(open, com.sbrat.feature.solver.FossilSolver.UNKNOWN);
			double[] start = com.sbrat.feature.solver.FossilSolver.chances(open, Double.NaN);
			boolean sane = java.util.Arrays.stream(start).allMatch(p -> p >= 0 && p <= 1) && java.util.Arrays.stream(start).anyMatch(p -> p > 0.3);
			// A Spine dug out completely in the top-left corner: nothing left to find.
			char[] done = open.clone();
			String[] spine = {"..##..", ".####.", "######"};
			for (int y = 0; y < 3; y++) for (int x = 0; x < 6; x++) done[y * 9 + x] = spine[y].charAt(x) == '#' ? com.sbrat.feature.solver.FossilSolver.FOSSIL : com.sbrat.feature.solver.FossilSolver.EMPTY;
			double[] after = com.sbrat.feature.solver.FossilSolver.chances(done, 100.0);
			boolean finished = java.util.Arrays.stream(after).allMatch(p -> p == 0);
			// One fossil tile found in the middle: its neighbours are likelier than a far corner.
			char[] one = open.clone();
			one[2 * 9 + 4] = com.sbrat.feature.solver.FossilSolver.FOSSIL;
			double[] near = com.sbrat.feature.solver.FossilSolver.chances(one, Double.NaN);
			boolean ordered = near[2 * 9 + 3] > near[0] && near[2 * 9 + 4] == 0;
			return counts && sane && finished && ordered
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Fossil Excavator") instanceof com.sbrat.feature.solver.FossilSolver;
		});
		check("9f network relay solver", () -> {
			var s = new com.sbrat.feature.solver.NetworkRelay();
			s.reset();
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			int[] col = {10, 19, 28, 37};
			for (int slot : col) stacks.set(slot, st("yellow_stained_glass_pane", "", 1, false));
			stacks.set(11, st("red_stained_glass_pane", "", 1, false));
			stacks.set(13, st("tnt", "Bomb", 1, false));
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			s.heard(10, 1.5f);
			s.heard(19, 0.6f);
			var partial = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, partial);
			boolean waiting = "?".equals(partial.labels.get(28).text()) && !partial.marks.containsKey(19) && partial.marks.containsKey(13);
			s.heard(28, 2.0f);
			s.heard(37, 1.0f);
			var full = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, full);
			boolean ordered = s.order(board).equals(java.util.List.of(19, 37, 10, 28)) && full.marks.containsKey(19)
					&& "4".equals(full.labels.get(28).text());
			// The lowest one clicked (no longer yellow): the rest move up.
			stacks.set(19, st("lime_stained_glass_pane", "", 1, false));
			boolean next = s.order(board).equals(java.util.List.of(37, 10, 28));
			return waiting && ordered && next
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("9f™ Network Relay") instanceof com.sbrat.feature.solver.NetworkRelay;
		});
		check("moonglade beacon tuner", () -> {
			var s = new com.sbrat.feature.solver.BeaconTuner();
			s.reset();
			var stacks = com.sbrat.feature.solver.ContainerSolver.Board.blank(54);
			var board = com.sbrat.feature.solver.ContainerSolver.Board.of(stacks);
			for (int i = 9; i < 18; i++) stacks.set(i, st("black_stained_glass_pane", "", 1, false));
			stacks.set(10, st("yellow_stained_glass_pane", "", 1, false));
			stacks.set(46, st("magenta_dye", "Color", 1, false));
			stacks.set(48, com.sbrat.feature.solver.ContainerSolver.Cell.test("clock", "Speed", 1, false, java.util.List.of("Current Speed: 1")));
			stacks.set(50, com.sbrat.feature.solver.ContainerSolver.Cell.test("note_block", "Pitch", 1, false, java.util.List.of("Current Pitch: Low")));
			s.tick(board);
			var early = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, early);
			boolean waiting = "L2".equals(early.labels.get(46).text()) && "?".equals(early.labels.get(48).text()) && "?".equals(early.labels.get(50).text());
			for (int t = 1; t <= 60; t++) { // one step to the right every 20 ticks: speed 4
				if (t % 20 == 0) {
					stacks.set(9 + t / 20, st("black_stained_glass_pane", "", 1, false));
					stacks.set(10 + t / 20, st("yellow_stained_glass_pane", "", 1, false));
				}
				s.tick(board);
			}
			s.heard(0.0952381f); // yours
			s.heard(1.4920635f); // the beacon's
			stacks.set(46, st("yellow_dye", "Color", 1, false));
			var full = new com.sbrat.feature.solver.ContainerSolver.Overlay();
			s.draw(board, full);
			return waiting && full.marks.containsKey(46) && "R2".equals(full.labels.get(48).text()) && "R1".equals(full.labels.get(50).text())
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Tune Frequency") instanceof com.sbrat.feature.solver.BeaconTuner;
		});
		check("mining alerts, previous servers, hotspots", () -> {
			boolean alerts = "Mineshaft".equals(com.sbrat.feature.mining.MiningAlerts.alertFor("WOW! You found a Glacite Mineshaft portal!")[0])
					&& "Worm".equals(com.sbrat.feature.mining.MiningAlerts.alertFor("You hear the sound of something approaching...")[0])
					&& com.sbrat.feature.mining.MiningAlerts.alertFor("Hello") == null;
			long now = 10_000_000L;
			boolean servers = com.sbrat.feature.misc.PreviousServers.note(now - 12 * 60_000L, now).equals("You were on this server 12 minutes ago.")
					&& com.sbrat.feature.misc.PreviousServers.note(null, now) == null
					&& com.sbrat.feature.misc.PreviousServers.note(now - 2 * 3_600_000L, now) == null
					&& com.sbrat.feature.misc.PreviousServers.isPrivateIsland("Private Island", "")
					&& com.sbrat.feature.misc.PreviousServers.isPrivateIsland("", "dynamic")
					&& !com.sbrat.feature.misc.PreviousServers.isPrivateIsland("Hub", "dynamic")
					&& !com.sbrat.feature.misc.PreviousServers.isPrivateIsland("", "hub");
			boolean spots = com.sbrat.feature.fishing.Hotspots.typeOf("+15☯ Sea Creature Chance") == com.sbrat.feature.fishing.Hotspots.Type.SEA_CREATURE
					&& com.sbrat.feature.fishing.Hotspots.typeOf("Chance of Mudfish Shard") == com.sbrat.feature.fishing.Hotspots.Type.SHARD
					&& com.sbrat.feature.fishing.Hotspots.typeOf("[Lv5] Squid") == null;
			return alerts && servers && spots;
		});
		check("titanium glow follows titanium commissions", () -> {
			java.util.function.BiFunction<String, Boolean, com.sbrat.feature.mining.Commissions.Commission> c = (n, done) -> new com.sbrat.feature.mining.Commissions.Commission(n, done ? "DONE" : "40%", done ? 1 : 0.4, done);
			return com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Royal Mines Titanium", false)), "Royal Mines")
					&& !com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Royal Mines Titanium", false)), "Lava Springs")
					&& com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Rampart's Quarry Titanium", false)), "Rampart's Quarry")
					&& com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Titanium Miner", false)), "Cliffside Veins")
					&& !com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Titanium Miner", true)), "Cliffside Veins")
					&& !com.sbrat.feature.mining.TitaniumGlow.active(java.util.List.of(c.apply("Mithril Miner", false)), "Royal Mines");
		});
		check("bedrock warning distance and direction", () -> {
			var feet = new net.minecraft.core.BlockPos(500, 40, 500);
			return com.sbrat.feature.mining.BedrockWarning.distance(feet, new net.minecraft.core.BlockPos(500, 39, 500)) == 1
					&& com.sbrat.feature.mining.BedrockWarning.distance(feet, new net.minecraft.core.BlockPos(500, 43, 500)) == 2
					&& com.sbrat.feature.mining.BedrockWarning.describe(feet, new net.minecraft.core.BlockPos(501, 37, 500)).equals("3 blocks below")
					&& com.sbrat.feature.mining.BedrockWarning.describe(feet, new net.minecraft.core.BlockPos(502, 41, 500)).equals("2 blocks east")
					&& com.sbrat.feature.mining.BedrockWarning.describe(feet, new net.minecraft.core.BlockPos(500, 40, 499)).equals("1 block north");
		});
		check("treasure chests: only yours, either order, a minute each", () -> {
			var tc = com.sbrat.feature.mining.TreasureChests.class;
			com.sbrat.feature.mining.TreasureChests.reset();
			var a = new net.minecraft.core.BlockPos(510, 60, 500);
			var b = new net.minecraft.core.BlockPos(512, 60, 500);
			var other = new net.minecraft.core.BlockPos(520, 60, 500);
			long t = 1_000_000;
			com.sbrat.feature.mining.TreasureChests.uncovered(t);           // chat first
			com.sbrat.feature.mining.TreasureChests.chestAppeared(a, t + 100);
			com.sbrat.feature.mining.TreasureChests.chestAppeared(b, t + 5_000); // block first
			com.sbrat.feature.mining.TreasureChests.uncovered(t + 5_200);
			com.sbrat.feature.mining.TreasureChests.chestAppeared(other, t + 9_000); // someone else's: no chat line
			boolean tracked = com.sbrat.feature.mining.TreasureChests.tracked().keySet().equals(java.util.Set.of(a, b));
			boolean timer = com.sbrat.feature.mining.TreasureChests.secondsLeft(t, t + 18_000) == 42
					&& com.sbrat.feature.mining.TreasureChests.secondsLeft(t, t + 61_000) == 0;
			com.sbrat.feature.mining.TreasureChests.chestAppeared(new net.minecraft.core.BlockPos(0, 0, 0), t + 60_200); // prunes expired
			boolean expired = !com.sbrat.feature.mining.TreasureChests.tracked().containsKey(a) && com.sbrat.feature.mining.TreasureChests.tracked().containsKey(b);
			com.sbrat.feature.mining.TreasureChests.reset();
			return tc != null && tracked && timer && expired;
		});
		check("every mixin target class loads (no crash on join)", () -> {
			// Loading a class applies SB-Rat's mixins to it; a bad target would throw here instead of in game.
			for (String c : new String[]{"net.minecraft.client.multiplayer.ClientPacketListener", "net.minecraft.world.inventory.AbstractContainerMenu",
					"net.minecraft.client.player.LocalPlayer", "net.minecraft.client.renderer.entity.ArmorStandRenderer",
					"net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen", "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen",
					"net.minecraft.client.gui.components.ChatComponent", "net.minecraft.world.entity.Entity", "net.minecraft.client.gui.Hud",
					"net.minecraft.client.gui.components.PlayerTabOverlay", "net.minecraft.client.multiplayer.ClientLevel",
					"net.minecraft.client.gui.font.FontManager", "net.minecraft.client.renderer.state.gui.GuiRenderState"}) {
				try {
					Class.forName(c, true, SelfTest.class.getClassLoader());
				} catch (ClassNotFoundException e) {
					return false;
				}
			}
			return true;
		});
		check("metal detector, wishing compass, chocolate, crops, rift", () -> {
			var center = new net.minecraft.core.BlockPos(500, 100, 500);
			boolean keeper = center.equals(com.sbrat.feature.mining.MetalDetector.centerFrom("Keeper of Diamond", new net.minecraft.core.BlockPos(467, 100, 497)))
					&& com.sbrat.feature.mining.MetalDetector.centerFrom("Keeper of Nothing", center) == null;
			var chest = center.offset(-38, -22 + 1, 26);
			var from = new net.minecraft.world.phys.Vec3(chest.getX() + 3, chest.getY(), chest.getZ() + 4);
			var all = com.sbrat.feature.mining.MetalDetector.narrow(null, center, from, 5.0);
			boolean detector = all.contains(chest) && all.size() < 6;
			var hit = com.sbrat.feature.mining.WishingCompass.crossing(new net.minecraft.world.phys.Vec3(0, 100, 0), new net.minecraft.world.phys.Vec3(1, 0, 0),
					new net.minecraft.world.phys.Vec3(20, 100, -20), new net.minecraft.world.phys.Vec3(0, 0, 1));
			boolean compass = hit != null && hit.distanceTo(new net.minecraft.world.phys.Vec3(20, 100, 0)) < 1e-6
					&& com.sbrat.feature.mining.WishingCompass.crossing(net.minecraft.world.phys.Vec3.ZERO, new net.minecraft.world.phys.Vec3(1, 0, 0), new net.minecraft.world.phys.Vec3(0, 0, 5), new net.minecraft.world.phys.Vec3(1, 0, 0)) == null;
			double[] hired = com.sbrat.feature.solver.MoreMenus.rabbitUpgrade(java.util.List.of("Produces +10 Chocolate per second", "Upgrade to [11]", "+12 Chocolate per second", "Cost", "5,000 Chocolate"));
			double[] fresh = com.sbrat.feature.solver.MoreMenus.rabbitUpgrade(java.util.List.of("+3 Chocolate per second", "Cost", "900 Chocolate"));
			boolean choc = hired != null && hired[0] == 2 && hired[1] == 5000 && fresh != null && fresh[0] == 3 && fresh[1] == 900
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Chocolate Factory") instanceof com.sbrat.feature.solver.MoreMenus.ChocolateFactory
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Crop Milestones") instanceof com.sbrat.feature.solver.MoreMenus.CropMilestones;
			var line = net.minecraft.network.chat.Component.literal("Effigies: ")
					.append(net.minecraft.network.chat.Component.literal("⧯").withStyle(net.minecraft.ChatFormatting.RED))
					.append(net.minecraft.network.chat.Component.literal("⧯").withStyle(net.minecraft.ChatFormatting.GRAY))
					.append(net.minecraft.network.chat.Component.literal("⧯⧯⧯").withStyle(net.minecraft.ChatFormatting.RED))
					.append(net.minecraft.network.chat.Component.literal("⧯").withStyle(net.minecraft.ChatFormatting.GRAY));
			boolean rift = com.sbrat.feature.rift.Rift.unbrokenFrom(line).equals(java.util.List.of(1, 5)) && com.sbrat.feature.rift.Rift.soulCount() == 52;
			return keeper && detector && compass && choc && rift;
		});
		check("mineshaft corpse colors", () -> com.sbrat.feature.combat.MobHighlights.corpseColor("VANGUARD_HELMET") == 0x55FFFF
				&& com.sbrat.feature.combat.MobHighlights.corpseColor("MINERAL_HELMET") != -1
				&& com.sbrat.feature.combat.MobHighlights.corpseColor("DIAMOND_HELMET") == -1);
		check("damage splash names", () -> com.sbrat.feature.combat.MobHighlights.isDamageSplash("✧12,345✧")
				&& com.sbrat.feature.combat.MobHighlights.isDamageSplash("1,234")
				&& !com.sbrat.feature.combat.MobHighlights.isDamageSplash("[Lv5] Zombie 100❤")
				&& !com.sbrat.feature.combat.MobHighlights.isDamageSplash("Bob")
				&& !com.sbrat.feature.combat.MobHighlights.isDamageSplash("✧✧"));
		check("hyperion particles", () -> com.sbrat.feature.combat.HyperionParticles.causedBy(4, "HYPERION", -1)
				&& com.sbrat.feature.combat.HyperionParticles.causedBy(4, "TERMINATOR", 200) // swapped right after casting
				&& !com.sbrat.feature.combat.HyperionParticles.causedBy(4, "TERMINATOR", -1)
				&& !com.sbrat.feature.combat.HyperionParticles.causedBy(4, "TERMINATOR", 5000)
				&& !com.sbrat.feature.combat.HyperionParticles.causedBy(400, "HYPERION", 200)
				&& !com.sbrat.feature.combat.HyperionParticles.hides(0, 64, 0)); // off by default
		check("storage preview keys", () -> "bp3".equals(com.sbrat.feature.item.StoragePreview.keyForScreen("Large Backpack (Slot #3)"))
				&& "ec2".equals(com.sbrat.feature.item.StoragePreview.keyForScreen("Ender Chest (2/9)"))
				&& "bp3".equals(com.sbrat.feature.item.StoragePreview.keyForItem("Backpack Slot 3"))
				&& "ec2".equals(com.sbrat.feature.item.StoragePreview.keyForItem("Ender Chest Page 2"))
				&& com.sbrat.feature.item.StoragePreview.keyForScreen("Storage") == null);
		check("shift-drag storage titles", () -> com.sbrat.feature.item.ShiftDrag.isStorageTitle("Ender Chest (2/9)")
				&& com.sbrat.feature.item.ShiftDrag.isStorageTitle("Large Backpack (Slot #3)")
				&& com.sbrat.feature.item.ShiftDrag.isStorageTitle("Large Chest")
				&& com.sbrat.feature.item.ShiftDrag.isStorageTitle("Barrel")
				&& !com.sbrat.feature.item.ShiftDrag.isStorageTitle("Item Shop")
				&& !com.sbrat.feature.item.ShiftDrag.isStorageTitle("Storage")
				&& !com.sbrat.feature.item.ShiftDrag.isStorageTitle("SkyBlock Menu")
				&& !com.sbrat.feature.item.ShiftDrag.isStorageTitle("Salvage Items"));
		check("24h price trend", () -> {
			double up = com.sbrat.data.AuctionStats.trend("[{\"avg\":110,\"time\":\"2026-11-28T10:00:00\"},{\"avg\":100,\"time\":\"2026-11-27T10:00:00\"}]");
			var line = com.sbrat.feature.item.PriceTooltip.trendLine(up);
			return Math.abs(up - 0.10) < 1e-9 && line != null && line.getString().equals("24h trend: ▲ 10.0%")
					&& Double.isNaN(com.sbrat.data.AuctionStats.trend("[]")) && Double.isNaN(com.sbrat.data.AuctionStats.trend("oops"))
					&& com.sbrat.feature.item.PriceTooltip.trendLine(0.001) == null;
		});
		check("drop protection", () -> com.sbrat.feature.item.DropProtection.protects(2_500_000, "RARE", 1_000_000)
				&& !com.sbrat.feature.item.DropProtection.protects(400_000, "MYTHIC", 1_000_000)
				&& com.sbrat.feature.item.DropProtection.protects(Double.NaN, "LEGENDARY", 1_000_000)
				&& !com.sbrat.feature.item.DropProtection.protects(Double.NaN, "EPIC", 1_000_000)
				&& !com.sbrat.feature.item.DropProtection.blocks(net.minecraft.world.item.ItemStack.EMPTY));
		check("inventory buttons and sign calculator", () -> {
			var t = com.sbrat.feature.item.QuickNav.parse("Bazaar | /bz | emerald");
			boolean nav = t != null && t.label().equals("Bazaar") && t.command().equals("bz") && t.item().equals("emerald")
					&& com.sbrat.feature.item.QuickNav.parse("just text") == null
					&& com.sbrat.feature.item.QuickNav.parse("Pets | pets").item().equals("paper");
			for (String d : com.sbrat.feature.item.QuickNav.DEFAULTS) nav &= com.sbrat.feature.item.QuickNav.parse(d) != null;
			String calc = com.sbrat.feature.item.SignCalculator.preview("1.5m*64");
			boolean sign = calc != null && calc.startsWith(com.sbrat.util.Numbers.full(96_000_000))
					&& com.sbrat.feature.item.SignCalculator.preview("64") == null
					&& com.sbrat.feature.item.SignCalculator.preview("hello") == null;
			return nav && sign;
		});
		check("diana tracker, fire pillar, commission mobs", () -> {
			com.sbrat.feature.events.Diana.clear();
			com.sbrat.feature.events.Diana.onChat("Uh oh! You dug out a Minos Hunter!");
			com.sbrat.feature.events.Diana.onChat("Oi! You dug out a Minotaur!");
			com.sbrat.feature.events.Diana.onChat("You dug out a Griffin Burrow! (1/4)");
			boolean before = com.sbrat.feature.events.Diana.sinceInquisitor() == 2 && com.sbrat.feature.events.Diana.burrows() == 1;
			boolean alert = SkyToolsConfig.get().misc.inquisitorAlert, share = SkyToolsConfig.get().misc.inquisitorShare;
			SkyToolsConfig.get().misc.inquisitorAlert = false;
			SkyToolsConfig.get().misc.inquisitorShare = false;
			com.sbrat.feature.events.Diana.onChat("Woah! You dug out a Minos Inquisitor!");
			SkyToolsConfig.get().misc.inquisitorAlert = alert;
			SkyToolsConfig.get().misc.inquisitorShare = share;
			boolean diana = before && com.sbrat.feature.events.Diana.sinceInquisitor() == 0 && com.sbrat.feature.events.Diana.count("Minos Inquisitor") == 1
					&& com.sbrat.feature.events.Diana.count("Minotaur") == 1;
			com.sbrat.feature.events.Diana.onChat("[MVP+] Bob: Woah! You dug out a Minos Inquisitor!");
			diana &= com.sbrat.feature.events.Diana.count("Minos Inquisitor") == 1;
			com.sbrat.feature.events.Diana.clear();
			var m = com.sbrat.feature.slayer.Slayers.PILLAR.matcher("5s 8 hits");
			boolean pillar = m.find() && m.group(1).equals("5");
			var list = java.util.List.of(new com.sbrat.feature.mining.Commissions.Commission("Goblin Slayer", "45%", 0.45, false),
					new com.sbrat.feature.mining.Commissions.Commission("Treasure Hoarder Puncher", "DONE", 1, true),
					new com.sbrat.feature.mining.Commissions.Commission("Team Treasurite Member Slayer", "10%", 0.1, false),
					new com.sbrat.feature.mining.Commissions.Commission("Mithril Miner", "20%", 0.2, false));
			boolean comms = com.sbrat.feature.combat.MobHighlights.commissionMobs(list).equals(java.util.List.of("Goblin", "Team Treasurite"));
			return diana && pillar && comms;
		});
		check("jacob timer, sea creature tags, dungeon deaths", () -> {
			long at20 = 20 * 60_000L, at40 = 40 * 60_000L, at14 = 14 * 60_000L;
			boolean jacob = com.sbrat.feature.farming.Garden.jacobMinutesLeft(at20) == 15 && com.sbrat.feature.farming.Garden.jacobMinutesLeft(at40) == -1
					&& com.sbrat.feature.farming.Garden.jacobMinutesUntil(at40) == 35 && com.sbrat.feature.farming.Garden.jacobMinutesUntil(at14) == 1;
			boolean fish = com.sbrat.feature.fishing.Fishing.isSeaCreatureTag("[Lv45] Sea Walker 1,000/1,000❤")
					&& !com.sbrat.feature.fishing.Fishing.isSeaCreatureTag("[Lv1] Zombie 100❤")
					&& !com.sbrat.feature.fishing.Fishing.isSeaCreatureTag("Sea Walker");
			boolean deaths = com.sbrat.feature.dungeon.Devices.isDeath(" ☠ Bob was killed by Zombie Soldier and became a ghost.")
					&& com.sbrat.feature.dungeon.Devices.isDeath(" ☠ You died and became a ghost.")
					&& !com.sbrat.feature.dungeon.Devices.isDeath("[NPC] Bob: I died");
			return jacob && fish && deaths;
		});
		check("mob highlights, quiver, shop value, market menus, boss hp", () -> {
			boolean mobs = "Special Zealot".equals(com.sbrat.feature.combat.MobHighlights.match("[Lv55] Special Zealot 2,000❤", com.sbrat.feature.combat.MobHighlights.DEFAULTS))
					&& "Zealot".equals(com.sbrat.feature.combat.MobHighlights.match("[Lv55] Zealot 13,000❤", com.sbrat.feature.combat.MobHighlights.DEFAULTS))
					&& com.sbrat.feature.combat.MobHighlights.match("[Lv1] Sheep 10❤", com.sbrat.feature.combat.MobHighlights.DEFAULTS) == null
					&& com.sbrat.feature.combat.MobHighlights.colorFor("Special Zealot") != com.sbrat.feature.combat.MobHighlights.colorFor("Zealot");
			boolean quiver = "10 arrows left".equals(com.sbrat.feature.combat.MobHighlights.quiverWarning("You only have 10 Arrows left in your Quiver!"))
					&& "Quiver empty!".equals(com.sbrat.feature.combat.MobHighlights.quiverWarning("You don't have any more Arrows left in your Quiver!"))
					&& com.sbrat.feature.combat.MobHighlights.quiverWarning("You only have 10 coins") == null;
			var bits = com.sbrat.feature.item.ShopValue.line(java.util.List.of("Some text", "Cost", "2,000 Bits", ""), 4_000_000);
			var copper = com.sbrat.feature.item.ShopValue.line(java.util.List.of("Cost", "50 Copper"), 100_000);
			boolean shop = bits != null && bits.getString().equals(com.sbrat.util.Numbers.coins(2000) + " coins per Bit")
					&& copper != null && copper.getString().endsWith("coins per Copper")
					&& com.sbrat.feature.item.ShopValue.line(java.util.List.of("Cost", "1,000 Coins"), 5000) == null;
			var bz = new com.sbrat.data.Prices.Bazaar(105, 100, 0, 0, 0, 0);
			boolean orders = com.sbrat.feature.solver.MarketMenus.orderState("BUY Enchanted Diamond", java.util.List.of("Price per unit: 99.0 coins"), bz) == -1
					&& com.sbrat.feature.solver.MarketMenus.orderState("BUY Enchanted Diamond", java.util.List.of("Price per unit: 100.0 coins"), bz) == 0
					&& com.sbrat.feature.solver.MarketMenus.orderState("SELL Enchanted Diamond", java.util.List.of("Price per unit: 110.0 coins"), bz) == -1
					&& com.sbrat.feature.solver.MarketMenus.orderState("BUY Enchanted Diamond", java.util.List.of("Filled: 64/64 100%!"), bz) == 1
					&& com.sbrat.feature.solver.MarketMenus.auctionState(java.util.List.of("Status: Sold!")) == 1
					&& com.sbrat.feature.solver.MarketMenus.auctionState(java.util.List.of("Status: Expired!")) == -1
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Your Bazaar Orders") instanceof com.sbrat.feature.solver.MarketMenus.BazaarOrders
					&& com.sbrat.feature.solver.ContainerSolvers.forTitle("Manage Auctions") instanceof com.sbrat.feature.solver.MarketMenus.Auctions;
			boolean hp = com.sbrat.feature.slayer.Slayers.hpFrom("☠ Revenant Horror IV 1.5M❤").equals("1.5M")
					&& com.sbrat.feature.slayer.Slayers.hpFrom("Spawned by: Bob").isEmpty();
			return mobs && quiver && shop && orders && hp;
		});
		check("inventory bar hint fits, skill ETA, tooltips, powder", () -> {
			var font = Minecraft.getInstance().font;
			boolean hints = true;
			for (int w : new int[]{60, 100, 150, 200, 300}) {
				String h = com.sbrat.feature.item.InventorySearch.hint(font, w);
				hints &= font.width(h) <= w - 2 || h.equals("Search");
			}
			hints &= com.sbrat.feature.item.InventorySearch.hint(font, 400).equals(com.sbrat.feature.item.InventorySearch.HINTS[0]);
			boolean eta = com.sbrat.feature.hud.SkillTracker.levelUpIn("1,000/2,000", 2000).equals(com.sbrat.util.Numbers.duration(1_800_000L))
					&& com.sbrat.feature.hud.SkillTracker.levelUpIn("45.2%", 2000).isEmpty()
					&& com.sbrat.feature.hud.SkillTracker.levelUpIn("1,000/2,000", 0).isEmpty();
			long now = 1_800_000_000_000L;
			boolean when = com.sbrat.feature.item.PriceTooltip.obtained(now - 3L * 365 * 86_400_000L, now).equals("Obtained 3 years ago")
					&& com.sbrat.feature.item.PriceTooltip.obtained(now - 2L * 86_400_000L, now).equals("Obtained 2 days ago")
					&& com.sbrat.feature.item.PriceTooltip.obtained(0, now).isEmpty()
					&& com.sbrat.feature.item.PriceTooltip.npcTip(100, "NOT_A_REAL_ITEM_ID") == null;
			com.sbrat.feature.mining.PowderTracker.clear();
			com.sbrat.feature.mining.PowderTracker.read(java.util.List.of("Powders:", " Mithril: 1,000", " Gemstone: 50"), 0);
			com.sbrat.feature.mining.PowderTracker.read(java.util.List.of(" Mithril: 1,250", " Gemstone: 50"), 60_000);
			boolean powder = com.sbrat.feature.mining.PowderTracker.gained("Mithril") == 250 && com.sbrat.feature.mining.PowderTracker.gained("Gemstone") == 0;
			com.sbrat.feature.mining.PowderTracker.clear();
			return hints && eta && when && powder;
		});
		check("/bz and /ahs only suggest items", () -> {
			// Like Hypixel's tree after Fabric merges ours in: /bz has the server's argument and SB-Rat's.
			var d = new com.mojang.brigadier.CommandDispatcher<Object>();
			d.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("bz")
					.then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<Object, String>argument("args", com.mojang.brigadier.arguments.StringArgumentType.greedyString())));
			d.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("bz")
					.then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<Object, String>argument("item name", com.mojang.brigadier.arguments.StringArgumentType.greedyString())));
			var bz = d.getRoot().getChild("bz");
			boolean before = bz.getChildren().size() == 2;
			boolean changed = com.sbrat.feature.misc.MarketCommands.keepOnly(bz, "item name");
			var parse = d.parse("bz ench", new Object());
			boolean onlyOurs = bz.getChildren().size() == 1 && bz.getChild("item name") != null && bz.getChild("args") == null
					&& parse.getContext().getNodes().getLast().getNode().getName().equals("item name");
			var lone = com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("ahs")
					.then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<Object, String>argument("args", com.mojang.brigadier.arguments.StringArgumentType.greedyString())).build();
			boolean untouched = !com.sbrat.feature.misc.MarketCommands.keepOnly(lone, "item name") && lone.getChild("args") != null;
			return before && changed && onlyOurs && untouched;
		});
		check("hunting: lasso timer, targets", () -> {
			var H = com.sbrat.feature.hunting.Hunting.class;
			String spaces = " ".repeat(20);
			boolean lasso = com.sbrat.feature.hunting.Hunting.lassoProgress(spaces, 2, " ".repeat(10), 0) == 50
					&& com.sbrat.feature.hunting.Hunting.lassoProgress(spaces, 2, " ".repeat(3), 3) == 0
					&& com.sbrat.feature.hunting.Hunting.lassoProgress(spaces, 2, "", 0) == 0
					&& com.sbrat.feature.hunting.Hunting.lassoProgress("Shellwise", 2, "", 0) == -1
					&& com.sbrat.feature.hunting.Hunting.lassoProgress(spaces, 1, "", 0) == -1;
			boolean targets = true;
			for (var t : com.sbrat.feature.hunting.Hunting.Target.values()) {
				targets &= java.util.Set.of("foraging_2", "foraging_3", "safari").contains(t.island)
						&& (t.shard.isEmpty() ? t == com.sbrat.feature.hunting.Hunting.Target.SPARKLING : t.shard.startsWith("SHARD_"));
			}
			var d = new com.mojang.brigadier.CommandDispatcher<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource>();
			Commands.register(d);
			boolean cmd = d.getRoot().getChild("sbrat").getChild("hunting") != null;
			return H != null && lasso && targets && cmd && !com.sbrat.feature.hunting.Hunting.onHuntingIsland();
		});
		check("water board timings", () -> {
			var t = com.sbrat.feature.dungeon.WaterBoard.timings(1, "012");
			var L = com.sbrat.feature.dungeon.WaterBoard.Lever.class;
			boolean all = true;
			for (int layout = 1; layout <= 4; layout++)
				for (String d : new String[]{"012", "013", "014", "023", "024", "034", "123", "124", "134", "234"})
					all &= com.sbrat.feature.dungeon.WaterBoard.timings(layout, d) != null;
			return L != null && t != null && all
					&& t.get(com.sbrat.feature.dungeon.WaterBoard.Lever.QUARTZ).equals(java.util.List.of(0.0, 10.0))
					&& t.get(com.sbrat.feature.dungeon.WaterBoard.Lever.EMERALD).equals(java.util.List.of(7.9))
					&& com.sbrat.feature.dungeon.WaterBoard.layout(java.util.Set.of(com.sbrat.feature.dungeon.WaterBoard.Lever.GOLD, com.sbrat.feature.dungeon.WaterBoard.Lever.TERRACOTTA)) == 1
					&& com.sbrat.feature.dungeon.WaterBoard.layout(java.util.Set.of(com.sbrat.feature.dungeon.WaterBoard.Lever.QUARTZ, com.sbrat.feature.dungeon.WaterBoard.Lever.DIAMOND)) == 3
					&& com.sbrat.feature.dungeon.WaterBoard.timings(9, "012") == null;
		});
		check("devices, livid, dwarven npcs", () -> {
			var frames = new java.util.HashMap<Integer, Character>();
			for (int row = 0; row < 5; row += 2) {
				frames.put(row * 5, 'S');
				for (int c = 1; c <= 3; c++) frames.put(row * 5 + c, 'A');
				frames.put(row * 5 + 4, 'E');
			}
			String layout = com.sbrat.feature.dungeon.Devices.matchArrowLayout(frames);
			var puzzler = com.sbrat.feature.mining.DwarvenNpcs.solvePuzzler("▲▲▲▲▲▶▶▶▶▶");
			return layout != null && layout.startsWith("SRRRE")
					&& com.sbrat.feature.dungeon.Devices.lividFor("red_wool").equals("Hockey Livid")
					&& puzzler.equals(new net.minecraft.core.BlockPos(176, 195, 140))
					&& "Red Wool".equals(com.sbrat.feature.mining.DwarvenNpcs.fetchurItem("[NPC] Fetchur: its red and soft"))
					&& "Mithril".equals(com.sbrat.feature.mining.DwarvenNpcs.fetchurItem("[NPC] Fetchur: theyre expensive minerals"))
					&& com.sbrat.feature.mining.DwarvenNpcs.fetchurItem("[NPC] Fetchur: hello") == null;
		});
		check("slayer quest tracking", () -> {
			com.sbrat.feature.slayer.Slayers.readSidebar(java.util.List.of("Slayer Quest", "Revenant Horror IV", "(1,234/2,400) Combat XP"));
			boolean quest = com.sbrat.feature.slayer.Slayers.boss().equals("Revenant Horror") && com.sbrat.feature.slayer.Slayers.tier() == 4
					&& !com.sbrat.feature.slayer.Slayers.bossAlive();
			com.sbrat.feature.slayer.Slayers.readSidebar(java.util.List.of("Slayer Quest", "Revenant Horror IV", "Slay the boss!"));
			boolean alive = com.sbrat.feature.slayer.Slayers.bossAlive();
			com.sbrat.feature.slayer.Slayers.onChat("NICE! SLAYER BOSS SLAIN!");
			// the sidebar lags behind: that's still the boss you just killed, not a new one
			com.sbrat.feature.slayer.Slayers.readSidebar(java.util.List.of("Slayer Quest", "Revenant Horror IV", "Slay the boss!"));
			boolean stale = com.sbrat.feature.slayer.Slayers.bossAlive();
			com.sbrat.feature.slayer.Slayers.readSidebar(java.util.List.of());
			return !stale && quest && alive && !com.sbrat.feature.slayer.Slayers.bossAlive()
					&& com.sbrat.feature.slayer.Slayers.xpFor("Revenant Horror", 4) == 500
					&& com.sbrat.feature.slayer.Slayers.xpFor("Riftstalker Bloodfiend", 3) == 60
					&& com.sbrat.feature.slayer.Slayers.MINIBOSS.matcher("SLAYER MINI-BOSS Revenant Champion has spawned!").find()
					&& "Revenant Champion".equals(com.sbrat.feature.slayer.Slayers.minibossName("[Lv460] Revenant Champion 1.2M❤"))
					&& com.sbrat.feature.slayer.Slayers.minibossName("☠ Revenant Horror IV 1.5M❤") == null
					&& com.sbrat.feature.slayer.Slayers.sameSlayer("Revenant Horror", "Atoned Champion")
					&& com.sbrat.feature.slayer.Slayers.sameSlayer("Packmaster Soul", "Primal Soul")
					&& com.sbrat.feature.slayer.Slayers.sameSlayer("Conjoined Brood", "Primordial Jockey")
					&& com.sbrat.feature.slayer.Slayers.sameSlayer("Inferno Demonlord", "Kindleheart Demon")
					&& !com.sbrat.feature.slayer.Slayers.sameSlayer("Voidgloom Seraph", "Pack Enforcer");
		});
		check("fishing: creatures, trophies, catches", () -> {
			var jawbus = com.sbrat.feature.fishing.Fishing.creatureFor("You have angered a legendary creature... Lord Jawbus has arrived.");
			var got = com.sbrat.feature.fishing.Fishing.gained(java.util.Map.of("Raw Fish", 3), java.util.Map.of("Raw Fish", 5, "Sponge", 1));
			var ordered = new java.util.LinkedHashMap<String, Integer>();
			ordered.put("Raw Fish", 2);
			ordered.put("Sponge", 1);
			String line = com.sbrat.feature.fishing.Fishing.catchLine(ordered).getString();
			return jawbus != null && jawbus.name().equals("Lord Jawbus") && jawbus.rarity() == 5
					&& com.sbrat.feature.fishing.Fishing.creatureFor("[NPC] Bob: hi") == null
					&& com.sbrat.feature.fishing.Fishing.TROPHY.matcher("TROPHY FISH! You caught a Sulphur Skitter BRONZE.").matches()
					&& got.equals(java.util.Map.of("Raw Fish", 2, "Sponge", 1))
					&& line.equals("You caught 2× Raw Fish, 1× Sponge");
		});
		check("fish trail: ? then !", () -> {
			var trail = new com.sbrat.feature.fishing.FishTrail();
			for (int i = 0; i < 20; i++) trail.add(0, 3 - i * 0.1, 0.04, 0, i * 50L);
			boolean coming = trail.state(950) == com.sbrat.feature.fishing.FishTrail.State.COMING;
			for (int i = 20; i < 30; i++) trail.add(0, 3 - i * 0.1, 0.04, 0, i * 50L);
			return coming && trail.state(1450) == com.sbrat.feature.fishing.FishTrail.State.BITING;
		});
		check("catch tooltips in chat", () -> {
			var creature = com.sbrat.feature.fishing.CatchTooltips.hoverFor("You have angered a legendary creature... Lord Jawbus has arrived.");
			var trophy = com.sbrat.feature.fishing.CatchTooltips.hoverFor("♔ TROPHY FISH! You caught Lavahorse SILVER!");
			return creature instanceof net.minecraft.network.chat.HoverEvent.ShowText c && c.value().getString().contains("Fishing XP: 40,000")
					&& trophy instanceof net.minecraft.network.chat.HoverEvent.ShowText t && t.value().getString().startsWith("Lava Horse SILVER\nRare trophy fish")
					&& com.sbrat.feature.fishing.CatchTooltips.hoverFor("[MVP+] Bob: You caught a Sea Walker.") == null;
		});
		check("sell summary on the coins and the stack count", () -> {
			var log = new com.sbrat.feature.chat.SellLog();
			String line = "§aYou sold your §7[Lvl 1] §5Ghoul§a to George for §625,000 Coins§a!";
			for (int i = 0; i < 7; i++) log.read(com.sbrat.util.Text.strip(line));
			// The first copy's hover is replaced by the stacked one, like in chat.
			var once = com.sbrat.feature.chat.SellTooltips.withHover(Component.literal(line), log, 1);
			var out = com.sbrat.feature.chat.SellTooltips.withHover(once.copy().append(" (x7)"), log, 7);
			List<String> hovered = new ArrayList<>(), hovers = new ArrayList<>();
			out.visit((style, text) -> {
				if (style.getHoverEvent() instanceof net.minecraft.network.chat.HoverEvent.ShowText t) {
					hovered.add(com.sbrat.util.Text.strip(text));
					hovers.add(t.value().getString());
				}
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			return hovered.equals(List.of("25,000 Coins", " (x7)"))
					&& hovers.stream().allMatch(h -> h.contains("7 × 25,000 = 175,000 coins") && h.endsWith("Total income: 175,000 coins"))
					&& com.sbrat.util.Text.strip(out).equals("You sold your [Lvl 1] Ghoul to George for 25,000 Coins! (x7)");
		});
		check("sea creature tags and trophy fish", () -> {
			var grubber = com.sbrat.feature.fishing.SeaCreatures.creatureInTag("[Lv30] Large Mithril Grubber 12k/12k❤");
			var jawbus = com.sbrat.feature.fishing.SeaCreatures.creatureInTag("[Lv600] Lord Jawbus 75M/100M❤");
			return grubber != null && grubber.name().equals("Large Mithril Grubber")
					&& jawbus != null && jawbus.rarity() == 5
					&& com.sbrat.feature.fishing.SeaCreatures.creatureInTag("[Lv1] Zombie 100❤") == null
					&& com.sbrat.feature.fishing.SeaCreatures.hpIn("[Lv600] Lord Jawbus 75M/100M❤").equals("75M")
					&& com.sbrat.feature.fishing.SeaCreatures.hpIn("[Lv45] Sea Walker 1,000❤").equals("1,000")
					&& com.sbrat.feature.fishing.SeaCreatures.partyLine("Thunder", 1, 2, -3).equals("Thunder spawned at x: 1, y: 2, z: -3")
					&& com.sbrat.feature.fishing.TrophyFish.tierOf("DIAMOND") == 3 && com.sbrat.feature.fishing.TrophyFish.tierOf("bronze") == 0
					&& com.sbrat.feature.fishing.TrophyFish.tierOf("PLATINUM") == -1
					&& com.sbrat.feature.fishing.TrophyFish.FISH.size() == 18
					&& com.sbrat.feature.fishing.TrophyFish.ordinal(1).equals("1st") && com.sbrat.feature.fishing.TrophyFish.ordinal(12).equals("12th")
					&& com.sbrat.feature.fishing.TrophyFish.ordinal(23).equals("23rd");
		});
		check("profit tracker", () -> {
			SkyblockState.overrideForSelfTest("Hub");
			com.sbrat.feature.profit.ProfitTracker.reset();
			var diana = com.sbrat.feature.profit.ProfitTracker.session(com.sbrat.feature.profit.ProfitTracker.Activity.DIANA);
			for (String l : java.util.List.of("Wow! You dug out 5,000 coins!", "You dug out a Griffin Burrow! (2/4)", "[MVP+] Steve: Wow! You dug out 9,000 coins!"))
				com.sbrat.feature.profit.ProfitTracker.onChat(Component.literal(l), l, 1_000_000);
			boolean dug = diana.coins() == 5000 && diana.count() == 1;
			var pet = Component.literal("PET DROP! ").append(Component.literal("Slug").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE)).append(" (+1300☘)");
			boolean pets = com.sbrat.feature.profit.ProfitTracker.petId("Slug", pet).equals("SLUG;3")
					&& com.sbrat.feature.profit.ProfitTracker.petId("Slug", Component.literal("§6§lPET DROP! §r§6Slug")).equals("SLUG;4");
			var box = com.sbrat.feature.profit.ProfitTracker.build(com.sbrat.feature.profit.ProfitTracker.Activity.DIANA, diana, 5, 1_000_000)
					.stream().map(Component::getString).toList();
			com.sbrat.feature.profit.ProfitTracker.reset();
			return dug && pets && box.equals(java.util.List.of("Diana profit", "Coins: 5K", "Burrows: 1", "Profit: 5K")) && diana.isEmpty();
		});
		check("garden pests and visitors, foraging", () -> {
			var m1 = com.sbrat.feature.farming.Garden.PEST_SPAWN.matcher("GROSS! A Pest has appeared in Plot - 4!");
			var m2 = com.sbrat.feature.farming.Garden.PEST_SPAWN.matcher("EWW! 2 Pests have spawned in Plot - 12!");
			boolean pests = m1.find() && m1.group(2).equals("4") && m2.find() && "2".equals(m2.group(1)) && m2.group(2).equals("12");
			var lines = com.sbrat.feature.farming.Garden.visitorLines(java.util.List.of("Items Required:", " Unknown Thing x2", "", "Rewards:", " +12 Copper", " +1.5k Farming XP"));
			boolean visitor = lines.stream().anyMatch(l -> l.getString().startsWith("Copper: 12"));
			int before = com.sbrat.feature.foraging.Foraging.trees();
			com.sbrat.feature.foraging.Foraging.onChat("TIMBER! You felled the entire Fig Tree!");
			return pests && visitor && com.sbrat.feature.foraging.Foraging.trees() == before + 1;
		});
		check("garden visitor offers and Jacob's contest crops", () -> {
			var offer = com.sbrat.feature.farming.Visitors.parse(java.util.List.of("Items Required:", " Enchanted Hay Bale x2", "",
					"Rewards:", " +42 Copper", " +1.5k Farming XP", " +5 Garden Experience", " Dedication IV", " 2x Jungle Key"),
					name -> name.equals("Enchanted Hay Bale") ? 150_000 : Double.NaN,
					name -> name.equals("Dedication IV") ? 2_000_000 : Double.NaN, 0);
			boolean visitor = offer.copper() == 42 && offer.required().size() == 1 && offer.required().get(0).amount() == 2
					&& offer.cost() == 300_000 && offer.rewards().size() == 2 && offer.rare().equals("Dedication IV")
					&& offer.rewards().get(1).amount() == 2 && offer.profit() == 1_700_000
					&& com.sbrat.feature.farming.Visitors.lines(offer).stream().anyMatch(l -> l.getString().startsWith("Profit: +1.7M"));
			boolean book = com.sbrat.feature.farming.Visitors.idOf("Dedication IV").equals("ENCHANTMENT_DEDICATION_4");
			boolean tab = com.sbrat.feature.farming.Visitors.waitingVisitors(java.util.List.of("Garden Level: 10", "Visitors: (2)",
					" Jacob", " Andrew", "", "Pests:")).equals(java.util.List.of("Jacob", "Andrew"));
			var crops = com.sbrat.feature.farming.JacobContests.cropsIn(java.util.List.of("6:00 am: Jacob's Farming Contest",
					"○ Cactus", "○ Sugar Cane", "○ Nether Wart", "", "Click to view!"));
			boolean calendar = crops.equals(java.util.List.of("Cactus", "Sugar Cane", "Nether Wart"))
					&& com.sbrat.feature.farming.JacobContests.cropOf("☘ Wheat 12m30s").equals("Wheat")
					&& com.sbrat.feature.farming.JacobContests.cropOf("○ Dirt").isEmpty();
			var map = new java.util.TreeMap<Long, java.util.List<String>>();
			map.put(3_600_000L, java.util.List.of("Wheat", "Melon", "Cactus"));
			map.put(7_200_000L, java.util.List.of("Carrot", "Potato", "Pumpkin"));
			var hud = com.sbrat.feature.farming.JacobContests.build(map, 3_000_000L, "Carrot", "", "");
			boolean timers = hud.size() == 4 && hud.get(1).getString().startsWith("10m") && hud.get(3).getString().startsWith("Carrot: in 1h 10m");
			return visitor && book && tab && calendar && timers;
		});
		check("keys: R opens settings, P skips social menu", () -> {
			var mc = Minecraft.getInstance();
			boolean rDefault = com.sbrat.core.Keybinds.openConfig.getDefaultKey().getValue() == com.sbrat.compat.Keys.KEY_R;
			var social = mc.options.keySocialInteractions;
			if (!social.same(com.sbrat.core.Keybinds.partyPanel)) return rDefault;
			while (social.consumeClick()) { }
			while (com.sbrat.core.Keybinds.partyPanel.consumeClick()) { }
			net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(social.saveString()));
			com.sbrat.core.Keybinds.suppressSocialMenu(mc);
			boolean socialDropped = !social.consumeClick();
			boolean partyKept = com.sbrat.core.Keybinds.partyPanel.consumeClick();
			return rDefault && socialDropped && partyKept;
		});
		check("HUD boxes stay put when they resize", () -> {
			// right side: the right edge stays at 390 whatever the width
			var r = com.sbrat.core.HudManager.anchor(290, 50, 100, 120, 400, 240);
			int[] wider = com.sbrat.core.HudManager.resolve(r, 150, 120, 400, 240);
			int[] narrower = com.sbrat.core.HudManager.resolve(r, 80, 140, 400, 240);
			boolean rightOk = r.right && wider[0] + 150 == 390 && narrower[0] + 80 == 390 && wider[1] == 50 && narrower[1] == 50;
			// left side: the left edge stays at 4
			var l = com.sbrat.core.HudManager.anchor(4, 4, 100, 40, 400, 240);
			boolean leftOk = !l.right && com.sbrat.core.HudManager.resolve(l, 160, 40, 400, 240)[0] == 4;
			// near the bottom: the bottom edge stays at 230
			var b = com.sbrat.core.HudManager.anchor(10, 200, 100, 30, 400, 240);
			int[] taller = com.sbrat.core.HudManager.resolve(b, 100, 50, 400, 240);
			boolean bottomOk = b.bottom && taller[1] + 50 == 230;
			return rightOk && leftOk && bottomOk;
		});
		check("etherwarp items and range", () -> {
			net.minecraft.nbt.CompoundTag aotv = new net.minecraft.nbt.CompoundTag();
			aotv.putByte("ethermerge", (byte) 1);
			aotv.putInt("tuned_transmission", 3);
			net.minecraft.nbt.CompoundTag plain = new net.minecraft.nbt.CompoundTag();
			return com.sbrat.feature.item.EtherwarpHighlight.isEtherwarpItem("ASPECT_OF_THE_VOID", aotv)
					&& !com.sbrat.feature.item.EtherwarpHighlight.isEtherwarpItem("ASPECT_OF_THE_VOID", plain)
					&& com.sbrat.feature.item.EtherwarpHighlight.isEtherwarpItem("ETHERWARP_CONDUIT", plain)
					&& com.sbrat.feature.item.EtherwarpHighlight.range(aotv) == 60
					&& com.sbrat.feature.item.EtherwarpHighlight.range(plain) == 57;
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

	/** Estimated item value with fixed prices, so the sum can be checked exactly. */
	private static void valueTest() {
		{
			net.minecraft.nbt.CompoundTag d = new net.minecraft.nbt.CompoundTag();
			net.minecraft.nbt.CompoundTag ench = new net.minecraft.nbt.CompoundTag();
			ench.putInt("sharpness", 7);
			ench.putInt("ultimate_wise", 5);
			d.put("enchantments", ench);
			d.putInt("rarity_upgrades", 1);
			d.putInt("hot_potato_count", 15);
			d.putInt("upgrade_level", 7);
			net.minecraft.nbt.CompoundTag gems = new net.minecraft.nbt.CompoundTag();
			gems.putString("JASPER_0", "FINE");
			gems.putString("COMBAT_0", "PERFECT");
			gems.putString("COMBAT_0_gem", "SAPPHIRE");
			d.put("gems", gems);
			net.minecraft.nbt.ListTag scrolls = new net.minecraft.nbt.ListTag();
			scrolls.add(net.minecraft.nbt.StringTag.valueOf("IMPLOSION_SCROLL"));
			d.put("ability_scroll", scrolls);
			java.util.Map<String, Double> p = java.util.Map.of("ENCHANTMENT_SHARPNESS_7", 10e6, "ENCHANTMENT_ULTIMATE_WISE_5", 2e6,
					"RECOMBOBULATOR_3000", 6e6, "HOT_POTATO_BOOK", 80e3, "FUMING_POTATO_BOOK", 1e6, "FINE_JASPER_GEM", 100e3,
					"PERFECT_SAPPHIRE_GEM", 5e6, "FIRST_MASTER_STAR", 10e6, "SECOND_MASTER_STAR", 20e6, "IMPLOSION_SCROLL", 300e6);
			var est = com.sbrat.data.ItemValue.estimate(d, "HYPERION", id -> p.getOrDefault(id, 0.0), 700e6);
			// applied worth: 12M enchants x0.85 + 6M recomb x0.8 + (0.8M hot + 5M fuming x0.6) books + 30M stars + 5.1M gems + 300M scroll
			// = 10.2 + 4.8 + 3.8 + 30 + 5.1 + 300 = 353.9M
			check("estimated item value adds up upgrades", Math.abs(est.extras() - 353.9e6) < 1
					&& Math.abs(est.total() - 1053.9e6) < 1 && est.parts().size() == 6, "extras " + est.extras() + " parts " + est.parts());
			check("item value lists each enchant and gem", () -> est.parts().get(0).details().stream().map(com.sbrat.data.ItemValue.Part::label).toList()
					.equals(List.of("Sharpness 7", "Ultimate Wise 5"))
					&& est.parts().stream().filter(x -> x.label().equals("Gemstones")).findFirst().orElseThrow().details().get(0).label().equals("Perfect Sapphire"));
			check("item value counts star essence", () -> {
				var cost = List.of(java.util.Map.of("ESSENCE_WITHER", 100), java.util.Map.of("ESSENCE_WITHER", 200));
				var two = com.sbrat.data.ItemValue.estimate(d, "HYPERION", id -> id.equals("ESSENCE_WITHER") ? 1000 : 0, 0, cost);
				return Math.abs(two.extras() - 300 * 1000 * 0.75) < 1;
			});
			check("a book's enchants are only counted once", () -> com.sbrat.data.ItemValue.estimate(d, "ENCHANTMENT_SHARPNESS_7", id -> id.startsWith("ENCH") ? 1e6 : 0, 0).extras() == 0
					&& com.sbrat.data.ItemValue.estimate(d, "ENCHANTED_BOOK", id -> id.startsWith("ENCH") ? 1e6 : 0, 0).extras() == 2e6);
			check("trade box", () -> {
				var lines = com.sbrat.feature.item.TradeValue.lines(
						List.of(new com.sbrat.feature.item.TradeValue.Offered("Coins", 1, 1_250_000, List.of(0))),
						List.of(new com.sbrat.feature.item.TradeValue.Offered("Odd Thing", 1, Double.NaN, List.of(5)),
								new com.sbrat.feature.item.TradeValue.Offered("Enchanted Diamond", 2, 2_500_000, List.of(6))), false, 5)
						.stream().map(com.sbrat.feature.item.TradeValue.Line::text).toList();
				return lines.equals(List.of("§6You give: §e1.25M", " §7Coins §61,250,000", "§6You get: §e2.5M", " §7Odd Thing §c?",
						" §7Enchanted Diamond §8x2 §62.5M", "§aYou're up 1.25M (100%) §8(not counting ?)"));
			});
		}
	}


	private static void chatTests() {
		SkyblockState.overrideForSelfTest("Hub");
		SkyToolsConfig c = SkyToolsConfig.get();

		check("filter: watchdog hidden", () -> chat("Watchdog has banned 1,234 players in the last 7 days.") == null);
		check("filter: lobby join hidden", () -> chat("§b[MVP§c+§b] Steve§6 joined the lobby!") == null);
		check("filter: blocks in the way hidden", () -> chat("§cThere are blocks in the way!") == null);
		check("filter: ability damage hidden", () -> chat("§7Your Implosion hit §c3 §7enemies for §c1,234,567 §7damage.") == null);
		check("filter: player chat kept", () -> chat("[287] [MVP+] Steve: hello") != null);
		check("dungeon spam hidden only in dungeons", () -> {
			boolean was = c.chat.hideDungeonSpam;
			c.chat.hideDungeonSpam = true;
			boolean outside = chat("RARE DROP! Ancient Rose (+120% ✯ Magic Find)") != null;
			SkyblockState.dungeonForSelfTest("F7");
			boolean inside = chat("RARE DROP! Ancient Rose (+120% ✯ Magic Find)") == null
					&& chat("[NPC] Mort: Here, I found this map when I first entered the dungeon.") == null
					&& chat("Your Archer stats are doubled because you are the only player using this class!") == null
					&& chat("Bob has obtained Superboom TNT!") == null
					&& chat("Bob has obtained Wither Key!") != null
					&& chat("[287] Bob: RARE DROP! lol") != null;
			SkyblockState.dungeonForSelfTest("");
			c.chat.hideDungeonSpam = was;
			return outside && inside;
		});
		check("party list read with online dots", () -> {
			com.sbrat.feature.party.Party.resetForTest();
			chat("§9§m-----------------------------------------------------");
			chat("§6Party Members (3)");
			chat("§eParty Leader: §b[MVP§c+§b] Bob §a●");
			chat("§eParty Members: §7Carl §c● §a[VIP] Dave §a●");
			chat("§9§m-----------------------------------------------------");
			var m = com.sbrat.feature.party.Party.members();
			return com.sbrat.feature.party.Party.inParty() && m.size() == 3
					&& m.get(0).name().equals("Bob") && m.get(0).rank().equals("MVP+") && m.get(0).role() == com.sbrat.feature.party.Party.Role.LEADER
					&& Boolean.TRUE.equals(m.get(0).online())
					&& m.get(1).name().equals("Carl") && Boolean.FALSE.equals(m.get(1).online())
					&& m.get(2).name().equals("Dave") && m.get(2).rank().equals("VIP") && Boolean.TRUE.equals(m.get(2).online());
		});
		check("party list reply hidden only when the panel asked", () -> {
			boolean shownNormally = chat("§6Party Members (2)") != null;
			com.sbrat.feature.party.Party.hideRepliesForTest();
			// (realistic colours: Hypixel always colours the dot, and Catharsis's bundled SkyBlockAPI expects that)
			boolean hidden = chat("§6Party Members (2)") == null && chat("§eParty Leader: §b[MVP§c+§b] Bob §a●") == null;
			boolean otherChatKept = chat("[287] Steve: hello") != null;
			chat("You are not currently in a party.");
			boolean notInParty = !com.sbrat.feature.party.Party.inParty();
			com.sbrat.feature.party.Party.resetForTest();
			return shownNormally && hidden && otherChatKept && notInParty;
		});
		check("leaving the party clears the member list", () -> {
			com.sbrat.feature.party.Party.resetForTest();
			boolean ok = true;
			for (String gone : new String[]{"You left the party.", "[MVP+] Bob has disbanded the party!",
					"You have been kicked from the party by [VIP] Carl", "The party was disbanded because all invites expired and the party was empty."}) {
				chat("§6Party Members (2)");
				chat("§eParty Leader: §b[MVP§c+§b] Bob §a●");
				boolean was = com.sbrat.feature.party.Party.inParty();
				chat(gone);
				ok &= was && !com.sbrat.feature.party.Party.inParty() && com.sbrat.feature.party.Party.members().isEmpty();
			}
			// someone typing it in chat doesn't count
			chat("§6Party Members (2)");
			chat("§eParty Leader: §b[MVP§c+§b] Bob §a●");
			chat("[287] Steve: You left the party.");
			boolean spoofIgnored = com.sbrat.feature.party.Party.inParty();
			com.sbrat.feature.party.Party.resetForTest();
			return ok && spoofIgnored;
		});
		check("party duplicate class detection", () -> {
			var pc = com.sbrat.feature.party.PartyClasses.class;
			com.sbrat.feature.party.PartyClasses.resetForTest();
			com.sbrat.feature.party.Party.resetForTest();
			chat("§6Party Members (3)");
			chat("§eParty Leader: §b[MVP§c+§b] Bob §a●");
			chat("§eParty Members: §7Carl §a● §a[VIP] Dave §a●");
			chat("§dParty Finder §f> §bCarl §ejoined the dungeon group! (§bMage Level 42§e)");
			chat("Party Finder > Dave joined the dungeon group! (Mage Level 38)");
			boolean read = "Mage".equals(com.sbrat.feature.party.PartyClasses.classOf("carl"))
					&& "Mage".equals(com.sbrat.feature.party.PartyClasses.classOf("Dave"))
					&& com.sbrat.feature.party.PartyClasses.classOf("Bob").isEmpty();
			chat("Party Finder > Dave set their class to Healer Level 30");
			boolean changed = "Healer".equals(com.sbrat.feature.party.PartyClasses.classOf("Dave"));
			// a profile lookup never overrides what Party Finder said
			com.sbrat.feature.party.PartyClasses.put("Carl", "Tank", 0, com.sbrat.feature.party.PartyClasses.Source.PROFILE);
			boolean kept = "Mage".equals(com.sbrat.feature.party.PartyClasses.classOf("Carl"));
			// a class seen in the last run gives way to one they picked since
			com.sbrat.feature.party.PartyClasses.put("Dave", "Archer", 0, com.sbrat.feature.party.PartyClasses.Source.TAB);
			chat("Party Finder > Dave set their class to Tank Level 31!");
			kept &= "Tank".equals(com.sbrat.feature.party.PartyClasses.classOf("Dave"));
			var map = new java.util.LinkedHashMap<String, String>();
			map.put("Bob", "Mage"); map.put("Carl", "Mage"); map.put("Dave", "Healer"); map.put("Eve", ""); map.put("Finn", "Healer");
			var d = com.sbrat.feature.party.PartyClasses.duplicates(map);
			boolean dupes = d.size() == 2 && d.get("Mage").equals(java.util.List.of("Bob", "Carl"))
					&& d.get("Healer").equals(java.util.List.of("Dave", "Finn"));
			boolean none = com.sbrat.feature.party.PartyClasses.duplicates(java.util.Map.of("A", "Mage", "B", "Tank", "C", "")).isEmpty();
			boolean missing = com.sbrat.feature.party.PartyClasses.missing(java.util.List.of("Mage", "Tank", "Archer"))
					.equals(java.util.List.of("Berserk", "Healer"));
			boolean ignored = com.sbrat.feature.party.PartyClasses.read("Party > Bob: joined the dungeon group! (Mage Level 1)") == null;
			com.sbrat.feature.party.PartyClasses.resetForTest();
			com.sbrat.feature.party.Party.resetForTest();
			return pc != null && read && changed && kept && dupes && none && missing && ignored;
		});
		check("commission complete message recognised", () ->
				"MITHRIL MINER".equals(com.sbrat.feature.mining.Commissions.completedName("MITHRIL MINER Commission Complete! Visit the King to claim your rewards!"))
						&& "".equals(com.sbrat.feature.mining.Commissions.completedName("COMMISSION COMPLETE!"))
						&& com.sbrat.feature.mining.Commissions.completedName("[287] Bob: Commission Complete!") == null
						&& com.sbrat.feature.mining.Commissions.completedName("Mithril Miner: 45%") == null);
		check("commission completions counted exactly once", () -> {
			var C = com.sbrat.feature.mining.Commissions.class;
			com.sbrat.feature.mining.Commissions.resetForTest();
			com.sbrat.feature.mining.Commissions.apply(com.sbrat.feature.mining.Commissions.parse(
					List.of("Commissions:", "Mithril Miner: 95%", "Goblin Slayer: 10%")), true);
			// chat says Mithril Miner is done before the tab list knows
			chat("MITHRIL MINER Commission Complete! Visit the King to claim your rewards!");
			boolean instant = com.sbrat.feature.mining.Commissions.completedThisSession() == 1
					&& com.sbrat.feature.mining.Commissions.current().get(0).done();
			// tab still lagging, then catching up: no extra count, stays DONE
			com.sbrat.feature.mining.Commissions.apply(com.sbrat.feature.mining.Commissions.parse(
					List.of("Commissions:", "Mithril Miner: 97%", "Goblin Slayer: 40%")), true);
			boolean stillDone = com.sbrat.feature.mining.Commissions.current().get(0).done();
			com.sbrat.feature.mining.Commissions.apply(com.sbrat.feature.mining.Commissions.parse(
					List.of("Commissions:", "Mithril Miner: DONE", "Goblin Slayer: 40%")), true);
			// Goblin Slayer finishes and only the tab list says so
			com.sbrat.feature.mining.Commissions.apply(com.sbrat.feature.mining.Commissions.parse(
					List.of("Commissions:", "Mithril Miner: DONE", "Goblin Slayer: DONE")), true);
			boolean two = com.sbrat.feature.mining.Commissions.completedThisSession() == 2;
			// leaving the commission section empty on a mining island clears the stale list
			for (int i = 0; i < 6; i++) com.sbrat.feature.mining.Commissions.apply(List.of(), true);
			boolean cleared = com.sbrat.feature.mining.Commissions.current().isEmpty();
			com.sbrat.feature.mining.Commissions.resetForTest();
			return C != null && instant && stillDone && two && cleared;
		});
		check("filter: implosion 1 enemy decimal", () -> chat("§7Your Implosion hit §c1 §7enemy for §c188,887.4 §7damage.") == null);
		check("filter works if Fabric swaps event order", () -> chatModifyFirst("§7Your Implosion hit §c1 §7enemy for §c188,887.4 §7damage.") == null
				&& chatModifyFirst("[287] [MVP+] Steve: hello") != null && chatModifyFirst("Watchdog has banned 5 players in the last 7 days.") == null);
		check("shown messages still get edited", () -> {
			Component tagged = chat("Party > [MVP+] Bob: hi");
			return tagged != null && tagged.getString().startsWith("▍");
		});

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

		check("hud scale default 1", () -> com.sbrat.core.HudManager.scaleOf("clock") == 1f);
		com.sbrat.core.HudWidget status = com.sbrat.core.HudManager.widgets().stream()
				.filter(w -> w.id.equals("clock")).findFirst().orElse(null);
		check("hud scale nudges and clamps", () -> {
			if (status == null) return false;
			com.sbrat.core.HudManager.nudgeScale(status, 1);
			boolean up = com.sbrat.core.HudManager.scaleOf("clock") == 1.1f;
			for (int i = 0; i < 20; i++) com.sbrat.core.HudManager.nudgeScale(status, 1);
			boolean capped = com.sbrat.core.HudManager.scaleOf("clock") == 2f;
			SkyToolsConfig.get().hudScales.clear();
			return up && capped;
		});

		check("alias f7", () -> ClientSendMessageEvents.MODIFY_COMMAND.invoker().modifySendCommandMessage("f7")
				.equals("joininstance catacombs_floor_seven"));
		check("/pt left alone for Hypixel's playtime", () -> ClientSendMessageEvents.MODIFY_COMMAND.invoker().modifySendCommandMessage("pt")
				.equals("pt") && SkyToolsConfig.get().misc.commandAliases.stream().noneMatch(a -> a.replace(" ", "").startsWith("pt=")));
		check("!pt only works for the players you picked", () -> {
			SkyToolsConfig.Chat cc = SkyToolsConfig.get().chat;
			var players = cc.partyTransferPlayers;
			boolean anyone = cc.partyTransferAnyone;
			cc.partyTransferAnyone = false;
			cc.partyTransferPlayers = new ArrayList<>(List.of(" bob "));
			boolean listed = "party transfer Bob".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !pt", "Me"))
					&& com.sbrat.feature.chat.PartyCommands.refusedTransfer("Party > Bob: !pt", "Me") == null;
			boolean stranger = com.sbrat.feature.chat.PartyCommands.commandFor("Party > [VIP] Carl: !pt", "Me") == null
					&& "Carl".equals(com.sbrat.feature.chat.PartyCommands.refusedTransfer("Party > [VIP] Carl: !pt", "Me"))
					&& com.sbrat.feature.chat.PartyCommands.refusedTransfer("Party > Carl: hello", "Me") == null;
			cc.partyTransferAnyone = true;
			boolean open = "party transfer Carl".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > Carl: !pt", "Me"));
			cc.partyTransferAnyone = anyone;
			cc.partyTransferPlayers = players;
			return listed && stranger && open;
		});
		List<String> transferPlayers = SkyToolsConfig.get().chat.partyTransferPlayers;
		SkyToolsConfig.get().chat.partyTransferPlayers = new ArrayList<>(List.of("Bob"));
		check("party !pt variations transfer", () -> "party transfer Bob".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > [MVP+] Bob: !pt", "Me"))
				&& "party transfer Bob".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > [MVP+] Bob: !PT", "Me"))
				&& "party transfer Bob".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !Ptme", "Me"))
				&& "party transfer Bob".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > [VIP] Bob ♲: !transfer", "Me")));
		SkyToolsConfig.get().chat.partyTransferPlayers = transferPlayers;
		check("party !w variations warp", () -> "party warp".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > [MVP+] Bob: !w", "Me"))
				&& "party warp".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !W", "Me"))
				&& "party warp".equals(com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !warp", "Me")));
		check("party commands only from others in party", () -> com.sbrat.feature.chat.PartyCommands.commandFor("Guild > Bob: !pt", "Me") == null
				&& com.sbrat.feature.chat.PartyCommands.commandFor("[287] Bob: !pt", "Me") == null
				&& com.sbrat.feature.chat.PartyCommands.commandFor("From Bob: !pt", "Me") == null
				&& com.sbrat.feature.chat.PartyCommands.commandFor("Party > [MVP+] Me: !pt", "Me") == null
				&& com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: please !pt me", "Me") == null
				&& com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !ptt", "Me") == null);
		check("party commands respect settings", () -> {
			SkyToolsConfig.Chat cc = SkyToolsConfig.get().chat;
			cc.partyCommandWarp = false;
			boolean warpOff = com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !w", "Me") == null;
			cc.partyCommandWarp = true;
			cc.partyCommands = false;
			boolean allOff = com.sbrat.feature.chat.PartyCommands.commandFor("Party > Bob: !pt", "Me") == null;
			cc.partyCommands = true;
			return warpOff && allOff;
		});
		chatWaypointTests();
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

	/** Live check against the real published v0.27.0 release (the first with one jar for every Minecraft version): every updater check must pass, and a tampered digest must fail. */
	private static void updaterNetworkTests() {
		try {
			String body = Http.get(java.net.URI.create("https://api.github.com/repos/TheRatManPart2/sb-rat/releases/tags/v0.27.0"))
					.get(30, java.util.concurrent.TimeUnit.SECONDS);
			var release = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
			var plan = com.sbrat.feature.misc.AutoUpdater.plan(release, "0.0.0", System.currentTimeMillis(), true);
			byte[] jar = com.sbrat.feature.misc.AutoUpdater.verify(plan).get(90, java.util.concurrent.TimeUnit.SECONDS);
			check("real release passes every updater check", jar.length > 100_000, jar.length + " bytes");
			var tampered = new com.sbrat.feature.misc.AutoUpdater.Plan(plan.version(), plan.jarName(), plan.jarUrl(), plan.sumsUrl(),
					"0000000000000000000000000000000000000000000000000000000000000000", plan.publishedAt());
			boolean rejected;
			try {
				com.sbrat.feature.misc.AutoUpdater.verify(tampered).get(90, java.util.concurrent.TimeUnit.SECONDS);
				rejected = false;
			} catch (java.util.concurrent.ExecutionException e) {
				rejected = true;
			}
			check("tampered release is rejected", rejected, "");
		} catch (Exception e) {
			check("real release passes every updater check", false, e.toString());
		}
	}

	private static void priceTests(Minecraft mc) {
		updaterNetworkTests();
		check("craft flips, upgrades and accessories at real prices", () -> {
			var flips = com.sbrat.feature.money.CraftFlips.find(com.sbrat.feature.money.CraftFlips.Sort.BEST);
			for (var f : flips.flips().subList(0, Math.min(15, flips.flips().size()))) {
				SkyTools.LOGGER.info("Craft flip: {} costs {}, sells for {}, {} a day", f.id(), com.sbrat.util.Numbers.coins(f.cost()),
						com.sbrat.util.Numbers.coins(f.sale()), com.sbrat.util.Numbers.coins(f.perDay()));
			}
			var bag = java.util.List.of(com.sbrat.feature.item.Accessories.Owned.plain("SPEED_RING", false));
			var power = com.sbrat.feature.money.Upgrades.bestPower(bag);
			for (var b : power.subList(0, Math.min(10, power.size()))) {
				SkyTools.LOGGER.info("Accessory: {} for {}, +{} power{}", b.accessory().id(), com.sbrat.util.Numbers.coins(b.cost()), b.gain(), b.craft() == null ? "" : ", crafted");
			}
			var skills = com.sbrat.feature.money.Upgrades.skills();
			for (var s : skills) SkyTools.LOGGER.info("Skill: {} with {} {} for {}", s.name(), s.amount(), s.item(), com.sbrat.util.Numbers.coins(s.cost()));
			if (Prices.bazaarCount() == 0 || Prices.binCount() == 0) {
				SkyTools.LOGGER.warn("[selftest] no prices, so craft flips weren't checked");
				return true;
			}
			return !flips.flips().isEmpty() && power.size() > 30 && skills.stream().anyMatch(s -> s.name().equals("Alchemy"))
					&& com.sbrat.data.CraftBook.of("ENCHANTED_SUGAR_CANE").getFirst().parts().equals(java.util.Map.of("ENCHANTED_SUGAR", 160));
		});
		check("/bz and /ahs name autofill order", () -> {
			var names = List.of("Enchanted Diamond", "Diamond", "Diamond Block", "Refined Diamond", "Hyperion");
			var m = com.sbrat.feature.misc.MarketCommands.matching("diam", names, 10);
			// starts-with first (sorted as given), then word-start, then anywhere
			return m.equals(List.of("Diamond", "Diamond Block", "Enchanted Diamond", "Refined Diamond"))
					&& com.sbrat.feature.misc.MarketCommands.matching("", names, 2).size() == 2;
		});
		check("/bz and /ahs autofill skips mid-word matches unless nothing else fits", () -> {
			var names = List.of("Bartender Hat", "Ender Pearl", "Enchanted Ender Pearl");
			return com.sbrat.feature.misc.MarketCommands.matching("ender", names, 10).equals(List.of("Ender Pearl", "Enchanted Ender Pearl"))
					&& com.sbrat.feature.misc.MarketCommands.matching("tender", names, 10).equals(List.of("Bartender Hat"));
		});
		check("/ahs autofill only lists auction items", () -> {
			var names = com.sbrat.feature.misc.MarketCommands.auctionNames(List.of("HYPERION", "ENDER_DRAGON;4", "ENCHANTED_DIAMOND"), List.of("ENCHANTED_DIAMOND"));
			return names.contains("Hyperion") && names.contains("Ender Dragon") && !names.contains("Enchanted Diamond");
		});
		check("bazaar search: reforge name finds its stone", () -> "Precursor Gear".equals(com.sbrat.feature.misc.ReforgeStones.stoneFor(" Ancient "))
				&& com.sbrat.feature.misc.ReforgeStones.stoneFor("ancient sword") == null
				&& com.sbrat.feature.misc.ReforgeStones.stonesStartingWith("anc").contains("Precursor Gear")
				&& com.sbrat.feature.misc.SearchAbbreviations.isBazaarMenu("Bazaar ➜ Mining")
				&& !com.sbrat.feature.misc.SearchAbbreviations.isBazaarMenu("Auctions Browser"));
		check("reforge stones are real items, most on the bazaar", () -> {
			if (Prices.bazaarCount() == 0) return true;
			// Which stones the bazaar sells is up to Hypixel (searches skip the others); a name that's no item at all is our typo.
			var stones = com.sbrat.feature.misc.ReforgeStones.STONES;
			var unknown = stones.values().stream().filter(n -> ItemRepo.idByName(n).isEmpty()).toList();
			var notSold = stones.entrySet().stream().filter(e -> com.sbrat.feature.misc.MarketCommands.bazaarStoneFor(e.getKey()) == null)
					.map(java.util.Map.Entry::getValue).toList();
			SkyTools.LOGGER.info("[selftest] reforge stones: no such item {}, not on the bazaar {}", unknown, notSold);
			return unknown.isEmpty() && notSold.size() < stones.size() / 2;
		});
		check("/ahs autofill finds real items", () -> com.sbrat.feature.misc.MarketCommands.matching("hyper", ItemRepo.allNames(), 10)
				.stream().anyMatch(n -> n.equalsIgnoreCase("Hyperion")));
		check("bazaar loaded", Prices.bazaarCount() > 1000, Prices.bazaarCount() + " products");
		check("lowest BIN loaded", Prices.binCount() > 1000, Prices.binCount() + " items");
		check("item list loaded", ItemRepo.count() > 3000, ItemRepo.count() + " items");
		check("star costs loaded", ItemRepo.starCosts("HYPERION").size() == 5 && ItemRepo.starCosts("HYPERION").get(0).containsKey("ESSENCE_WITHER")
				&& ItemRepo.starCosts("CRIMSON_CHESTPLATE").size() > 5, ItemRepo.starCosts("HYPERION") + " / " + ItemRepo.starCosts("CRIMSON_CHESTPLATE"));
		check("search short names: swap whole searches only, on the search sign", () -> {
			var sa = com.sbrat.feature.misc.SearchAbbreviations.class;
			boolean swap = "Aspect of the Void".equals(com.sbrat.feature.misc.SearchAbbreviations.expand(" AOTV "))
					&& "Hot Potato Book".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("hpb"))
					&& "Daedalus Blade".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("Daedalus  Axe"))
					&& "Enchanted Diamond Block".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("ench Diamond Block"))
					&& "aotv skin".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("aotv skin"))
					&& "Hyperion".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("Hyperion")) && "Hyperion".equals(com.sbrat.feature.misc.SearchAbbreviations.expand("Hype"))
					&& com.sbrat.feature.misc.SearchAbbreviations.expandOrNull("") == null;
			boolean sign = com.sbrat.feature.misc.SearchAbbreviations.isSearchSign(new String[]{"aotv", "^^^^^^^^^^^^^^^", "Enter query", ""})
					&& !com.sbrat.feature.misc.SearchAbbreviations.isSearchSign(new String[]{"5m", "^^^^^^^^^^^^^^^", "Your auction", "starting bid"})
					&& !com.sbrat.feature.misc.SearchAbbreviations.isSearchSign(new String[]{"", "", "", ""});
			return sa != null && swap && sign;
		});
		check("rat pet drop starts the party, other pets don't", () -> {
			boolean found = "Rat".equals(com.sbrat.feature.chat.RatCelebration.ratPet("PET DROP! Rat (+250% ✯ Magic Find)"))
					&& com.sbrat.feature.chat.RatCelebration.ratPet("RARE DROP! Legendary Rat") != null
					&& com.sbrat.feature.chat.RatCelebration.ratPet("PET DROP! [Lvl 1] Rat") != null
					&& com.sbrat.feature.chat.RatCelebration.ratPet("PET DROP! Rat Pet") != null;
			boolean ignored = com.sbrat.feature.chat.RatCelebration.ratPet("PET DROP! Baby Yeti") == null
					&& com.sbrat.feature.chat.RatCelebration.ratPet("RARE DROP! Pirate Rat Skin") == null
					&& com.sbrat.feature.chat.RatCelebration.ratPet("RARE DROP! Ratatouille") == null
					&& com.sbrat.feature.chat.RatCelebration.ratPet("[MVP+] Steve: PET DROP! Rat") == null;
			return found && ignored;
		});
		check("drop lines: item name found, hover only on the name", () -> {
			var dt = com.sbrat.feature.chat.DropTooltips.class;
			boolean names = "Enchanted Diamond".equals(com.sbrat.feature.chat.DropTooltips.dropName("RARE DROP! Enchanted Diamond (+123% ✯ Magic Find)"))
					&& "Warden Heart".equals(com.sbrat.feature.chat.DropTooltips.dropName("CRAZY RARE DROP! (Warden Heart) (+345% ✯ Magic Find)"))
					&& "Griffin Feather".equals(com.sbrat.feature.chat.DropTooltips.dropName("RARE DROP! You dug out a Griffin Feather!"))
					&& "Revenant Viscera".equals(com.sbrat.feature.chat.DropTooltips.dropName("RARE DROP! 2x Revenant Viscera"))
					&& "Shadow Assassin Chestplate".equals(com.sbrat.feature.chat.DropTooltips.dropName("VERY RARE DROP! Shadow Assassin Chestplate"))
					&& "Revenant Shard".equals(com.sbrat.feature.chat.DropTooltips.dropName("VERY RARE DROP! (Revenant Shard) (+105 ✯ Magic Find)"))
					&& "Revenant Shard".equals(com.sbrat.feature.chat.DropTooltips.dropName("VERY RARE DROP! (Revenant Shard) (+105 Magic Find)"))
					&& com.sbrat.feature.chat.DropTooltips.dropName("[MVP+] Steve: RARE DROP! Hyperion") == null
					&& com.sbrat.feature.chat.DropTooltips.dropName("You picked up a Hyperion") == null;
			boolean id = ItemRepo.count() == 0 || "ENCHANTED_DIAMOND".equals(com.sbrat.feature.chat.DropTooltips.idFor("Enchanted Diamond"));
			var hover = new net.minecraft.network.chat.HoverEvent.ShowText(net.minecraft.network.chat.Component.literal("x"));
			var msg = net.minecraft.network.chat.Component.literal("RARE DROP! ").withStyle(net.minecraft.ChatFormatting.GOLD)
					.append(net.minecraft.network.chat.Component.literal("Enchanted Diamond (+5% ✯ Magic Find)").withStyle(net.minecraft.ChatFormatting.BLUE));
			var out = com.sbrat.util.Text.restyle(msg, 11, 28, s -> s.withHoverEvent(hover));
			java.util.List<String> hovered = new java.util.ArrayList<>(), plain = new java.util.ArrayList<>();
			out.visit((style, text) -> {
				(style.getHoverEvent() != null ? hovered : plain).add(text);
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			boolean split = out.getString().equals(msg.getString()) && hovered.equals(java.util.List.of("Enchanted Diamond"))
					&& plain.equals(java.util.List.of("RARE DROP! ", " (+5% ✯ Magic Find)"));
			boolean tooltip = true;
			boolean itemsReady;
			try {
				itemsReady = !new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER).isEmpty();
			} catch (RuntimeException e) {
				itemsReady = false; // no world loaded here: items can't be built, so the hover must quietly be skipped
			}
			if (!itemsReady) tooltip = com.sbrat.feature.chat.DropTooltips.hoverFor("ENCHANTED_DIAMOND") == null;
			else if (ItemRepo.count() > 0) {
				var h = com.sbrat.feature.chat.DropTooltips.hoverFor("ENCHANTED_DIAMOND");
				var stack = h instanceof net.minecraft.network.chat.HoverEvent.ShowItem si ? si.item().create() : net.minecraft.world.item.ItemStack.EMPTY;
				var lines = stack.isEmpty() ? java.util.List.<net.minecraft.network.chat.Component>of()
						: stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.EMPTY, null, net.minecraft.world.item.TooltipFlag.NORMAL);
				tooltip = "ENCHANTED_DIAMOND".equals(com.sbrat.util.SkyblockItems.skyblockId(stack))
						&& !lines.isEmpty() && com.sbrat.util.Text.strip(lines.getFirst()).equals("Enchanted Diamond");
			}
			return dt != null && names && id && split && tooltip;
		});
		check("wheel scrolls a tall tooltip, not chat, only while it shows", () -> {
			List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> all = new ArrayList<>();
			for (int i = 0; i < 80; i++) {
				all.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(
						Component.literal("Line " + i).getVisualOrderText()));
			}
			var font = Minecraft.getInstance().font;
			com.sbrat.feature.tooltip.TooltipScroll.window(all, font, 240);
			boolean tall = com.sbrat.feature.tooltip.TooltipScroll.takesWheel() == com.sbrat.feature.tooltip.TooltipScroll.enabled();
			com.sbrat.feature.tooltip.TooltipScroll.window(all.subList(0, 5), font, 240);
			return tall && !com.sbrat.feature.tooltip.TooltipScroll.takesWheel();
		});
		check("dropped pets, colors from chat", () -> {
			var msg = Component.literal("PET DROP! ").append(Component.literal("Baby Yeti").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
			boolean color = com.sbrat.feature.chat.DropTooltips.nameColor("Baby Yeti", msg) == 0xAA00AA
					&& com.sbrat.feature.chat.DropTooltips.nameColor("Fel Pearl", Component.literal("§6§lRARE DROP! §r§9Fel Pearl")) == 0x5555FF;
			if (Minecraft.getInstance().level == null) return color; // items can't be built without a world
			var row = com.sbrat.feature.chat.DropTooltips.withHovers(Component.literal("§r§6§lREWARDS\n    §r§9Enchanted Diamond §r§8x2\nDone"));
			List<String> hovered = new ArrayList<>();
			row.visit((style, text) -> {
				if (style.getHoverEvent() != null) hovered.add(com.sbrat.util.Text.strip(text));
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			color &= ItemRepo.count() == 0 || hovered.equals(List.of("Enchanted Diamond"));
			var pet = com.sbrat.feature.chat.DropTooltips.petStandIn("BABY_YETI;3", "Baby Yeti");
			return color && "BABY_YETI;3".equals(com.sbrat.util.SkyblockItems.priceId(pet)) && "EPIC".equals(com.sbrat.util.SkyblockItems.rarity(pet));
		});
		check("search short names point at real items", () -> {
			if (ItemRepo.count() == 0) return true;
			var pets = java.util.Set.of("Golden Dragon", "Ender Dragon");
			var names = ItemRepo.allNames();
			var missing = new java.util.ArrayList<String>();
			for (String to : new java.util.TreeSet<>(com.sbrat.feature.misc.SearchAbbreviations.BUILT_IN.values())) {
				if (pets.contains(to)) continue;
				// whole item names, or an armor set's name every piece starts with
				if (names.stream().noneMatch(n -> n.equalsIgnoreCase(to) || n.toLowerCase(java.util.Locale.ROOT).startsWith(to.toLowerCase(java.util.Locale.ROOT) + " "))) missing.add(to);
			}
			if (!missing.isEmpty()) com.sbrat.SkyTools.LOGGER.info("[selftest] short names with no item: {}", missing);
			return missing.isEmpty();
		});
		check("frozen treasure named from its texture", () -> "WHITE_GIFT".equals(com.sbrat.feature.winter.JerryWorkshop.headItemId(com.sbrat.feature.winter.JerryWorkshop.WHITE_GIFT))
				&& "RED_GIFT".equals(com.sbrat.feature.winter.JerryWorkshop.headItemId("349b2f08ac4e984ec999b5ee264854cc6a6dff23cbc97578ed10521fdcd0e832"))
				&& com.sbrat.feature.winter.JerryWorkshop.headItemId("").isEmpty());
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
		check("bingo pet levels like a common one", () -> Leveling.pet("BINGO", "LEGENDARY", 5_624_785).level() == 100);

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

		check("scamguard ignores links and bait from unlisted players", () -> ScamGuard.entryFor("SomeRandomPlayer") == null);
		check("scamguard finds listed players", () -> {
			ScamGuard.addForSelfTest("SelfTestRatter", "0123456789abcdef0123456789abcdef", "Ratted someone with a fake mod");
			com.sbrat.feature.safety.ScamCheck.Entry e = ScamGuard.entryFor("selftestratter");
			return e != null && e.ratter();
		});
		check("scamguard reads chat senders", () -> com.sbrat.feature.safety.ScamCheck.playerIn("Party > [MVP+] SelfTestRatter: hi").equals("SelfTestRatter")
				&& com.sbrat.feature.safety.ScamCheck.playerIn("[MVP+] SelfTestRatter has invited you to join their party!").equals("SelfTestRatter"));
		// Rat scanner, with made-up signatures (the real list is data/rat-signatures.json in the repo, not in the jar).
		com.sbrat.feature.safety.RatScan.Signatures sigs = com.sbrat.feature.safety.RatScan.Signatures.parse("""
				{"version": 1, "exfil": ["selftest.invalid/hook"], "session": ["selfTestSessionRead"],
				 "sessionClass": ["selftest/sessionholder"], "accounts": ["selftest/accounts.json"],
				 "localStorage": ["selftest/private-storage"], "browserProfile": ["selftest-profile"],
				 "browserPasswords": ["selftest-passwords"]}""");
		String exfilAddress = "https://selftest.invalid/hook/1/x";
		String token = "selftest/SessionHolder selfTestSessionRead";
		check("ratscan flags send address + session token", () -> com.sbrat.feature.safety.RatScan.scanText(exfilAddress + " " + token, sigs).suspicious());
		check("ratscan ignores a send address alone", () -> !com.sbrat.feature.safety.RatScan.scanText(exfilAddress, sigs).suspicious());
		check("ratscan ignores the session token alone", () -> !com.sbrat.feature.safety.RatScan.scanText(token, sigs).suspicious());
		check("ratscan flags private storage", () -> com.sbrat.feature.safety.RatScan.scanText("SelfTest\\Private-Storage", sigs).suspicious());
		check("ratscan ignores a broken jar", () -> !com.sbrat.feature.safety.RatScan.scan(new byte[]{1, 2, 3}, sigs).suspicious());
		check("ratscan refuses too-short signatures", () -> {
			try {
				com.sbrat.feature.safety.RatScan.Signatures.parse("{\"version\":1,\"exfil\":[\"abc\"],\"session\":[\"selfTestSessionRead\"]}");
				return false;
			} catch (IllegalArgumentException e) {
				return true;
			}
		});
		check("wiki lookup uses the new wiki", () -> com.sbrat.feature.item.ItemHotkeys.wikiSearchUrl("Wizard's Breadcrumbs")
				.equals("https://hypixelskyblock.minecraft.wiki/w/Special:Search?search=Wizard%27s+Breadcrumbs"));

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

	/** Dungeon secret waypoints: the room maths offline, then real room files (downloaded) recognised in every rotation. */
	private static void secretWaypointTests() {
		check("room grid and rotations", () -> {
			boolean grid = com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-200) == -200 && com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-170) == -200
					&& com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-169) == -168 && com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-10) == -40
					&& com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-41) == -40 && com.sbrat.feature.dungeon.RoomMatcher.segmentCorner(-201) == -200
					&& !com.sbrat.feature.dungeon.RoomMatcher.onGrid(com.sbrat.feature.dungeon.RoomMatcher.segmentOf(-9, -100));
			boolean inverse = true;
			java.util.Random rnd = new java.util.Random(7);
			for (var d : com.sbrat.feature.dungeon.RoomMatcher.Dir.values()) {
				for (int i = 0; i < 50; i++) {
					net.minecraft.core.BlockPos w = new net.minecraft.core.BlockPos(-200 + rnd.nextInt(190), 60 + rnd.nextInt(40), -200 + rnd.nextInt(190));
					net.minecraft.core.BlockPos r = com.sbrat.feature.dungeon.RoomMatcher.toRoom(d, -170, -138, w);
					inverse &= com.sbrat.feature.dungeon.RoomMatcher.toWorld(d, -170, -138, r.getX(), r.getY(), r.getZ()).equals(w);
				}
			}
			var one = java.util.Set.of(new com.sbrat.feature.dungeon.RoomMatcher.Seg(-200, -200));
			int[] se = com.sbrat.feature.dungeon.RoomMatcher.corner(com.sbrat.feature.dungeon.RoomMatcher.Dir.SE, one);
			boolean known = com.sbrat.feature.dungeon.RoomMatcher.toWorld(com.sbrat.feature.dungeon.RoomMatcher.Dir.NW, -200, -200, 15, 95, 29).equals(new net.minecraft.core.BlockPos(-185, 95, -171))
					&& se[0] == -170 && se[1] == -170
					&& com.sbrat.feature.dungeon.RoomMatcher.toWorld(com.sbrat.feature.dungeon.RoomMatcher.Dir.SE, se[0], se[1], 15, 95, 29).equals(new net.minecraft.core.BlockPos(-185, 95, -199));
			return grid && inverse && known;
		});
		check("room shapes and directions", () -> {
			var S = (java.util.function.BiFunction<Integer, Integer, com.sbrat.feature.dungeon.RoomMatcher.Seg>) com.sbrat.feature.dungeon.RoomMatcher.Seg::new;
			var alongX = java.util.Set.of(S.apply(-200, -200), S.apply(-168, -200));
			var alongZ = java.util.Set.of(S.apply(-200, -200), S.apply(-200, -168), S.apply(-200, -136));
			var ell = java.util.Set.of(S.apply(-168, -200), S.apply(-200, -168), S.apply(-168, -168)); // missing the north-west one
			var square = java.util.Set.of(S.apply(-200, -200), S.apply(-168, -200), S.apply(-200, -168), S.apply(-168, -168));
			var D = com.sbrat.feature.dungeon.RoomMatcher.Dir.class;
			return "1x2".equals(com.sbrat.feature.dungeon.RoomMatcher.shape(alongX)) && "1x3".equals(com.sbrat.feature.dungeon.RoomMatcher.shape(alongZ))
					&& "l-shape".equals(com.sbrat.feature.dungeon.RoomMatcher.shape(ell)) && "2x2".equals(com.sbrat.feature.dungeon.RoomMatcher.shape(square))
					&& com.sbrat.feature.dungeon.RoomMatcher.shape(java.util.Set.of(S.apply(-200, -200), S.apply(-136, -200))) == null
					&& com.sbrat.feature.dungeon.RoomMatcher.directions("1x2", alongX).equals(java.util.List.of(com.sbrat.feature.dungeon.RoomMatcher.Dir.NW, com.sbrat.feature.dungeon.RoomMatcher.Dir.SE))
					&& com.sbrat.feature.dungeon.RoomMatcher.directions("1x3", alongZ).equals(java.util.List.of(com.sbrat.feature.dungeon.RoomMatcher.Dir.NE, com.sbrat.feature.dungeon.RoomMatcher.Dir.SW))
					&& com.sbrat.feature.dungeon.RoomMatcher.directions("l-shape", ell).equals(java.util.List.of(com.sbrat.feature.dungeon.RoomMatcher.Dir.SW))
					&& com.sbrat.feature.dungeon.RoomMatcher.directions("2x2", square).size() == 4
					&& com.sbrat.feature.dungeon.RoomMatcher.dataShapes("1x1").contains("puzzle") && D != null;
		});
		check("room files and block ids", () -> {
			var index = com.sbrat.data.DungeonRoomData.index();
			java.util.Set<String> shapes = new java.util.HashSet<>();
			for (var e : index) shapes.add(e.shape());
			long skeletons = index.stream().filter(e -> e.file().endsWith(".skeleton")).count();
			java.util.Set<String> blockKeys = new java.util.HashSet<>();
			for (var b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) blockKeys.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b).toString());
			boolean ids = true;
			for (String k : com.sbrat.feature.dungeon.RoomMatcher.BLOCK_IDS.keySet()) {
				if (!k.equals("minecraft:double_stone_slab") && !blockKeys.contains(k)) {
					SkyTools.LOGGER.warn("[selftest] block id {} doesn't exist in this Minecraft version", k);
					ids = false;
				}
			}
			boolean badLines = com.sbrat.data.DungeonRoomData.parseIndex("../evil.skeleton " + "a".repeat(64) + " 5\n1x1/a/b.json " + "a".repeat(64) + " 5\n1x1/ok.json xyz 5").isEmpty();
			return index.size() == 276 && skeletons == 138 && shapes.size() == 9 && ids && badLines;
		});
		check("room skeleton parser", () -> {
			int[] blocks = {5, 9, 1 << 24 | 70 << 16 | 3 << 8 | 16, 2 << 24 | 71 << 16 | 4 << 8 | 18};
			java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
			try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(new java.util.zip.DeflaterOutputStream(bytes))) {
				out.writeObject(blocks);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			int[] back = com.sbrat.data.DungeonRoomData.parseSkeleton(bytes.toByteArray());
			boolean rejected;
			try {
				com.sbrat.data.DungeonRoomData.parseSkeleton(java.util.Arrays.copyOf(bytes.toByteArray(), 10));
				rejected = false;
			} catch (IllegalArgumentException e) {
				rejected = true;
			}
			return java.util.Arrays.equals(back, blocks) && rejected;
		});
		check("secret numbers and route spots", () -> {
			var w = com.sbrat.feature.dungeon.SecretWaypoints.class;
			boolean idx = com.sbrat.feature.dungeon.SecretWaypoints.indices("2/3 - Entrance").equals(java.util.Set.of(2, 3))
					&& com.sbrat.feature.dungeon.SecretWaypoints.indices("1 - Chest").equals(java.util.Set.of(1))
					&& com.sbrat.feature.dungeon.SecretWaypoints.indices("Fairy Soul behind Crypt").isEmpty();
			var secrets = java.util.Set.of(1, 2, 3);
			boolean route = com.sbrat.feature.dungeon.SecretWaypoints.routeSpotVisible(java.util.Set.of(2, 3), secrets, java.util.Set.of(2))
					&& !com.sbrat.feature.dungeon.SecretWaypoints.routeSpotVisible(java.util.Set.of(2, 3), secrets, java.util.Set.of(2, 3))
					&& com.sbrat.feature.dungeon.SecretWaypoints.routeSpotVisible(java.util.Set.of(), secrets, secrets)
					&& com.sbrat.feature.dungeon.SecretWaypoints.routeSpotVisible(java.util.Set.of(9), secrets, secrets);
			// The action bar's "found/total": only a rise within the same room's count means you just found some.
			boolean counted = com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(-1, -1, 2, 7) == 0
					&& com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(2, 7, 3, 7) == 1
					&& com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(2, 7, 4, 7) == 2
					&& com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(3, 5, 4, 7) == 0
					&& com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(3, 7, 3, 7) == 0
					&& com.sbrat.feature.dungeon.SecretWaypoints.newlyFound(3, 7, 2, 7) == 0;
			return idx && route && counted && w != null;
		});
		try {
			java.util.List<com.sbrat.data.DungeonRoomData.Room> single = new java.util.ArrayList<>();
			for (String shape : java.util.List.of("puzzle", "trap", "miniboss")) {
				single.addAll(com.sbrat.data.DungeonRoomData.shape(shape).get(120, java.util.concurrent.TimeUnit.SECONDS));
			}
			var doubles = com.sbrat.data.DungeonRoomData.shape("1x2").get(120, java.util.concurrent.TimeUnit.SECONDS);
			var one = java.util.Set.of(new com.sbrat.feature.dungeon.RoomMatcher.Seg(-136, -104));
			var alongX = java.util.Set.of(new com.sbrat.feature.dungeon.RoomMatcher.Seg(-136, -104), new com.sbrat.feature.dungeon.RoomMatcher.Seg(-104, -104));
			var alongZ = java.util.Set.of(new com.sbrat.feature.dungeon.RoomMatcher.Seg(-72, -200), new com.sbrat.feature.dungeon.RoomMatcher.Seg(-72, -168));
			int runs = 0, right = 0;
			long blocksUsed = 0;
			StringBuilder wrong = new StringBuilder();
			for (var segs : java.util.List.of(one, alongX, alongZ)) {
				String shape = com.sbrat.feature.dungeon.RoomMatcher.shape(segs);
				var pool = segs.size() == 1 ? single : doubles;
				for (var room : pool) {
					for (var dir : com.sbrat.feature.dungeon.RoomMatcher.directions(shape, segs)) {
						runs++;
						int[] c = com.sbrat.feature.dungeon.RoomMatcher.corner(dir, segs);
						var match = new com.sbrat.feature.dungeon.RoomMatcher.Match(segs, shape, pool);
						int[] order = room.blocks().clone();
						java.util.Random rnd = new java.util.Random(room.id().hashCode() * 31L + dir.ordinal());
						for (int i = order.length - 1; i > 0; i--) {
							int j = rnd.nextInt(i + 1), t = order[i];
							order[i] = order[j];
							order[j] = t;
						}
						int used = 0;
						for (int b : order) {
							var world = com.sbrat.feature.dungeon.RoomMatcher.toWorld(dir, c[0], c[1], b >>> 24 & 0xFF, b >>> 16 & 0xFF, b >>> 8 & 0xFF);
							used++;
							if (match.check(world, b & 0xFF) == com.sbrat.feature.dungeon.RoomMatcher.State.MATCHED) break;
						}
						blocksUsed += used;
						if (match.state() == com.sbrat.feature.dungeon.RoomMatcher.State.MATCHED && match.room() == room && match.dir() == dir
								&& match.cornerX() == c[0] && match.cornerZ() == c[1]) {
							right++;
						} else if (wrong.length() < 300) {
							wrong.append(room.id()).append(' ').append(dir).append(' ').append(match.state()).append(match.room() == null ? "" : " -> " + match.room().id()).append("; ");
						}
					}
				}
			}
			SkyTools.LOGGER.info("[selftest] room matching: {}/{} right, {} blocks on average", right, runs, runs == 0 ? 0 : blocksUsed / runs);
			check("real dungeon rooms recognised in every rotation", runs > 60 && right == runs, right + "/" + runs + " " + wrong);
			int secrets = 0;
			for (var room : doubles) secrets += room.secrets().size();
			check("room secrets load", secrets > 50, secrets + " secrets in 1x2 rooms");
		} catch (Exception e) {
			check("real dungeon rooms recognised in every rotation", false, e.toString());
		}
	}

	/** Carnival Fruit Digging: clue parsing, a forced answer, and whole simulated games against random digging. */
	private static void fruitDiggingTests() {
		check("fruit digging clues", () -> {
			var F = com.sbrat.feature.events.FruitDigging.class;
			java.util.regex.Matcher t = com.sbrat.feature.events.FruitDigging.TREASURE.matcher("TREASURE! There is an Apple nearby.");
			java.util.regex.Matcher m = com.sbrat.feature.events.FruitDigging.MINES.matcher("MINES! There are 2 bombs hidden nearby.");
			java.util.regex.Matcher r = com.sbrat.feature.events.FruitDigging.REVEAL.matcher("Pomegranate (+300)");
			return t.matches() && t.group(1).equals("Apple") && m.matches() && m.group(1).equals("2")
					&& com.sbrat.feature.events.FruitDigging.MINES.matcher("MINES! There is 1 bomb hidden nearby.").matches()
					&& com.sbrat.feature.events.FruitDigging.NO_FRUIT.matcher("ANCHOR! There are no fruits nearby!").matches()
					&& r.matches() && com.sbrat.feature.events.FruitDiggingSolver.Fruit.byName(r.group(1)) == com.sbrat.feature.events.FruitDiggingSolver.Fruit.POMEGRANATE
					&& com.sbrat.feature.events.FruitDiggingSolver.Fruit.byName("Dragonfruit") == com.sbrat.feature.events.FruitDiggingSolver.Fruit.DRAGONFRUIT
					&& com.sbrat.feature.events.FruitDigging.cellAt(-112, 19) == 0 && com.sbrat.feature.events.FruitDigging.cellAt(-106, 25) == 48
					&& com.sbrat.feature.events.FruitDigging.cellAt(-113, 19) == -1 && com.sbrat.feature.events.FruitDiggingSolver.label(8).equals("B2")
					&& F != null;
		});
		check("fruit digging forced bombs", () -> {
			var S = com.sbrat.feature.events.FruitDiggingSolver.class;
			int n = com.sbrat.feature.events.FruitDiggingSolver.CELLS;
			var known = new com.sbrat.feature.events.FruitDiggingSolver.Fruit[n];
			boolean[] sand = new boolean[n];
			java.util.Arrays.fill(sand, true);
			sand[8] = false;
			known[8] = com.sbrat.feature.events.FruitDiggingSolver.Fruit.MANGO;
			// B2 was dug: 2 bombs among A1, A2 only (the rest of its neighbours were already gone)
			var board = new com.sbrat.feature.events.FruitDiggingSolver.Board(known, sand, new boolean[n],
					java.util.List.of(new com.sbrat.feature.events.FruitDiggingSolver.Bombs(new int[]{0, 1}, 2)), 0, 0, 1, false, 14);
			var a = com.sbrat.feature.events.FruitDiggingSolver.advise(board, 1);
			return a != null && !a.clash() && a.bomb()[0] > 0.999 && a.bomb()[1] > 0.999 && a.cell() != 0 && a.cell() != 1 && S != null;
		});
		check("fruit digging beats random digging", () -> {
			double solverTotal = 0, randomTotal = 0;
			int clashes = 0;
			for (int game = 0; game < 30; game++) {
				solverTotal += playFruitDigging(game, true);
				randomTotal += playFruitDigging(game, false);
				clashes += lastFruitClashes;
			}
			SkyTools.LOGGER.info("[selftest] fruit digging: solver {} avg, random {} avg, {} clue clashes", Math.round(solverTotal / 30), Math.round(randomTotal / 30), clashes);
			return clashes == 0 && solverTotal > randomTotal * 1.15;
		});
	}

	private static int lastFruitClashes;

	/** One simulated game on a random layout; returns the points scored. */
	private static double playFruitDigging(int seed, boolean useSolver) {
		var Fr = com.sbrat.feature.events.FruitDiggingSolver.Fruit.class;
		int n = com.sbrat.feature.events.FruitDiggingSolver.CELLS;
		java.util.List<com.sbrat.feature.events.FruitDiggingSolver.Fruit> bag = new java.util.ArrayList<>();
		for (var f : Fr.getEnumConstants()) for (int i = 0; i < f.count; i++) bag.add(f);
		java.util.Random rnd = new java.util.Random(seed * 1_000_003L + 17);
		java.util.Collections.shuffle(bag, rnd);
		var truth = bag.toArray(new com.sbrat.feature.events.FruitDiggingSolver.Fruit[0]);
		var known = new com.sbrat.feature.events.FruitDiggingSolver.Fruit[n];
		boolean[] sand = new boolean[n], blown = new boolean[n];
		java.util.Arrays.fill(sand, true);
		java.util.List<com.sbrat.feature.events.FruitDiggingSolver.Clue> clues = new java.util.ArrayList<>();
		double points = 0;
		int apples = 0, cherries = 0;
		com.sbrat.feature.events.FruitDiggingSolver.Fruit last = null;
		lastFruitClashes = 0;
		java.util.Random pick = new java.util.Random(seed);
		for (int dig = 0; dig < com.sbrat.feature.events.FruitDiggingSolver.MAX_DIGS; dig++) {
			double mult = last == com.sbrat.feature.events.FruitDiggingSolver.Fruit.POMEGRANATE ? 1.5 : last == com.sbrat.feature.events.FruitDiggingSolver.Fruit.DURIAN ? 0.5 : 1;
			boolean coconut = last == com.sbrat.feature.events.FruitDiggingSolver.Fruit.COCONUT;
			int cell;
			String shovel;
			if (useSolver) {
				var board = new com.sbrat.feature.events.FruitDiggingSolver.Board(known.clone(), sand.clone(), blown.clone(), java.util.List.copyOf(clues),
						apples, cherries, mult, coconut, com.sbrat.feature.events.FruitDiggingSolver.MAX_DIGS - dig);
				var a = com.sbrat.feature.events.FruitDiggingSolver.advise(board, seed * 31L + dig);
				if (a == null) break;
				if (a.clash()) lastFruitClashes++;
				cell = a.cell();
				shovel = a.shovel();
			} else {
				java.util.List<Integer> open = new java.util.ArrayList<>();
				for (int i = 0; i < n; i++) if (sand[i]) open.add(i);
				if (open.isEmpty()) break;
				cell = open.get(pick.nextInt(open.size()));
				shovel = "Mines";
			}
			var got = truth[cell];
			int[] around = java.util.Arrays.stream(com.sbrat.feature.events.FruitDiggingSolver.neighbours(cell)).filter(i -> sand[i] && i != cell).toArray();
			sand[cell] = false;
			known[cell] = got;
			switch (got) {
				case APPLE -> { points += mult * 100 * (apples + 1); apples++; }
				case CHERRY -> { points += mult * (200 + 300 * cherries); cherries++; }
				case BOMB -> {
					if (!coconut) for (int i : around) {
						if (truth[i].edible) {
							sand[i] = false;
							blown[i] = true;
						}
					}
				}
				case RUM, NOTHING -> { }
				default -> points += mult * got.points;
			}
			last = got;
			if (shovel.equals("Mines")) {
				int bombs = 0;
				for (int i : around) if (truth[i] == com.sbrat.feature.events.FruitDiggingSolver.Fruit.BOMB) bombs++;
				clues.add(new com.sbrat.feature.events.FruitDiggingSolver.Bombs(around, bombs));
			} else {
				int worst = -1;
				for (int i : around) {
					if (!truth[i].edible) continue;
					if (worst < 0 || truth[i].rank() < truth[worst].rank()) worst = i;
				}
				if (worst < 0) clues.add(new com.sbrat.feature.events.FruitDiggingSolver.NoFruit(around));
				else {
					clues.add(new com.sbrat.feature.events.FruitDiggingSolver.Worst(around, truth[worst]));
					known[worst] = truth[worst];
				}
			}
		}
		return points;
	}

	/** Tools page, tab editor, item customisation, colors, themes and the building preview. */
	private static void menuAndLookTests() {
		check("tools page first, with its screens and lists", () -> {
			var cats = com.sbrat.config.ui.SettingsRegistry.categories();
			java.util.Set<String> rows = new java.util.HashSet<>();
			for (var sec : cats.getFirst().sections()) for (var st : sec.settings()) rows.add(st.name);
			boolean partyPanel = false;
			for (var cat : cats) for (var sec : cat.sections()) for (var st : sec.settings()) partyPanel |= st.name.equals("Party Panel") && st instanceof com.sbrat.config.ui.Setting.Toggle;
			return cats.getFirst().name().equals("Tools") && cats.get(1).name().equals("General") && partyPanel
					&& rows.containsAll(java.util.List.of("Storage", "Crafting", "Waypoints", "Inventory buttons", "Customise items", "Museum donations", "Missing accessories", "Hunting guide", "Extra mods"));
		});
		check("addons screen lists the mods folder", () -> {
			var mods = com.sbrat.feature.misc.Addons.scan();
			return mods.stream().noneMatch(m -> m.self() && !m.locked());
		});
		check("inventory buttons save and load", () -> {
			var t = new com.sbrat.feature.item.QuickNav.Tab("Bad | name", "/ec", "sb:WOLF;4", "&6My | EC", "Red", 2, new com.sbrat.feature.item.QuickNav.Spot("Right", 3, 1));
			var back = com.sbrat.feature.item.QuickNav.parse(t.line());
			var old = com.sbrat.feature.item.QuickNav.parse("Pets | pets | bone");
			return back != null && back.label().equals("Bad name") && back.command().equals("ec") && back.item().equals("sb:WOLF;4")
					&& back.text().equals("&6My EC") && back.color().equals("Red") && back.wide() == 2 && t.spot().equals(back.spot())
					&& old.item().equals("bone") && old.color().equals("Green") && old.spot() == null && old.wide() == 1
					&& com.sbrat.feature.item.QuickNav.parse("A | b | c | at=Below 0 9 | wide=99 | color=Plaid | new=thing").color().equals("Dark")
					&& com.sbrat.feature.item.QuickNav.parse("A | b | c | at=Below 0 9").spot() == null;
		});
		check("old default inventory buttons get the new look", () -> {
			var lines = new java.util.ArrayList<>(java.util.List.of("Bazaar | bz | emerald", "Bazaar | bz | diamond"));
			com.sbrat.feature.item.QuickNav.upgrade(lines);
			return lines.get(0).equals(com.sbrat.feature.item.QuickNav.DEFAULTS.get(1)) && lines.get(1).equals("Bazaar | bz | diamond");
		});
		check("inventory button text sizes", () -> {
			// GUI scale 3: thirds only, and never under half size
			return com.sbrat.feature.item.QuickNavKey.fit(20, 18, 1, 3) == 2 / 3f && com.sbrat.feature.item.QuickNavKey.fit(90, 18, 1, 3) == 2 / 3f
					&& com.sbrat.feature.item.QuickNavKey.fit(10, 18, 1, 3) == 1 && com.sbrat.feature.item.QuickNavKey.snap(0.7f, 1) == 1
					&& com.sbrat.feature.item.QuickNavKey.snap(0.7f, 2) == 0.5f && com.sbrat.feature.item.QuickNavKey.middleSpace("My Ender Chest") == 8
					&& com.sbrat.feature.item.QuickNavKey.middleSpace("Pets") == -1
					&& com.sbrat.feature.item.QuickNavKey.lastColor("&6My &lDun").equals("&6")
					&& com.sbrat.feature.item.QuickNavKey.lastColor("&#FF8800Dungeon").equals("&#FF8800")
					&& com.sbrat.feature.item.QuickNavKey.lastColor("Dungeon").isEmpty();
		});
		check("item customisation", () -> {
			// items can't be built before a world loads, so check the pieces: the hook is in, and what it answers
			boolean hooked = false;
			for (var m : net.minecraft.core.component.DataComponentHolder.class.getDeclaredMethods()) hooked |= m.getName().contains("sbrat$look");
			var look = new SkyToolsConfig.ItemLook();
			look.name = "&6Golden Blade";
			look.dye = 0x123456;
			look.glint = "off";
			Object name = com.sbrat.feature.item.ItemCustomiser.resolve(net.minecraft.core.component.DataComponents.CUSTOM_NAME, look, null);
			Object dye = com.sbrat.feature.item.ItemCustomiser.resolve(net.minecraft.core.component.DataComponents.DYED_COLOR, look, null);
			Object glint = com.sbrat.feature.item.ItemCustomiser.resolve(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, look, null);
			Object trim = com.sbrat.feature.item.ItemCustomiser.resolve(net.minecraft.core.component.DataComponents.TRIM, look, "unchanged");
			var empty = new SkyToolsConfig.ItemLook();
			boolean raw = com.sbrat.feature.item.ItemCustomiser.raw(() -> "x").equals("x");
			return hooked && raw && name instanceof Component c && c.getString().equals("Golden Blade") && !c.getStyle().isItalic()
					&& c.getSiblings().size() == 1 && c.getSiblings().getFirst().getStyle().getColor() != null
					&& dye instanceof net.minecraft.world.item.component.DyedItemColor d && d.rgb() == 0x123456
					&& Boolean.FALSE.equals(glint) && "unchanged".equals(trim) && empty.isEmpty() && !look.isEmpty()
					&& com.sbrat.feature.item.ItemCustomiser.resolve(net.minecraft.core.component.DataComponents.CUSTOM_NAME, empty, "orig").equals("orig")
					&& com.sbrat.feature.item.LookColor.parse("#ff8800") == 0xFF8800 && com.sbrat.feature.item.LookColor.parse("nope") == -1;
		});
		check("customised armor shows when worn, over texture packs too", () -> {
			boolean worn = false;
			for (var m : net.minecraft.client.renderer.entity.LivingEntityRenderer.class.getDeclaredMethods()) worn |= m.getName().contains("sbrat$wornItem");
			return worn && com.sbrat.feature.item.ItemCustomiser.packsListen();
		});
		check("highlight colors and themes", () -> {
			com.sbrat.config.ui.Setting.Color color = null;
			for (var cat : com.sbrat.config.ui.SettingsRegistry.categories()) for (var sec : cat.sections()) for (var st : sec.settings())
				if (st instanceof com.sbrat.config.ui.Setting.Color c && st.name.equals("Starred mob color")) color = c;
			if (color == null) return false;
			int before = color.get();
			color.next();
			boolean changed = color.get() != before && SkyToolsConfig.get().look.starredMobs == color.get();
			color.reset();
			boolean back = color.get() == 0xFFAA00;
			int original = com.sbrat.core.Theme.ACCENT;
			com.sbrat.core.Theme.apply("Ocean");
			boolean ocean = com.sbrat.core.Theme.ACCENT != original;
			com.sbrat.core.Theme.apply(SkyToolsConfig.get().look.theme);
			return changed && back && ocean && com.sbrat.core.Theme.ACCENT == original && com.sbrat.core.Theme.names().size() == 12
					&& com.sbrat.core.Theme.names().getFirst().equals("Original");
		});
		check("bold text is measured the way it's drawn", () -> {
			// between plain and the game's own bold, so the gaps between letters came from font/gaps.json and not a missing letter
			var font = Minecraft.getInstance().font;
			Component plain = Component.literal("Mm Ww"), bold = Component.literal("Mm Ww").withStyle(net.minecraft.ChatFormatting.BOLD);
			int width = com.sbrat.core.RichText.width(bold);
			return com.sbrat.core.RichText.width(plain) == font.width(plain) && width > font.width(plain) && width <= font.width(bold)
					&& com.sbrat.core.RichText.width(Component.literal("§lMm Ww")) == width;
		});
		check("a prepared line is as wide as the text it's for", () -> {
			for (String text : java.util.List.of("", "Plain", "§lBold§r and plain", "§8Dark §lboth", "   ")) {
				Component line = Component.literal(text);
				if (com.sbrat.core.RichText.line(line).width() != com.sbrat.core.RichText.width(line)) return false;
			}
			return true;
		});
		check("price ids read the same from the item as from its data", () -> {
			var tag = new net.minecraft.nbt.CompoundTag();
			tag.putString("id", "PET");
			tag.putString("petInfo", "{\"type\":\"ENDER_DRAGON\",\"tier\":\"LEGENDARY\"}");
			String want = com.sbrat.util.SkyblockItems.priceId(tag);
			return want.equals("ENDER_DRAGON;4") && com.sbrat.util.SkyblockItems.priceIdOf(net.minecraft.world.item.component.CustomData.of(tag)).equals(want);
		});
		check("HUD boxes stay at their own spot", () -> {
			// fixed layout: each box is drawn exactly where position() says, nothing slides around other boxes
			var all = new java.util.ArrayList<com.sbrat.core.HudWidget>();
			var lines = new java.util.ArrayList<java.util.List<Component>>();
			for (var w : com.sbrat.core.HudManager.widgets()) {
				all.add(w);
				lines.add(w.exampleLines());
			}
			var font = Minecraft.getInstance().font;
			var pos = com.sbrat.core.HudManager.layout(all, lines, font, 1200, 700);
			for (int i = 0; i < all.size(); i++) {
				int[] want = com.sbrat.core.HudManager.position(all.get(i), font, lines.get(i), 1200, 700);
				if (pos.get(i)[0] != want[0] || pos.get(i)[1] != want[1]) return false;
			}
			return true;
		});
		check("tooltips drawn over SB-Rat's screen extras", () -> {
			boolean hooked = false;
			for (var m : net.minecraft.client.gui.screens.Screen.class.getDeclaredMethods()) hooked |= m.getName().contains("sbrat$overlays");
			return hooked;
		});
		check("trapper blindness fog hook", () -> {
			boolean hooked = false;
			for (var m : net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment.class.getDeclaredMethods()) hooked |= m.getName().contains("sbrat$noTrapperBlindness");
			return hooked && !com.sbrat.feature.farming.Trapper.hideBlindness(); // not on the Farming Islands here
		});
		check("trapper helper", () -> {
			Component prompt = Component.literal("Click an option: ").append(Component.literal("[YES]").withStyle(s -> s.withClickEvent(
					new net.minecraft.network.chat.ClickEvent.RunCommand("/chatprompt 1a2b3c YES")))).append(" - ").append(Component.literal("[NO]").withStyle(s -> s.withClickEvent(
					new net.minecraft.network.chat.ClickEvent.RunCommand("/chatprompt 1a2b3c NO"))));
			var q = com.sbrat.feature.farming.Trapper.QUEST.matcher("[NPC] Trevor: You can find your TRACKABLE animal near the Desert Mountain.");
			var a = com.sbrat.feature.farming.Trapper.ANIMAL.matcher("[Lv1] Elusive Rabbit 500/500❤");
			return "chatprompt 1a2b3c YES".equals(com.sbrat.feature.farming.Trapper.yesCommand(prompt))
					&& com.sbrat.feature.farming.Trapper.yesCommand(Component.literal("hi")) == null
					&& q.matches() && q.group(1).equals("TRACKABLE") && com.sbrat.feature.farming.Trapper.AREAS.containsKey(q.group(2))
					&& a.find() && a.group(1).equals("Elusive") && com.sbrat.feature.farming.Trapper.rarityColor("ELUSIVE") == 0xFF55FF;
		});
		check("fonts load and switch", () -> {
			var look = SkyToolsConfig.get().look;
			String saved = look.font;
			var font = Minecraft.getInstance().font;
			String text = "Hello SkyBlock 1,234 coins";
			try {
				// Two fonts can be equally wide for one text, so tell them apart by several.
				var widths = new java.util.LinkedHashMap<String, List<Integer>>();
				for (String f : List.of("Minecraft", "Inter", "Open Sans", "Nunito", "Rubik", "Unifont")) {
					look.font = f;
					widths.put(f, java.util.stream.Stream.of(text, "iiiiiiiiii", "WWWWWWWWWW", "0123456789").map(font::width).toList());
				}
				SkyTools.LOGGER.info("[selftest] font widths: {}", widths);
				return widths.values().stream().allMatch(w -> w.getFirst() > 0) && new java.util.HashSet<>(widths.values()).size() == widths.size();
			} finally {
				look.font = saved;
			}
		});
		check("compact tab folds Hypixel's columns", () -> {
			java.util.List<String> tab = new java.util.ArrayList<>();
			for (int i = 0; i < 20; i++) tab.add(i < 3 ? "player" + i : " ");
			for (int i = 0; i < 20; i++) tab.add(" ");
			for (int i = 0; i < 20; i++) tab.add(i == 0 ? "Info" : i == 5 ? "Purse: 1M" : " ");
			var cols = com.sbrat.feature.hud.CompactTab.columns(tab, String::isBlank);
			return cols.size() == 2 && cols.get(0).size() == 3 && cols.get(1).equals(java.util.List.of("Info", "Purse: 1M"));
		});
		check("inventory button places", () -> {
			var three = com.sbrat.feature.item.QuickNav.place(java.util.List.of(com.sbrat.feature.item.QuickNav.parse("A | a"), com.sbrat.feature.item.QuickNav.parse("B | b"), com.sbrat.feature.item.QuickNav.parse("C | c")), "Below");
			var mixed = com.sbrat.feature.item.QuickNav.place(java.util.List.of(com.sbrat.feature.item.QuickNav.parse("A | a"), com.sbrat.feature.item.QuickNav.parse("B | b | x | at=Below 0 0 | wide=2"), com.sbrat.feature.item.QuickNav.parse("C | c | x | at=Below 0 1")), "Below");
			var side = com.sbrat.feature.item.QuickNav.place(java.util.stream.IntStream.range(0, 8).mapToObj(i -> com.sbrat.feature.item.QuickNav.parse("N" + i + " | n")).toList(), "Right");
			var full = com.sbrat.feature.item.QuickNav.place(java.util.stream.IntStream.range(0, com.sbrat.feature.item.QuickNav.MAX).mapToObj(i -> com.sbrat.feature.item.QuickNav.parse("N" + i + " | n")).toList(), "Left");
			int[] below = com.sbrat.feature.item.QuickNav.rect(three.get(1).spot(), 1, 20, 100, 50, 176, 166, true, false);
			int[] above = com.sbrat.feature.item.QuickNav.rect(new com.sbrat.feature.item.QuickNav.Spot("Above", 1, 0), 2, 20, 100, 50, 176, 166, true, false);
			int[] left = com.sbrat.feature.item.QuickNav.rect(new com.sbrat.feature.item.QuickNav.Spot("Left", 1, 0), 2, 20, 100, 50, 176, 166, true, false);
			boolean b = below[0] * 2 + 20 == 2 * 100 + 176 && below[1] == 50 + 166 + 3; // three sit in the middle
			boolean a = above[1] == 50 - 3 - 20 - 22 - 18 && above[2] == 42; // second row, above the search bar
			boolean l = left[0] + left[2] == 100 - 3 && left[1] == 50 + 22;
			boolean m = mixed.get(1).spot().col() == 0 && mixed.get(0).spot().col() == 2 && mixed.get(2).spot().col() == 3;
			boolean r = side.get(6).spot().row() == 6 && side.get(7).spot().equals(new com.sbrat.feature.item.QuickNav.Spot("Right", 0, 1));
			return b && a && l && m && r && full.size() == com.sbrat.feature.item.QuickNav.MAX
					&& full.stream().map(t -> t.spot()).distinct().count() == com.sbrat.feature.item.QuickNav.MAX;
		});
		check("F7 role helper", () -> {
			var tab = java.util.List.of("Party (5)", "[42] Steve (Mage 42)", "[40] Alex (Tank XL)");
			boolean cls = com.sbrat.feature.dungeon.F7Roles.classOf(tab, "Steve").equals("Mage")
					&& com.sbrat.feature.dungeon.F7Roles.classOf(tab, "Alex").equals("Tank")
					&& com.sbrat.feature.dungeon.F7Roles.classOf(tab, "Nobody").isEmpty()
					&& com.sbrat.feature.dungeon.F7Roles.classOf(java.util.List.of("[40] Alex (Tank XL)", "[38] Al (Healer X)"), "Al").equals("Healer");
			boolean steps = com.sbrat.feature.dungeon.F7Roles.stepFor("[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!", 0) == 1
					&& com.sbrat.feature.dungeon.F7Roles.stepFor("[BOSS] Storm: Pathetic Maxor, just like expected.", 1) == 2
					&& com.sbrat.feature.dungeon.F7Roles.stepFor("[BOSS] Goldor: Who dares trespass into my domain?", 2) == 3
					&& com.sbrat.feature.dungeon.F7Roles.stepFor("[BOSS] Goldor: Little ants, plotting and scheming.", 5) == 5
					&& com.sbrat.feature.dungeon.F7Roles.stepFor("The Core entrance is opening!", 6) == 7
					&& com.sbrat.feature.dungeon.F7Roles.stepFor("hello", 3) == -1;
			var p = com.sbrat.feature.dungeon.F7Roles.PROGRESS.matcher("Steve activated a terminal! (7/7)");
			boolean full = true;
			for (var r : com.sbrat.feature.dungeon.F7Roles.ROLES.values()) full &= r.length == com.sbrat.feature.dungeon.F7Roles.STEPS.length;
			return cls && steps && p.matches() && p.group(1).equals("7") && full && com.sbrat.feature.dungeon.F7Roles.ROLES.size() == 5;
		});
		check("dungeon run timers and Fire Freeze", () -> {
			var run = new com.sbrat.feature.dungeon.RunSplits();
			var best = new java.util.HashMap<String, Long>(java.util.Map.of("Blood open", 50_000L, "Total", 100_000L));
			run.onLine("[NPC] Mort: Here, I found this map when I first entered the dungeon.", "F4", best, 0);
			run.onLine("The BLOOD DOOR has been opened!", "F4", best, 40_000);
			run.onLine("[BOSS] The Watcher: You have proven yourself. You may pass.", "F4", best, 60_000);
			run.onLine("[BOSS] Thorn: Welcome Adventurers!", "F4", best, 65_000);
			run.onLine("☠ Defeated Thorn in 01m 30s", "F4", best, 90_000);
			String box = String.join("|", com.sbrat.feature.dungeon.DungeonTimers.build(run, best, 99_000).stream().map(Component::getString).toList());
			boolean hook = false;
			for (var m : net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class.getDeclaredMethods()) hook |= m.getName().contains("sbrat$serverTick");
			return hook && box.equals("F4 run  1:30|Blood open: 40.0s  -10.0s|Blood clear: 20.0s|Boss entry: 5.0s|Thorn: 25.0s|Best run: 1:40  -10.0s")
					&& com.sbrat.feature.dungeon.DungeonTimers.summary(run).getString().equals("F4 in 1:30, 10.0s faster than your best. New best: Blood open 40.0s")
					&& com.sbrat.feature.dungeon.FireFreeze.isStart("[BOSS] The Professor: Oh? You found my Guardians' one weakness?")
					&& com.sbrat.feature.dungeon.FireFreeze.line(64).getString().equals("Fire Freeze: 3.2s")
					&& com.sbrat.feature.dungeon.FireFreeze.line(0).getString().equals("Fire Freeze: NOW");
		});
		check("inventory potion effects hook", () -> {
			int hooks = 0;
			for (var m : net.minecraft.client.gui.screens.inventory.EffectsInInventory.class.getDeclaredMethods())
				if (m.getName().contains("sbrat$hideEffects") || m.getName().contains("sbrat$noEffects")) hooks++;
			return hooks == 2 && SkyToolsConfig.get().items.hideInventoryEffects;
		});
		check("inventory search bar centred", () -> {
			int[] p = com.sbrat.feature.item.InventorySearch.place(100, 50, 176, 166, 300);
			int[] wide = com.sbrat.feature.item.InventorySearch.place(40, 10, 256, 200, 230); // no room above: below it
			boolean centred = p[0] * 2 + p[2] == 100 * 2 + 176 && p[1] + 16 == 48;
			boolean wideCentred = Math.abs((wide[0] * 2 + wide[2]) - (40 * 2 + 256)) <= 1 && wide[1] == 10 + 200 + 2;
			return centred && wideCentred && p[2] == 164;
		});
		check("shift hint only when Shift shows more", () -> {
			var withParts = new com.sbrat.data.ItemValue.Estimate(1_000_000, java.util.List.of(new com.sbrat.data.ItemValue.Part("Recombobulator", 6_000_000)));
			var cheap = new com.sbrat.data.ItemValue.Estimate(1_000_000, java.util.List.of(new com.sbrat.data.ItemValue.Part("Hot potato book", 10_000)));
			var lines = new java.util.ArrayList<Component>();
			boolean breakdown = com.sbrat.feature.item.PriceTooltip.valueLines(withParts, lines);
			boolean none = !com.sbrat.feature.item.PriceTooltip.valueLines(cheap, new java.util.ArrayList<>());
			boolean registered = com.sbrat.feature.tooltip.ShiftHint.TEXT.equals("Press Shift for more info") && SkyToolsConfig.get().items.shiftHint;
			return breakdown && none && registered && lines.size() == 1;
		});
		check("zoom", () -> {
			boolean hooked = false;
			for (var m : net.minecraft.client.Camera.class.getDeclaredMethods()) hooked |= m.getName().contains("sbrat$zoom");
			boolean mouse = false;
			for (var m : net.minecraft.client.MouseHandler.class.getDeclaredMethods()) mouse |= m.getName().contains("sbrat$zoomScroll");
			double in = com.sbrat.feature.misc.Zoom.step(4, 1), out = com.sbrat.feature.misc.Zoom.step(4, -1);
			double s = com.sbrat.feature.misc.Zoom.slowed(0.5, 8);
			double before = Math.pow(0.6 * 0.5 + 0.2, 3), after = Math.pow(0.6 * s + 0.2, 3);
			return hooked && mouse && Math.abs(in - 4.8) < 1e-9 && Math.abs(out - 4 / 1.2) < 1e-9
					&& com.sbrat.feature.misc.Zoom.step(50, 1) == 50 && com.sbrat.feature.misc.Zoom.step(1.5, -1) == 1.5
					&& Math.abs(after / before - 1 / 8.0) < 1e-6 && com.sbrat.core.Keybinds.zoom != null
					&& com.sbrat.core.Keybinds.zoom.saveString().endsWith("v");
		});
		check("teleport preview", () -> {
			var tuned = new net.minecraft.nbt.CompoundTag();
			tuned.putInt("tuned_transmission", 3);
			var none = new net.minecraft.nbt.CompoundTag();
			boolean dist = com.sbrat.feature.item.TeleportPreview.distance("ASPECT_OF_THE_END", none, java.util.List.of()) == 8
					&& com.sbrat.feature.item.TeleportPreview.distance("ASPECT_OF_THE_VOID", tuned, java.util.List.of()) == 15
					&& com.sbrat.feature.item.TeleportPreview.distance("HYPERION", none, java.util.List.of("Ability: Wither Impact  RIGHT CLICK")) == 10
					&& com.sbrat.feature.item.TeleportPreview.distance("SOMETHING", none, java.util.List.of("Teleport 6 blocks ahead of you.")) == 6
					&& com.sbrat.feature.item.TeleportPreview.distance("DIAMOND_SWORD", none, java.util.List.of("Sharp.")) == 0;
			var start = new net.minecraft.world.phys.Vec3(0, 64, 0);
			var east = new net.minecraft.world.phys.Vec3(1, 0, 0);
			var open = com.sbrat.feature.item.TeleportPreview.landing(start, east, 12, at -> true);
			var wall = com.sbrat.feature.item.TeleportPreview.landing(start, east, 12, at -> at.x < 5.2);
			return dist && Math.abs(open.x - 12) < 1e-9 && Math.abs(wall.x - 5.0) < 1e-9 && wall.y == 64;
		});
		check("builder's wand preview", () -> {
			// a 3×3 stone floor at y 64 with one dirt block; looking at its top face
			java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> world = new java.util.HashMap<>();
			for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) world.put(new net.minecraft.core.BlockPos(x, 64, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
			world.put(new net.minecraft.core.BlockPos(2, 64, 2), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
			net.minecraft.world.level.BlockGetter level = new net.minecraft.world.level.BlockGetter() {
				@Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(net.minecraft.core.BlockPos pos) { return null; }
				@Override public net.minecraft.world.level.block.state.BlockState getBlockState(net.minecraft.core.BlockPos pos) {
					return world.getOrDefault(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				}
				@Override public net.minecraft.world.level.material.FluidState getFluidState(net.minecraft.core.BlockPos pos) { return getBlockState(pos).getFluidState(); }
				@Override public int getHeight() { return 384; }
				@Override public int getMinY() { return -64; }
			};
			var placed = com.sbrat.feature.item.PlacementPreview.wand(level, new net.minecraft.core.BlockPos(0, 64, 0), net.minecraft.core.Direction.UP);
			return placed.size() == 8 && placed.stream().allMatch(b -> b.getY() == 65) && !placed.contains(new net.minecraft.core.BlockPos(2, 65, 2));
		});
		check("dungeon floor from chat and new location icons", () ->
				"F7".equals(SkyblockState.floorFromChat("Bob entered The Catacombs, Floor VII!"))
						&& "M3".equals(SkyblockState.floorFromChat("[MVP+] Bob entered MM The Catacombs, Floor III!"))
						&& "E".equals(SkyblockState.floorFromChat("Bob entered The Catacombs, Entrance!"))
						&& "".equals(SkyblockState.floorFromChat("Bob joined the lobby!"))
						&& "".equals(SkyblockState.floorFromChat("Party > Bob: Al entered The Catacombs, Floor VII!"))
						&& SkyblockState.isLocationLine("⏣ Hub") && SkyblockState.isLocationLine("ф Wyld Woods")
						&& SkyblockState.isLocationLine("\ue007 The Catacombs (F7)")
						&& !SkyblockState.isLocationLine("Purse: 1,234") && !SkyblockState.isLocationLine("⏣"));
		check("white gift count", () -> com.sbrat.feature.winter.JerryWorkshop.giftsFound("You found a White Gift! (5/20)") == 5
				&& com.sbrat.feature.winter.JerryWorkshop.giftsFound("Purse (5/20)") == -1
				&& com.sbrat.feature.winter.JerryWorkshop.giftsFound("[MVP+] Squeakers: my first gift (1/20)") == -1
				&& com.sbrat.feature.winter.JerryWorkshop.newGiftYear(412, 413)
				&& !com.sbrat.feature.winter.JerryWorkshop.newGiftYear(413, 413)
				&& !com.sbrat.feature.winter.JerryWorkshop.newGiftYear(0, 413));
		check("profile name from chat and tab", () ->
				com.sbrat.util.Profile.fromChat("You are playing on profile: Apple (Co-op)").equals("Apple")
						&& com.sbrat.util.Profile.fromChat("You are playing on profile: Pomegranate").equals("Pomegranate")
						&& com.sbrat.util.Profile.fromChat("[MVP+] Steve: You are playing on profile: Kiwi").isEmpty()
						&& com.sbrat.util.Profile.fromTab(" Profile: Banana ♲").equals("Banana")
						&& com.sbrat.util.Profile.fromTab("Area: Hub").isEmpty());
		check("storage memory saves and loads pages", () -> {
			// Real items need a world (item data isn't bound on the title screen): check empty slots and bad entries.
			var registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
			var json = com.sbrat.feature.item.StoragePreview.encodePage(java.util.List.of(net.minecraft.world.item.ItemStack.EMPTY,
					net.minecraft.world.item.ItemStack.EMPTY), registries);
			var bad = com.google.gson.JsonParser.parseString("[null, {\"id\": \"minecraft:not_an_item\"}, \"junk\"]").getAsJsonArray();
			var back = com.sbrat.feature.item.StoragePreview.decodePage(bad, registries);
			return json.size() == 2 && json.get(0).isJsonNull() && back.size() == 3 && back.stream().allMatch(net.minecraft.world.item.ItemStack::isEmpty);
		});
		check("calendar extras", () -> {
			long now = java.time.Instant.parse("2026-12-06T10:20:00Z").toEpochMilli();
			var extras = com.sbrat.feature.calendar.CalendarMenuExtras.extras(now);
			boolean sorted = true;
			for (int i = 1; i < extras.size(); i++) sorted &= extras.get(i - 1).atRealMs() <= extras.get(i).atRealMs();
			java.util.function.Function<java.util.List<net.minecraft.network.chat.Component>, String> join =
					l -> String.join("\n", l.stream().map(net.minecraft.network.chat.Component::getString).toList());
			// Jacob's 10:15-10:35 is on at 10:20, so it comes first and runs 20 minutes.
			var jacob = extras.get(0);
			String day14 = join.apply(com.sbrat.feature.calendar.CalendarMenuExtras.dayLines(300, 0, 14, java.util.List.of("All day: Traveling Zoo")));
			String day15 = join.apply(com.sbrat.feature.calendar.CalendarMenuExtras.dayLines(300, 0, 15, java.util.List.of()));
			return extras.size() == 3 && sorted
					&& !com.sbrat.feature.calendar.CalendarMenuExtras.fullCalendar("Calendar and Events")
					&& com.sbrat.feature.calendar.CalendarMenuExtras.fullCalendar("Late Winter, Year 412")
					&& jacob.name().equals("Jacob's Farming Contest") && jacob.ongoing(now) && jacob.endRealMs() - jacob.atRealMs() == 20 * 60_000L
					&& extras.stream().anyMatch(u -> u.name().equals("Dark Auction") && u.atRealMs() == java.time.Instant.parse("2026-12-06T10:55:00Z").toEpochMilli())
					&& day14.contains("12:00 am-6:00 am: Cult of the Fallen Star")
					&& !join.apply(com.sbrat.feature.calendar.CalendarMenuExtras.dayLines(300, 0, 14, java.util.List.of("12:00 am-6:00 am: Cult of the Fallen Star"))).contains("Cult")
					&& !day15.contains("Cult")
					&& com.sbrat.feature.calendar.CalendarMenuExtras.dayLines(300, 0, 35, java.util.List.of()).isEmpty()
					&& com.sbrat.feature.calendar.CalendarMenuExtras.sbRange(com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS,
							com.sbrat.feature.calendar.SkyblockTime.EPOCH_MS + 6 * com.sbrat.feature.calendar.SkyblockTime.HOUR_MS).equals("12:00 am-6:00 am")
					&& com.sbrat.feature.calendar.CalendarEvents.range(new com.sbrat.feature.calendar.CalendarEvents.Upcoming("Dark Auction",
							java.time.Instant.parse("2026-12-06T10:55:00Z").toEpochMilli()), true, java.time.ZoneOffset.UTC).endsWith("10:55 – 11:00");
		});
		check("salvage all adds dungeon drops only", () -> {
			java.util.function.Function<String, String> keep = key -> {
				// A real drop from storage: enchanted and reforged, with its quality and floor tier.
				CompoundTag t = new CompoundTag();
				t.putString("id", "HEAVY_CHESTPLATE");
				t.putInt("baseStatBoostPercentage", 42);
				t.putInt("item_tier", 1);
				t.putString("modifier", "wise");
				CompoundTag ench = new CompoundTag();
				ench.putInt("protection", 5);
				ench.putInt("thorns", 3);
				t.put("enchantments", ench);
				String name = "Wise Heavy Chestplate";
				boolean salvageable = true, dungeon = true, locked = false;
				switch (key) {
					case "stars" -> t.putInt("upgrade_level", 2);
					case "old stars" -> t.putInt("dungeon_item_level", 1);
					case "star name" -> name = "Wise Heavy Chestplate ✪✪";
					case "bought" -> {
						t.remove("baseStatBoostPercentage");
						t.remove("item_tier");
					}
					case "recomb" -> t.putInt("rarity_upgrades", 1);
					case "potato" -> t.putInt("hot_potato_count", 10);
					case "chest loot" -> salvageable = false;
					case "not dungeon" -> dungeon = false;
					case "locked" -> locked = true;
					default -> {}
				}
				return com.sbrat.feature.dungeon.SalvageAll.keepReason("HEAVY_CHESTPLATE", salvageable, dungeon, t, name, locked);
			};
			boolean ok = keep.apply("drop").isEmpty()
					&& !keep.apply("stars").isEmpty() && !keep.apply("old stars").isEmpty() && !keep.apply("star name").isEmpty()
					&& !keep.apply("bought").isEmpty() && !keep.apply("recomb").isEmpty() && !keep.apply("potato").isEmpty()
					&& !keep.apply("chest loot").isEmpty() && !keep.apply("not dungeon").isEmpty() && !keep.apply("locked").isEmpty()
					&& !com.sbrat.feature.dungeon.SalvageAll.keepReason("", true, true, new CompoundTag(), "Glass", false).isEmpty();
			// The flags come from Hypixel's item list; only check them once it's loaded.
			var soldier = com.sbrat.data.ItemRepo.get("ZOMBIE_SOLDIER_BOOTS");
			var livid = com.sbrat.data.ItemRepo.get("LIVID_DAGGER");
			var arachne = com.sbrat.data.ItemRepo.get("ARACHNE_HELMET");
			boolean flags = com.sbrat.data.ItemRepo.count() == 0 || (soldier != null && soldier.salvageable() && soldier.dungeonItem()
					&& (livid == null || !livid.salvageable()) && (arachne == null || !arachne.dungeonItem()));
			return ok && flags;
		});
		check("item names without colour placeholders", () ->
				com.sbrat.data.ItemRepo.cleanName("%%red%%Volcanic Rock").equals("Volcanic Rock")
						&& com.sbrat.data.ItemRepo.cleanName("%%green%%Axe Preview %%gray%%(Right-Click)").equals("Axe Preview (Right-Click)")
						&& com.sbrat.data.ItemRepo.cleanName("§6Hyperion").equals("Hyperion")
						&& com.sbrat.data.ItemRepo.allNames().stream().noneMatch(n -> n.contains("%%"))
						&& com.sbrat.data.FireSales.readableName("PET_SKIN_TEST_NOT_REAL").equals("Test Not Real Pet Skin"));
		check("settings file survives a crash mid-save", () -> {
			try {
				java.nio.file.Path dir = Files.createTempDirectory("sbrat-config-test");
				java.nio.file.Path file = dir.resolve("sbrat.json"), backup = dir.resolve("sbrat.json.bak");
				SkyToolsConfig c = SkyToolsConfig.defaults();
				c.items.museumMissing.add("TEST_ITEM");
				SkyToolsConfig.writeAtomically(file, SkyToolsConfig.toJson(c));
				boolean noTmp = !Files.exists(dir.resolve("sbrat.json.tmp"));
				SkyToolsConfig first = SkyToolsConfig.loadFrom(file, backup); // reads fine and makes the backup
				boolean good = first != null && first.items.museumMissing.contains("TEST_ITEM") && Files.exists(backup);
				Files.writeString(file, "{\"items\": {\"museumMiss"); // what a crash mid-write used to leave
				SkyToolsConfig restored = SkyToolsConfig.loadFrom(file, backup);
				boolean recovered = restored != null && restored.items.museumMissing.contains("TEST_ITEM");
				boolean keptBroken;
				try (var ds = Files.newDirectoryStream(dir, "sbrat.json.broken-*")) {
					keptBroken = ds.iterator().hasNext();
				}
				Files.writeString(file, "");
				SkyToolsConfig fromEmpty = SkyToolsConfig.loadFrom(file, backup);
				boolean emptyRecovered = fromEmpty != null && fromEmpty.items.museumMissing.contains("TEST_ITEM");
				try (var ds = Files.newDirectoryStream(dir)) {
					for (var p : ds) Files.deleteIfExists(p);
				}
				Files.deleteIfExists(dir);
				return noTmp && good && recovered && keptBroken && emptyRecovered;
			} catch (java.io.IOException e) {
				return false;
			}
		});
		check("/w warps, /w with a message whispers", () -> "warp hub".equals(com.sbrat.feature.misc.CommandAliases.warpShortcut("w hub"))
				&& "warp".equals(com.sbrat.feature.misc.CommandAliases.warpShortcut("w"))
				&& "warp dungeon_hub".equals(com.sbrat.feature.misc.CommandAliases.warpShortcut("W  dungeon_hub "))
				&& com.sbrat.feature.misc.CommandAliases.warpShortcut("w Steve hi there") == null
				&& com.sbrat.feature.misc.CommandAliases.warpShortcut("w Steve hi") == null
				&& com.sbrat.feature.misc.CommandAliases.warpShortcut("warp hub") == null
				&& com.sbrat.feature.misc.CommandAliases.warpShortcut("wiki hub") == null);
		check("glacial cave stays on along its edges", () -> {
			var cells = new java.util.HashSet<Long>();
			cells.add(com.sbrat.feature.winter.JerryWorkshop.caveCell(new BlockPos(100, 60, -40)));
			return com.sbrat.feature.winter.JerryWorkshop.nearCave(cells, new BlockPos(100, 60, -40))
					&& com.sbrat.feature.winter.JerryWorkshop.nearCave(cells, new BlockPos(109, 55, -33))
					&& !com.sbrat.feature.winter.JerryWorkshop.nearCave(cells, new BlockPos(100, 90, -40))
					&& !com.sbrat.feature.winter.JerryWorkshop.nearCave(cells, new BlockPos(130, 60, -40))
					&& !com.sbrat.feature.winter.JerryWorkshop.nearCave(java.util.Set.of(), new BlockPos(100, 60, -40));
		});
		check("only clicking the gift itself hides it", () -> {
			var shown = java.util.List.of(new BlockPos(10, 70, 10));
			return new BlockPos(10, 70, 10).equals(com.sbrat.feature.winter.JerryWorkshop.clickedGift(shown, new BlockPos(10, 70, 10)))
					&& new BlockPos(10, 70, 10).equals(com.sbrat.feature.winter.JerryWorkshop.clickedGift(shown, new BlockPos(10, 69, 10)))
					&& com.sbrat.feature.winter.JerryWorkshop.clickedGift(shown, new BlockPos(11, 69, 10)) == null
					&& com.sbrat.feature.winter.JerryWorkshop.clickedGift(shown, new BlockPos(12, 70, 10)) == null;
		});
		check("placed gifts aren't hidden White Gifts", () -> {
			// Real spots: hidden gifts far apart, plus a pile of gifts players placed at a gifting spot.
			java.util.List<BlockPos> seen = java.util.List.of(new BlockPos(-34, 76, 81), new BlockPos(-59, 82, 10),
					new BlockPos(-58, 85, 9), new BlockPos(-58, 83, 10), new BlockPos(-60, 82, 9), new BlockPos(9, 77, 9),
					new BlockPos(39, 78, 77), new BlockPos(43, 78, 77));
			var lone = com.sbrat.feature.winter.JerryWorkshop.alone(seen, com.sbrat.feature.winter.JerryWorkshop.PILE_GAP);
			// A gift has to stay put a few seconds before it's shown (opening animations don't).
			var first = new java.util.HashMap<BlockPos, Long>();
			first.put(new BlockPos(1, 2, 3), 0L);
			first.put(new BlockPos(4, 5, 6), 9_000L);
			var steady = com.sbrat.feature.winter.JerryWorkshop.settled(first, 10_000L, com.sbrat.feature.winter.JerryWorkshop.SETTLE_MS);
			return lone.equals(java.util.List.of(new BlockPos(-34, 76, 81), new BlockPos(9, 77, 9), new BlockPos(39, 78, 77), new BlockPos(43, 78, 77)))
					&& steady.equals(java.util.List.of(new BlockPos(1, 2, 3)))
					&& com.sbrat.feature.winter.JerryWorkshop.isPlacedGiftTag("From: [MVP+] Steve")
					&& com.sbrat.feature.winter.JerryWorkshop.isPlacedGiftTag(" To: Alex")
					&& !com.sbrat.feature.winter.JerryWorkshop.isPlacedGiftTag("White Gift");
		});
		check("item lock menus", () -> {
			return com.sbrat.feature.item.ItemLock.dangerousTitle("Salvage Items")
					&& com.sbrat.feature.item.ItemLock.dangerousTitle("Create BIN Auction")
					&& com.sbrat.feature.item.ItemLock.dangerousTitle("Trades")
					&& com.sbrat.feature.item.ItemLock.dangerousTitle("Bazaar ➜ Farming")
					&& !com.sbrat.feature.item.ItemLock.dangerousTitle("Wardrobe (1/2)")
					&& !com.sbrat.feature.item.ItemLock.dangerousTitle("Large Chest")
					&& com.sbrat.feature.item.ItemLock.key(net.minecraft.world.item.ItemStack.EMPTY).isEmpty();
		});
		check("recurring calendar events", () -> {
			long now = java.time.Instant.parse("2026-12-05T10:20:00Z").toEpochMilli();
			long da = com.sbrat.feature.calendar.CalendarEvents.nextAtMinute(now, 55);
			long jacob = com.sbrat.feature.calendar.CalendarEvents.nextAtMinute(now, 15);
			long cult = com.sbrat.feature.calendar.CalendarEvents.nextStarCult(now);
			int cultDay = com.sbrat.feature.calendar.SkyblockTime.at(cult + 1000).day();
			return da == java.time.Instant.parse("2026-12-05T10:55:00Z").toEpochMilli()
					&& jacob == java.time.Instant.parse("2026-12-05T11:15:00Z").toEpochMilli()
					&& cult > now && cult - now <= 10 * com.sbrat.feature.calendar.SkyblockTime.DAY_MS
					&& cultDay % 7 == 0;
		});
		check("value list shows amounts above 1", () -> com.sbrat.feature.item.ChestValue.line("Enchanted Diamond", 5, 1200).startsWith("§7Enchanted Diamond §8x5 §6")
				&& com.sbrat.feature.item.ChestValue.line("Hyperion", 1, 1e9).equals("§7Hyperion §6" + com.sbrat.util.Numbers.coins(1e9))
				&& com.sbrat.feature.item.ChestValue.line("Wheat", 12345, 50000).contains("§8x12,345 "));
		check("minion value counts only its storage", () -> com.sbrat.feature.item.ChestValue.minionStorage(21)
				&& com.sbrat.feature.item.ChestValue.minionStorage(43) && !com.sbrat.feature.item.ChestValue.minionStorage(19)
				&& !com.sbrat.feature.item.ChestValue.minionStorage(4) && !com.sbrat.feature.item.ChestValue.minionStorage(48));
		check("minion profit reads menus and speeds", () -> {
			var m = com.sbrat.feature.misc.Minions.fromTitle("Snow Minion XI");
			var cobble = com.sbrat.feature.misc.Minions.byKey("COBBLESTONE");
			return m != null && m.key().equals("SNOW") && com.sbrat.feature.misc.Minions.tierFromTitle("Snow Minion XI") == 11
					&& com.sbrat.feature.misc.Minions.fromTitle("Snow Minion") == null
					&& com.sbrat.feature.misc.Minions.fromTitle("Cobblestone Minion XII").maxTier() == 12
					// tier I: an action every 14s, a harvest every 28s
					&& Math.abs(com.sbrat.feature.misc.Minions.harvestsPerHour(cobble, 1, 0) - 3600.0 / 28) < 1e-9
					&& Math.abs(com.sbrat.feature.misc.Minions.harvestsPerHour(cobble, 1, 25) - 3600.0 / 28 * 1.25) < 1e-9;
		});
		check("/bz suggestions use item names", () -> {
			var dispatcher = new com.mojang.brigadier.CommandDispatcher<Object>();
			var target = dispatcher.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("bazaar"));
			var bz = dispatcher.register(com.mojang.brigadier.builder.LiteralArgumentBuilder.<Object>literal("bz").redirect(target));
			boolean before = bz.getRedirect() != null;
			com.sbrat.feature.misc.MarketCommands.clearRedirect(bz);
			return before && bz.getRedirect() == null;
		});
		check("Loadouts is a default button", () -> com.sbrat.feature.item.QuickNav.DEFAULTS.stream().anyMatch(t -> t.startsWith("Loadouts |"))
				&& com.sbrat.feature.item.QuickNav.DEFAULTS.stream().noneMatch(t -> t.startsWith("Wardrobe |")));
		check("century cakes", () -> {
			var m = com.sbrat.feature.misc.CenturyCakes.EATEN.matcher("Yum! You gain +3❈ Defense for 48 hours!");
			var big = com.sbrat.feature.misc.CenturyCakes.EATEN.matcher("Big Yum! You refresh +5 ✎ Intelligence for 48 hours!");
			var icon = com.sbrat.feature.misc.CenturyCakes.EATEN.matcher("YUM! You gain +5 [] Farming Fortune for 48 hours!");
			return m.find() && com.sbrat.feature.misc.CenturyCakes.statKey(m.group(2)).equals("defense") && m.group(3).equals("48")
					&& big.find() && com.sbrat.feature.misc.CenturyCakes.statKey(big.group(2)).equals("intelligence")
					&& icon.find() && com.sbrat.feature.misc.CenturyCakes.statKey(icon.group(2)).equals("farming fortune")
					&& "Defense".equals(com.sbrat.feature.misc.CenturyCakes.statForName("Pet Rock Century Cake"))
					&& "Magic Find".equals(com.sbrat.feature.misc.CenturyCakes.statForName("Century Cake of the Next Dungeon Floor"))
					&& "Rift Time".equals(com.sbrat.feature.misc.CenturyCakes.statForName("ekaC yrutneC tfiR"))
					&& "Tracking".equals(com.sbrat.feature.misc.CenturyCakes.statForName("Hephaestus' Century Cake"))
					&& com.sbrat.feature.misc.CenturyCakes.statForName("Potato Talisman") == null
					&& com.sbrat.feature.misc.CenturyCakes.timeLeft(31 * 3_600_000L + 5).equals("31h")
					&& com.sbrat.feature.misc.CenturyCakes.timeLeft(42 * 60_000L).equals("42m");
		});
		check("century cake boxed as its 1x2 block column", () -> {
			// Real heads from a cake row: a big stand's head and a small stand's head in the same block,
			// for two neighbouring cakes (the side stand holding the head in its hand isn't a part).
			java.util.List<com.sbrat.feature.misc.CenturyCakes.Part> parts = java.util.List.of(
					new com.sbrat.feature.misc.CenturyCakes.Part("pet", new net.minecraft.world.phys.Vec3(-0.56, 98.57 + 1.75, 3.44)),
					new com.sbrat.feature.misc.CenturyCakes.Part("pet", new net.minecraft.world.phys.Vec3(-0.56, 99.87 + 0.875, 3.44)),
					new com.sbrat.feature.misc.CenturyCakes.Part("old", new net.minecraft.world.phys.Vec3(0.44, 98.57 + 1.75, 3.47)),
					new com.sbrat.feature.misc.CenturyCakes.Part("old", new net.minecraft.world.phys.Vec3(0.44, 99.87 + 0.875, 3.47)));
			var cols = com.sbrat.feature.misc.CenturyCakes.columns(parts);
			return cols.size() == 2
					&& cols.get(0).box().equals(new net.minecraft.world.phys.AABB(-1, 100, 3, 0, 102, 4))
					&& cols.get(1).box().equals(new net.minecraft.world.phys.AABB(0, 100, 3, 1, 102, 4));
		});
	}
}
