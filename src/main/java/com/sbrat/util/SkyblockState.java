package com.sbrat.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out whether we're on Hypixel / SkyBlock, which area we're in, and caches the
 * sidebar and tab list as plain text. Updated twice a second from the client tick.
 */
public final class SkyblockState {
	private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): ([\\d,.]+[kKmMbBtT]?)");
	private static final Pattern BITS = Pattern.compile("^Bits: ([\\d,.]+[kKmMbBtT]?)");
	private static final Pattern SERVER = Pattern.compile("\\b([mM]\\d+[A-Za-z]+|mega\\d+[A-Za-z]*|mini\\d+[A-Za-z]*)\\b");
	private static final Pattern CLOSING = Pattern.compile("^Server closing: (\\d+:\\d+)");
	private static final Pattern DUNGEON_FLOOR = Pattern.compile("The Catacombs \\(([FM]\\d|E)\\)");

	private static boolean onHypixel;
	private static boolean inSkyblock;
	private static String area = "";
	private static String serverId = "";
	private static String dungeonFloor = "";
	private static String closingIn = "";
	private static String location = "";
	private static double purse = Double.NaN;
	private static double bits = Double.NaN;
	private static List<String> sidebar = List.of();
	private static List<Component> sidebarStyled = List.of();
	private static Component sidebarTitle = Component.empty();
	private static List<String> tabLines = List.of();
	private static int tickCounter;

	private SkyblockState() {}

	public static boolean onHypixel() { return onHypixel; }
	public static boolean inSkyblock() { return inSkyblock; }
	/** e.g. "Hub", "Private Island", "Dwarven Mines", "Catacombs". Empty if unknown. */
	public static String area() { return area; }
	public static String serverId() { return serverId; }
	/** "F7", "M3", "E" while in a dungeon, otherwise empty. */
	public static String dungeonFloor() { return dungeonFloor; }
	public static boolean inDungeon() { return !dungeonFloor.isEmpty(); }
	/** "01:30" when the scoreboard says the server is closing, otherwise empty. */
	public static String closingIn() { return closingIn; }
	/** The sidebar's "⏣ ..." line: the exact spot you're in ("Jungle Temple", "Lava Springs"). Empty if none. */
	public static String location() { return location; }
	public static double purse() { return purse; }
	public static double bits() { return bits; }
	/** Sidebar lines top to bottom, plain text. */
	public static List<String> sidebar() { return sidebar; }
	/** Sidebar lines with their original colors, same order as {@link #sidebar()}. */
	public static List<Component> sidebarStyled() { return sidebarStyled; }
	/** The sidebar's title ("SKYBLOCK", with colors). */
	public static Component sidebarTitle() { return sidebarTitle; }
	/** Tab list entries in display order, plain text. */
	public static List<String> tabLines() { return tabLines; }

	public static boolean areaIs(String name) {
		return area.equalsIgnoreCase(name);
	}

	private static boolean testOverride;

	/** Only used by the self-test (-Dsbrat.selftest=true) to pretend we're on SkyBlock. */
	public static void overrideForSelfTest(String testArea) {
		testOverride = true;
		onHypixel = true;
		inSkyblock = true;
		area = testArea;
	}

	public static void tick(Minecraft mc) {
		if (testOverride) return;
		if (++tickCounter % 10 != 0) return;

		if (mc.level == null || mc.getConnection() == null) {
			reset();
			return;
		}

		onHypixel = isHypixelAddress(mc.getCurrentServer());
		if (!onHypixel) {
			clearSkyblock();
			return;
		}

		Scoreboard scoreboard = mc.level.getScoreboard();
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		inSkyblock = objective != null
				&& Text.strip(objective.getDisplayName()).toUpperCase(Locale.ROOT).contains("SKYBLOCK");
		if (!inSkyblock) {
			clearSkyblock();
			return;
		}

		sidebarTitle = objective.getDisplayName();
		sidebar = readSidebar(scoreboard, objective);
		tabLines = readTab(mc.getConnection());
		parseSidebar();
		area = findArea();
	}

	public static void reset() {
		onHypixel = false;
		clearSkyblock();
	}

	private static void clearSkyblock() {
		inSkyblock = false;
		area = "";
		serverId = "";
		dungeonFloor = "";
		closingIn = "";
		location = "";
		purse = Double.NaN;
		bits = Double.NaN;
		sidebar = List.of();
		sidebarStyled = List.of();
		sidebarTitle = Component.empty();
		tabLines = List.of();
	}

	private static boolean isHypixelAddress(ServerData server) {
		if (server == null || server.ip == null) return false;
		String ip = server.ip.toLowerCase(Locale.ROOT);
		return ip.endsWith("hypixel.net") || ip.contains("hypixel.net:");
	}

	private static List<String> readSidebar(Scoreboard scoreboard, Objective objective) {
		List<PlayerScoreEntry> entries = new ArrayList<>(scoreboard.listPlayerScores(objective));
		entries.removeIf(PlayerScoreEntry::isHidden);
		entries.sort(Comparator.comparingInt(PlayerScoreEntry::value).reversed());
		List<String> lines = new ArrayList<>(entries.size());
		List<Component> styled = new ArrayList<>(entries.size());
		for (PlayerScoreEntry entry : entries) {
			PlayerTeam team = scoreboard.getPlayersTeam(entry.owner());
			Component text = entry.display() != null
					? entry.display()
					: PlayerTeam.formatNameForTeam(team, Component.literal(entry.owner()));
			lines.add(clean(Text.strip(text)));
			styled.add(text);
		}
		sidebarStyled = List.copyOf(styled);
		return List.copyOf(lines);
	}

	private static List<String> readTab(ClientPacketListener connection) {
		List<PlayerInfo> infos = new ArrayList<>(connection.getListedOnlinePlayers());
		// Hypixel orders tab entries by profile name ("!A-a", "!B-b", ...).
		infos.sort(Comparator.comparing(i -> i.getProfile().name()));
		List<String> lines = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) {
			Component name = info.getTabListDisplayName();
			if (name != null) lines.add(clean(Text.strip(name)));
		}
		return List.copyOf(lines);
	}

	/** Hypixel pads scoreboard lines with emoji and invisible characters to keep them unique. */
	private static String clean(String line) {
		StringBuilder sb = new StringBuilder(line.length());
		line.codePoints().forEach(cp -> {
			if (cp >= 0x20 && cp != 0x7F && Character.getType(cp) != Character.FORMAT
					&& !(cp >= 0x1F000 && cp <= 0x1FAFF)) {
				sb.appendCodePoint(cp);
			}
		});
		return sb.toString().trim();
	}

	private static void parseSidebar() {
		purse = Double.NaN;
		bits = Double.NaN;
		serverId = "";
		closingIn = "";
		dungeonFloor = "";
		location = "";
		for (String line : sidebar) {
			Matcher m;
			if (location.isEmpty() && (line.startsWith("⏣") || line.startsWith("ф"))) location = line.substring(1).trim();
			if ((m = PURSE.matcher(line)).find()) purse = Numbers.parse(m.group(1));
			else if ((m = BITS.matcher(line)).find()) bits = Numbers.parse(m.group(1));
			else if ((m = CLOSING.matcher(line)).find()) closingIn = m.group(1);
			if (serverId.isEmpty() && (m = SERVER.matcher(line)).find()) serverId = m.group(1);
			if ((m = DUNGEON_FLOOR.matcher(line)).find()) dungeonFloor = m.group(1);
		}
	}

	private static String findArea() {
		for (String line : tabLines) {
			if (line.startsWith("Area: ")) return line.substring(6).trim();
			if (line.startsWith("Dungeon: ")) return line.substring(9).trim();
		}
		for (String line : sidebar) {
			if (line.startsWith("⏣") || line.startsWith("ф")) return line.substring(1).trim();
		}
		return "";
	}
}
