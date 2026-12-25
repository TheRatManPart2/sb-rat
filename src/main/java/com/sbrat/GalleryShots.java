package com.sbrat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.item.StoragePreview;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.feature.pv.Leveling;
import com.sbrat.feature.pv.ProfileApi;
import com.sbrat.feature.pv.ProfileData;
import com.sbrat.feature.pv.ProfileViewerScreen;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Temporary: opens SB-Rat's real screens with sample data and takes gallery screenshots. */
final class GalleryShots {
	private record Scene(String name, int ticks, Runnable open) {}

	private static final List<Scene> scenes = new ArrayList<>();
	private static int index = -1, wait = 100;
	private static boolean opened;
	private static long started;

	static void tick(Minecraft mc) {
		if (wait-- > 0) return;
		if (index < 0) {
			if (started == 0) {
				started = System.currentTimeMillis();
				Prices.refreshAll();
				ItemRepo.refresh();
				Leveling.load();
			}
			boolean ready = Prices.bazaarCount() > 0 && Prices.binCount() > 0 && ItemRepo.count() > 0 && Leveling.ready() && mc.level != null && mc.player != null;
			if (!ready && System.currentTimeMillis() - started < 240_000) {
				wait = 20;
				return;
			}
			SkyTools.LOGGER.info("GALLERY data ready={}", ready);
			SkyblockState.overrideForSelfTest("Hub");
			build(mc);
			index = 0;
			return;
		}
		if (index >= scenes.size()) {
			mc.stop();
			return;
		}
		Scene s = scenes.get(index);
		if (!opened) {
			try {
				s.open.run();
			} catch (Throwable t) {
				SkyTools.LOGGER.error("GALLERY {} failed", s.name, t);
			}
			opened = true;
			wait = s.ticks;
			return;
		}
		// Take it, then wait for the file to be saved and give it the scene's name.
		java.io.File dir = new java.io.File(mc.gameDirectory, "screenshots");
		java.io.File[] files = dir.listFiles((d, n) -> n.endsWith(".png") && Character.isDigit(n.charAt(0)));
		if (files != null && files.length > 0) {
			if (files[0].length() == 0 || files[0].length() != lastSize) {
				lastSize = files[0].length();
				wait = 5;
				return;
			}
			boolean ok = files[0].renameTo(new java.io.File(dir, "g-" + s.name + ".png"));
			SkyTools.LOGGER.info("GALLERY saved {} {}", s.name, ok);
			lastSize = -1;
			tries = 0;
			opened = false;
			index++;
			return;
		}
		if (tries++ % 20 == 0) net.minecraft.client.Screenshot.grab(mc, true);
		if (tries > 100) {
			SkyTools.LOGGER.error("GALLERY no file for {}", s.name);
			tries = 0;
			opened = false;
			index++;
		}
		wait = 5;
	}

	private static long lastSize = -1;
	private static int tries;

	private static void add(String name, int ticks, Runnable open) {
		scenes.add(new Scene(name, ticks, open));
	}

