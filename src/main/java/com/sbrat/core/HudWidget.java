package com.sbrat.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * A movable box of text on the HUD. Most widgets only implement {@link #lines()}, drawn one under the other;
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
			case "dungeon_recap" -> c.dungeons.runRecap = on;
			case "fire_freeze" -> c.dungeons.fireFreezeTimer = on;
			default -> { }
		}
	}

	/** Whether the first line is a title (it gets a thin line under it). */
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

	/** How far along a line is, 0 to 1, for a bar under it; -1 for no bar. */
	protected double progress(int line) {
		return -1;
	}

	protected int progressColor(int line) {
		return Theme.ACCENT;
	}

	private static final int PAD = 5, LINE = 10;
	/** Extra room under the title, under a line with a bar, and how high an empty line is. */
	private static final int TITLE_GAP = 4, BAR_GAP = 5, BLANK = 5;

	/** The lines as they were last drawn, ready to draw again. */
	private RichText.Line[] prepared = {};

	/** Line {@code i}, only worked out again when its text changed. */
	private RichText.Line line(List<Component> lines, int i) {
		if (prepared.length < lines.size()) prepared = java.util.Arrays.copyOf(prepared, lines.size() + 4);
		RichText.Line p = prepared[i];
		if (p == null || !p.shows(lines.get(i))) prepared[i] = p = RichText.line(lines.get(i));
		return p;
	}

	public int width(Font font, List<Component> lines) {
		int w = 0;
		for (int i = 0; i < lines.size(); i++) w = Math.max(w, line(lines, i).width());
		return w + PAD * 2 - 1; // a text's width counts the empty pixel behind its last letter
	}

	public int height(Font font, List<Component> lines) {
		int h = PAD * 2 - 2;
		for (int i = 0; i < lines.size(); i++) h += height(font, lines, i);
		return h;
	}

	private int height(Font font, List<Component> lines, int line) {
		if (line == 0 && lines.size() > 1 && hasTitle()) return LINE + TITLE_GAP;
		if (line(lines, line).blank()) return BLANK;
		return progress(line) < 0 ? LINE : LINE + BAR_GAP;
	}

	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines);
		boolean box = HudManager.backgrounds();
		if (box) Theme.hudBox(g, x, y, w, height(font, lines));
		int ty = y + PAD;
		for (int i = 0; i < lines.size(); i++) {
			line(lines, i).drawKept(g, x + PAD, ty, 0xFFFFFFFF, true);
			if (i == 0 && box && lines.size() > 1 && hasTitle()) g.fill(x + PAD, ty + LINE, x + w - PAD, ty + LINE + 1, 0x28FFFFFF);
			else if (progress(i) >= 0) Ui.bar(g, x + PAD, ty + LINE, w - PAD * 2, 2, progress(i), progressColor(i));
			ty += height(font, lines, i);
		}
	}

	protected static Minecraft mc() {
		return Minecraft.getInstance();
	}
}
