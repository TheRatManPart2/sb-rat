package com.sbrat.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * A movable box of text on the HUD. Most widgets only implement {@link #lines()}, which {@link HudLines} lays out;
 * widgets with custom drawing (bars) override {@link #width}, {@link #height} and {@link #draw}.
 */
public abstract class HudWidget {
	public final String id;
	public final String title;
	public final int defaultX;
	public final int defaultY;

	protected HudWidget(String id, String title, int defaultX, int defaultY) {
		this.id = id;
		this.title = title;
		this.defaultX = defaultX;
		this.defaultY = defaultY;
	}

	public abstract boolean enabled();

	/** Turns this box on or off in the settings (used by the HUD editor's Delete + click). */
	public void setEnabled(boolean on) {
		var c = com.sbrat.config.SkyToolsConfig.get();
		switch (id) {
			case "pet" -> c.hud.pet = on;
			case "mayor" -> c.hud.mayor = on;
			case "clock" -> c.hud.clock = on;
			case "yaw_pitch" -> c.hud.yawPitch = on;
			case "custom_text" -> c.hud.customText = on;
			case "tab_widgets" -> c.hud.tabWidgets = on;
			case "scoreboard" -> c.hud.scoreboard = on;
			case "commissions" -> c.hud.commissions = on;
			case "cooldowns" -> c.hud.cooldowns = on;
			case "stat_bars" -> c.hud.statBars = on;
			case "skill_tracker" -> c.hud.skillTracker = on;
			case "fishing" -> c.hud.fishingTimer = on;
			case "calendar" -> c.hud.events = on;
			case "reminders" -> c.hud.reminders = on;
			case "dungeon_map" -> c.dungeons.dungeonMap = on;
			case "crystal_hollows_map" -> c.mining.crystalHollowsMap = on;
			case "treasure_chests" -> c.mining.treasureChestHud = on;
			case "slayer" -> c.slayer.hud = on;
			case "trophy_fish" -> c.fishing.trophyHud = on;
			case "fishing_tracker" -> c.fishing.trackerHud = on;
			case "farming" -> c.farming.hud = on;
			case "foraging" -> c.foraging.hud = on;
			case "hunting" -> c.hunting.hud = on;
			case "powder" -> c.mining.powderTracker = on;
			case "diana" -> c.misc.dianaTracker = on;
			case "profit" -> c.misc.profitTracker = on;
			case "dungeon_score" -> c.dungeons.scoreHud = on;
			case "crimson_minibosses" -> c.crimson.minibossTimers = on;
			case "faction_quests" -> c.crimson.factionQuests = on;
			case "faction_rep" -> c.crimson.factionRep = on;
			case "kuudra" -> c.crimson.kuudraHud = on;
			case "quest_helper" -> c.misc.questHelper = on;
			case "dance_room" -> c.rift.danceRoom = on;
			case "fruit_digging" -> c.misc.fruitDigging = on;
			case "f7_roles" -> c.dungeons.roleHelper = on;
			case "dungeon_timers" -> c.dungeons.runTimers = on;
			case "fire_freeze" -> c.dungeons.fireFreezeTimer = on;
			default -> { }
		}
	}

	/** Whether the first line is a title, if it's bold (it gets the box's icon in front of it). */
	protected boolean hasTitle() {
		return true;
	}

	/** A bold colored title line, the way every SB-Rat box starts. */
	protected static net.minecraft.network.chat.MutableComponent title(String text, net.minecraft.ChatFormatting color) {
		return Component.literal(text).withStyle(color, net.minecraft.ChatFormatting.BOLD);
	}

	/** Only drawn on SkyBlock unless overridden. */
	public boolean visible() {
		return com.sbrat.util.SkyblockState.inSkyblock();
	}

	/** Lines to show right now. An empty list hides the widget. */
	public abstract List<Component> lines();

	/** Placeholder lines used in the HUD editor when there's no live data. */
	public List<Component> exampleLines() {
		return List.of(Component.literal(title));
	}

	/** Where the widget sits before the player moves it. Override for right-aligned / centered defaults. */
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{defaultX, defaultY};
	}

	private final HudLines layout = new HudLines(this);

	/** How far along a line is, 0 to 1, for a bar under it; -1 for no bar. */
	protected double progress(int line) {
		return -1;
	}

	protected int progressColor(int line) {
		return Theme.ACCENT;
	}

	/** The icon in front of the title. */
	public Icon icon() {
		return switch (id) {
			case "pet", "hunting" -> Icon.PAW;
			case "mayor" -> Icon.CROWN;
			case "clock", "dungeon_timers" -> Icon.CLOCK;
			case "yaw_pitch" -> Icon.COMPASS;
			case "scoreboard", "tab_widgets" -> Icon.LIST;
			case "commissions" -> Icon.PICKAXE;
			case "cooldowns" -> Icon.HOURGLASS;
			case "skill_tracker" -> Icon.BARS;
			case "fishing" -> Icon.HOOK;
			case "fishing_tracker" -> Icon.FISH;
			case "trophy_fish", "dungeon_score", "jacob_contests" -> Icon.TROPHY;
			case "calendar" -> Icon.CALENDAR;
			case "reminders" -> Icon.BELL;
			case "treasure_chests" -> Icon.CHEST;
			case "slayer" -> Icon.SWORDS;
			case "farming" -> Icon.WHEAT;
			case "garden_visitors" -> Icon.PERSON;
			case "foraging" -> Icon.TREE;
			case "powder" -> Icon.GEM;
			case "diana" -> Icon.SHOVEL;
			case "profit" -> Icon.COINS;
			case "crimson_minibosses" -> Icon.SKULL;
			case "faction_quests", "faction_rep" -> Icon.FLAG;
			case "kuudra" -> Icon.FIRE;
			case "quest_helper" -> Icon.BOOK;
			case "dance_room" -> Icon.NOTE;
			case "fruit_digging" -> Icon.PUZZLE;
			case "f7_roles" -> Icon.HELMET;
			case "fire_freeze" -> Icon.SNOW;
			default -> Icon.HUD;
		};
	}

	public int width(Font font, List<Component> lines) {
		return layout.width(font, lines);
	}

	public int height(Font font, List<Component> lines) {
		return layout.height(lines);
	}

	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		layout.draw(g, font, x, y, lines);
	}

	protected static Minecraft mc() {
		return Minecraft.getInstance();
	}
}