	private static void build(Minecraft mc) {
		SkyToolsConfig.get().hud.events = false;
		add("hud", 330, () -> mc.setScreenAndShow(new Flat(widgets("quest_helper", "commissions", "powder", "cooldowns",
				"crystal_hollows_map", "scoreboard", "calendar"), ItemStack.EMPTY, 4)));
		for (int i = 0; i < 12; i++) {
			int c = i;
			if (Boolean.getBoolean("sbrat.few") && i != 1 && i != 2 && i != 11) continue;
			add("settings-" + i, 20, () -> {
				var s = new com.sbrat.config.ui.SettingsScreen(null);
				mc.setScreenAndShow(s);
				s.showCategory(c);
			});
		}
		add("settings-sec", 20, () -> {
			if (mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s) s.showSection(2, 1);
		});
		add("settings-search", 20, () -> {
			if (mc.gui.screen() instanceof com.sbrat.config.ui.SettingsScreen s) s.searchFor("color");
		});
		for (String theme : List.of("Violet", "Frost", "Mono")) {
			add("theme-" + theme, 20, () -> {
				SkyToolsConfig.get().look.theme = theme;
				com.sbrat.core.Theme.apply(theme);
				var s = new com.sbrat.config.ui.SettingsScreen(null);
				mc.setScreenAndShow(s);
				s.showCategory(2);
			});
		}
		add("craft-empty", 40, () -> {
			SkyToolsConfig.get().look.theme = "Original";
			com.sbrat.core.Theme.apply("Original");
			mc.setScreenAndShow(new com.sbrat.feature.item.RecipeBrowserScreen(null, ""));
		});
		for (String[] q : new String[][]{{"aspect", "ASPECT_OF_THE_DRAGON"}, {"minion", "COBBLESTONE_GENERATOR_5"}})
			add("craft-" + q[0], 120, () -> mc.setScreenAndShow(new com.sbrat.feature.item.RecipeBrowserScreen(null, q[0], q[1])));
		add("party", 20, () -> {
			String me = mc.player.getGameProfile().name();
			com.sbrat.feature.party.Party.read(Component.literal("Party Members (5)"), "Party Members (5)");
			for (String l : List.of("§eParty Leader: §6[MVP§2++§6] " + me + " §a●", "§eParty Moderators: §b[MVP§c+§b] Squeakers §a●",
					"§eParty Members: §a[VIP] TunnelRat §a● §b[MVP] GoudaMage §a● §7LilWhiskers §c●")) {
				var c = Component.empty();
				String[] parts = l.split("(?=§.)");
				for (String p : parts) c.append(Component.literal(p.substring(2)).withStyle(net.minecraft.ChatFormatting.getByCode(p.charAt(1))));
				com.sbrat.feature.party.Party.read(c, c.getString());
			}
			SkyToolsConfig.get().dungeons.dupeClassWarning = false;
			mc.setScreenAndShow(new com.sbrat.feature.party.PartyPanelScreen(null));
		});
		add("waypoints", 20, () -> {
			for (String l : List.of("Party > [MVP+] Squeakers: x: -21, y: 71, z: 88 Inquisitor here!",
					"[287] TunnelRat: x: 412, y: 64, z: -530 titanium", "Guild > GoudaMage: x: -190, y: 100, z: 45 fairy grotto"))
				com.sbrat.core.ChatWaypoints.onChat(l);
			mc.setScreenAndShow(new com.sbrat.core.WaypointsScreen(null));
		});
		add("waypoints-saved", 20, () -> {
			com.sbrat.core.Waypoints.add("Fairy grotto", new net.minecraft.core.BlockPos(-190, 100, 45), 0xFF77E0);
			com.sbrat.core.Waypoints.add("Titanium", new net.minecraft.core.BlockPos(412, 64, -530), 0x55FFFF);
			if (mc.gui.screen() instanceof com.sbrat.core.WaypointsScreen s) s.showTab(1);
		});
		add("quicknav", 20, () -> mc.setScreenAndShow(new com.sbrat.feature.item.QuickNavEditScreen(null, 1)));
		add("addons", 20, () -> mc.setScreenAndShow(new com.sbrat.feature.misc.AddonsScreen(null)));
		add("listedit", 20, () -> {
			for (var c : com.sbrat.config.ui.SettingsRegistry.categories()) for (var sec : c.sections()) for (var st : sec.settings())
				if (st instanceof com.sbrat.config.ui.Setting.StringList l) {
					mc.setScreenAndShow(new com.sbrat.config.ui.ListEditScreen(null, l));
					return;
				}
		});
		add("storage", 80, () -> {
			String[][] pages = {
					{"HYPERION", "TERMINATOR", "ASPECT_OF_THE_VOID", "WITHER_GOGGLES", "STORM_CHESTPLATE", "STORM_LEGGINGS", "STORM_BOOTS", "ENDER_PEARL", "BOOSTER_COOKIE", "ICE_SPRAY_WAND", "GYROKINETIC_WAND", "SPIRIT_LEAP", "SUPERBOOM_TNT"},
					{"ENCHANTED_DIAMOND_BLOCK", "ENCHANTED_GOLD_BLOCK", "ENCHANTED_LAPIS_LAZULI_BLOCK", "REFINED_MITHRIL", "REFINED_TITANIUM", "MITHRIL_ORE", "TITANIUM_ORE", "GEMSTONE_MIXTURE", "FINE_RUBY_GEM", "FLAWLESS_JADE_GEM", "PERFECT_AMBER_GEM", "DIVAN_DRILL"},
					{"ENCHANTED_HAY_BLOCK", "ENCHANTED_GOLDEN_CARROT", "MUTANT_NETHER_STALK", "ENCHANTED_SUGAR_CANE", "POLISHED_PUMPKIN", "ENCHANTED_MELON_BLOCK", "ENCHANTED_COOKIE", "COMPOST", "ENCHANTED_CACTUS"},
					{"RECOMBOBULATOR_3000", "HOT_POTATO_BOOK", "FUMING_POTATO_BOOK", "WITHER_SHIELD_SCROLL", "SHADOW_WARP_SCROLL", "IMPLOSION_SCROLL", "NECRON_HANDLE", "WITHER_BLOOD", "JUDGEMENT_CORE", "SUMMONING_EYE"},
					{"ROD_OF_THE_SEA", "MAGMA_ROD", "WHALE_BAIT", "SHARK_FIN", "ENCHANTED_SPONGE", "ENCHANTED_PRISMARINE_CRYSTALS", "ENCHANTED_INK_SACK"},
					{"REVENANT_VISCERA", "TARANTULA_SILK", "GOLDEN_TOOTH", "NULL_OVOID", "SCYTHE_BLADE", "OVERFLUX_CAPACITOR", "WARDEN_HEART"}};
			String[] keys = {StoragePreview.keyForScreen("Ender Chest (1/9)"), StoragePreview.keyForScreen("Ender Chest (2/9)"),
					StoragePreview.keyForItem("Backpack Slot 1"), StoragePreview.keyForItem("Backpack Slot 2"),
					StoragePreview.keyForItem("Backpack Slot 3"), StoragePreview.keyForItem("Backpack Slot 4")};
			for (int p = 0; p < pages.length; p++) {
				List<ItemStack> items = new ArrayList<>();
				List<String> want = new ArrayList<>(List.of(pages[p]));
				want.addAll(com.sbrat.feature.item.RecipeBrowserScreen.search(ItemRepo.all(),
						List.of("sword", "enchanted ", "helmet", "talisman", "rod", "enchanted ").get(p)).stream().skip(p == 5 ? 60 : 0).toList());
				want.removeIf(id -> ItemRepo.get(id) == null || LegacyItems.icon(id).is(net.minecraft.world.item.Items.PAPER));
				want = want.stream().distinct().limit(new int[]{22, 31, 17, 25, 12, 27}[p]).toList();
				pages[p] = want.toArray(new String[0]);
				for (int i = 0; i < 45; i++) {
					ItemStack st = ItemStack.EMPTY;
					if (i < pages[p].length && ItemRepo.get(pages[p][i]) != null) {
						st = LegacyItems.icon(pages[p][i]);
						if (p > 0 && st.getMaxStackSize() > 1 && i % 3 != 1) st.setCount(Math.max(1, 64 - i * 7 % 61));
					}
					items.add(st);
				}
				StoragePreview.rememberForTest(keys[p], items);
			}
			mc.setScreenAndShow(new com.sbrat.feature.item.StorageOverlayScreen(null));
		});
		add("pv-overview", 80, () -> openProfile(mc));
		for (int t = 1; t <= 10; t++) {
			int tab = t;
			add("pv-tab" + t, 20, () -> {
				if (mc.gui.screen() instanceof ProfileViewerScreen pv) pv.showTab(tab);
			});
		}
		add("tooltip-hyperion", 40, () -> mc.setScreenAndShow(new Flat(List.of(), hyperion())));
		add("tooltip-diamond", 40, () -> {
			ItemStack st = LegacyItems.icon("ENCHANTED_DIAMOND_BLOCK");
			st.setCount(64);
			mc.setScreenAndShow(new Flat(List.of(), st));
		});
		add("hud-dungeon", 20, () -> hud(mc, "Catacombs", "dungeon_score", "f7_roles", "cooldowns", "scoreboard"));
		add("hud-editor", 20, () -> {
			SkyToolsConfig.get().hud.events = true;
			mc.setScreenAndShow(new com.sbrat.core.HudEditorScreen(null));
		});
		for (int i = 1; i <= 9; i++) add("hud-editor-" + i, 20, () -> press(mc, "▶"));
		add("hud-editor-spread", 20, () -> press(mc, "Spread out"));
		add("customise", 20, () -> mc.setScreenAndShow(new com.sbrat.feature.item.ItemCustomiseScreen(null)));
		add("hud-mining", 20, () -> hud(mc, "Hub", "commissions", "powder", "treasure_chests", "crystal_hollows_map"));
		add("hud-farming", 20, () -> hud(mc, "Hub", "farming", "garden_visitors", "jacob_contests"));
		add("hud-slayer", 20, () -> hud(mc, "Hub", "slayer", "fishing_tracker", "trophy_fish", "diana", "profit"));
		add("hud-crimson", 20, () -> hud(mc, "Hub", "kuudra", "faction_rep", "faction_quests", "crimson_minibosses"));
		add("hud-general", 20, () -> hud(mc, "Hub", "pet", "skill_tracker", "calendar", "mayor", "reminders", "stat_bars", "quest_helper"));
	}

	private static void press(Minecraft mc, String label) {
		if (mc.gui.screen() instanceof com.sbrat.core.HudEditorScreen s) for (var c : List.copyOf(s.children()))
			if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().equals(label))
				s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(b.getX() + 5, b.getY() + 5, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
	}

	private static List<HudWidget> widgets(String... ids) {
		List<HudWidget> list = new ArrayList<>();
		for (String id : ids) for (HudWidget w : HudManager.widgets()) if (w.id.equals(id)) list.add(w);
		return list;
	}

	private static void hud(Minecraft mc, String area, String... ids) {
		mc.setScreenAndShow(new Flat(widgets(ids), ItemStack.EMPTY));
	}

	/** Real HUD boxes (their HUD-editor example lines) or a real item tooltip, on a plain background. */
	private static final class Flat extends Screen {
		private final List<HudWidget> widgets;
		private final ItemStack stack;

		/** Over the world: this many boxes down the left edge, the rest down the right. -1 = plain background. */
		private final int left;

		Flat(List<HudWidget> widgets, ItemStack stack) {
			this(widgets, stack, -1);
		}

		Flat(List<HudWidget> widgets, ItemStack stack, int left) {
			super(Component.literal("Gallery"));
			this.widgets = widgets;
			this.stack = stack;
			this.left = left;
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
			if (left < 0) g.fill(0, 0, width, height, 0xFF171925);
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
			super.extractRenderState(g, mx, my, delta);
			if (left >= 0) {
				int ly = 6, ry = 6;
				for (int i = 0; i < widgets.size(); i++) {
					HudWidget w = widgets.get(i);
					List<Component> lines = w.exampleLines();
					int ww = w.width(com.sbrat.core.Ui.FONT, lines), hh = w.height(com.sbrat.core.Ui.FONT, lines);
					g.pose().pushMatrix();
					g.pose().translate(i < left ? 6 : width - ww - 6, i < left ? ly : ry);
					w.draw(g, com.sbrat.core.Ui.FONT, 0, 0, lines);
					g.pose().popMatrix();
					if (i < left) ly += hh + 6;
					else ry += hh + 6;
				}
				return;
			}
			int x = 20, y = 20, colW = 0;
			for (HudWidget w : widgets) {
				List<Component> lines = w.exampleLines();
				int ww = w.width(com.sbrat.core.Ui.FONT, lines), hh = w.height(com.sbrat.core.Ui.FONT, lines);
				if (y + hh > height - 10) {
					x += colW + 20;
					y = 20;
					colW = 0;
				}
				g.pose().pushMatrix();
				g.pose().translate(x, y);
				w.draw(g, com.sbrat.core.Ui.FONT, 0, 0, lines);
				g.pose().popMatrix();
				y += hh + 20;
				colW = Math.max(colW, ww);
			}
			if (!stack.isEmpty()) g.setTooltipForNextFrame(font, stack, 60, 40);
		}
	}

	private static ItemStack hyperion() {
		CompoundTag extra = new CompoundTag();
		extra.putString("id", "HYPERION");
		extra.putInt("rarity_upgrades", 1);
		extra.putInt("hot_potato_count", 15);
		extra.putInt("upgrade_level", 5);
		extra.putString("modifier", "heroic");
		CompoundTag ench = new CompoundTag();
		ench.putInt("ultimate_wise", 5);
		ench.putInt("sharpness", 7);
		ench.putInt("smite", 7);
		ench.putInt("looting", 5);
		extra.put("enchantments", ench);
		ListTag scrolls = new ListTag();
		for (String s : List.of("WITHER_SHIELD_SCROLL", "SHADOW_WARP_SCROLL", "IMPLOSION_SCROLL")) scrolls.add(StringTag.valueOf(s));
		extra.put("ability_scroll", scrolls);
		ListTag lore = new ListTag();
		for (String s : List.of("§d§l§d§lUltimate Wise V§9, §9Looting V", "§9Sharpness VII§9, §9Smite VII", "",
				"§6Ability: Wither Impact  §e§lRIGHT CLICK", "§d§l§ka§r §d§lMYTHIC DUNGEON SWORD §ka")) lore.add(StringTag.valueOf(s));
		CompoundTag display = new CompoundTag();
		display.putString("Name", "§dHeroic Hyperion §6✪✪✪✪✪");
		display.put("Lore", lore);
		CompoundTag tag = new CompoundTag();
		tag.put("ExtraAttributes", extra);
		tag.put("display", display);
		CompoundTag legacy = new CompoundTag();
		legacy.putString("id", "minecraft:stone");
		legacy.put("tag", tag);
		return LegacyItems.toStack(legacy);
	}

	private static void openProfile(Minecraft mc) {
		String uuid = "0123456789abcdef0123456789abcdef";
		String json = """
				{"success":true,"profiles":[{"profile_id":"p1","cute_name":"Apple","selected":true,
				 "banking":{"balance":184500000},
				 "members":{"UUID":{
				   "player_data":{"experience":{"SKILL_FARMING":72172425,"SKILL_MINING":88172425,"SKILL_COMBAT":101672425,"SKILL_FORAGING":9872425,"SKILL_FISHING":12172425,"SKILL_ENCHANTING":111672425,"SKILL_ALCHEMY":55172425,"SKILL_TAMING":47172425,"SKILL_CARPENTRY":31172425,"SKILL_HUNTING":6172425}},
				   "currencies":{"coin_purse":12345678.9},
				   "leveling":{"experience":28750},"fairy_soul":{"total_collected":228},
				   "profile":{"first_join":1600000000000},
				   "dungeons":{"dungeon_types":{"catacombs":{"experience":189809640,"tier_completions":{"0":3,"1":21,"2":18,"3":25,"4":14,"5":92,"6":47,"7":312}},
				     "master_catacombs":{"tier_completions":{"1":12,"2":8,"3":15,"4":6,"5":31,"6":19,"7":44}}},
				     "player_classes":{"mage":{"experience":59809640},"archer":{"experience":31809640},"berserk":{"experience":22809640},"healer":{"experience":9809640},"tank":{"experience":7809640}},
				     "selected_dungeon_class":"mage","secrets":18452},
				   "slayer":{"slayer_bosses":{"zombie":{"xp":1000000,"boss_kills_tier_3":240,"boss_kills_tier_4":410},"spider":{"xp":412000,"boss_kills_tier_3":180},"wolf":{"xp":386000,"boss_kills_tier_3":205},"enderman":{"xp":640000,"boss_kills_tier_3":301},"blaze":{"xp":152000,"boss_kills_tier_3":77},"vampire":{"xp":1500,"boss_kills_tier_4":12}}},
				   "accessory_bag_storage":{"highest_magical_power":1234,"selected_power":"silky"},
				   "inventory":{"inv_contents":{"type":0,"data":""}}}}}]}
				""".replace("UUID", uuid);
		var profiles = ProfileData.parseAll(com.google.gson.JsonParser.parseString(json).getAsJsonObject(), uuid);
		mc.setScreenAndShow(ProfileViewerScreen.preloaded(new ProfileApi.Result("Notch", uuid, profiles)));
	}
}
