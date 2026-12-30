package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon score estimate (time + explore + skill + bonus, like Hypixel's end-of-run score), from the tab list
 * and sidebar: secrets found, cleared %, completed rooms, puzzles, crypts, deaths, time elapsed and the Mimic.
 * Says when you reach S (270) and S+ (300).
 */
public final class DungeonScore extends HudWidget {
	/** Secrets needed (% of the floor's secrets) and time limit (seconds) per floor. */
	static final Map<String, int[]> FLOORS = Map.ofEntries(
			Map.entry("E", new int[]{30, 1200}), Map.entry("F1", new int[]{30, 600}), Map.entry("F2", new int[]{40, 600}),
			Map.entry("F3", new int[]{50, 600}), Map.entry("F4", new int[]{60, 720}), Map.entry("F5", new int[]{70, 600}),
			Map.entry("F6", new int[]{85, 720}), Map.entry("F7", new int[]{100, 840}), Map.entry("M1", new int[]{100, 480}),
			Map.entry("M2", new int[]{100, 480}), Map.entry("M3", new int[]{100, 480}), Map.entry("M4", new int[]{100, 480}),
			Map.entry("M5", new int[]{100, 480}), Map.entry("M6", new int[]{100, 600}), Map.entry("M7", new int[]{100, 840}));
	private static final Pattern SECRETS = Pattern.compile("Secrets Found: (\\d+(?:\\.\\d+)?)%");
	private static final Pattern CRYPTS = Pattern.compile("Crypts: (\\d+)");
	private static final Pattern ROOMS = Pattern.compile("Completed Rooms: (\\d+)");
	private static final Pattern CLEARED = Pattern.compile("Cleared: (\\d+)%");
	private static final Pattern TIME = Pattern.compile("Time Elapsed: (?:(\\d+)h ?)?(?:(\\d+)m ?)?(\\d+)s");
	private static final Pattern PUZZLE = Pattern.compile("^.+: \\[(.)]");
	private static final Pattern MIMIC = Pattern.compile("(?i)mimic (?:dead|killed)!?$");

	private static boolean mimic, said270, said300;
	private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

	/** Everything the score is built from. */
	public record Input(String floor, double secretsPct, int clearedPct, int rooms, int crypts, int deaths, int incompletePuzzles,
						int seconds, boolean mimic, boolean paul) {}

	public DungeonScore() {
		super("dungeon_score", "Dungeon score", 4, 156);
	}

	public static void init() {
		HudManager.add(new DungeonScore());
		ChatBus.onChat((message, plain) -> {
			if (SkyblockState.inDungeon() && MIMIC.matcher(plain.trim()).find()) mimic = true;
		});
	}

	/** The estimated score. Public for the self-test. */
	public static int score(Input in) {
		int[] req = FLOORS.getOrDefault(in.floor(), new int[]{100, 600});
		int totalRooms = in.clearedPct() > 0 ? (int) Math.round(in.rooms() / (in.clearedPct() / 100.0)) : 0;
		int roomsDone = in.rooms() + (in.clearedPct() < 100 ? 1 : 0); // blood / boss room still to come
		int skillRooms = totalRooms == 0 ? 0 : Math.min(80, (int) (80.0 * roomsDone / totalRooms));
		int skill = 20 + Math.max(0, Math.min(80, skillRooms - in.incompletePuzzles() * 10 - in.deaths() * 2));
		int exploreRooms = totalRooms == 0 ? 0 : Math.min(60, (int) (60.0 * roomsDone / totalRooms));
		int exploreSecrets = Math.max(0, Math.min(40, (int) (40 * Math.min(req[0], in.secretsPct()) / req[0])));
		int time = timeScore(in.seconds(), req[1]);
		int bonus = Math.min(5, in.crypts()) + (in.mimic() ? 2 : 0) + (in.paul() ? 10 : 0);
		int total = time + exploreRooms + exploreSecrets + skill + bonus;
		return in.floor().equals("E") ? Math.round(total * 0.7f) : total;
	}

	static int timeScore(int seconds, int limit) {
		if (seconds < limit) return 100;
		double over = (seconds - limit) * 100.0 / limit;
		if (over < 20) return 100 - (int) over / 2;
		if (over < 40) return 100 - (int) (10 + (over - 20) / 4);
		if (over < 50) return 100 - (int) (15 + (over - 40) / 5);
		if (over < 60) return 100 - (int) (17 + (over - 50) / 6);
		return Math.max(0, Math.min(100, 100 - (int) (18 + 2.0 / 3.0 + (over - 60) / 7)));
	}

	/** 82.0 -> "82", 82.5 -> "82.5". */
	static String pct(double v) {
		return v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
	}

	public static String rank(int score) {
		return score >= 300 ? "S+" : score >= 270 ? "S" : score >= 230 ? "A" : score >= 160 ? "B" : score >= 100 ? "C" : "D";
	}

	/** What the tab list and the sidebar say. */
	private record Tab(double secrets, int crypts, int rooms, int incomplete) {}

	private record Sidebar(int cleared, int seconds) {}

	private static final com.sbrat.util.FromLines<Tab> TAB = new com.sbrat.util.FromLines<>(DungeonScore::readTab);
	private static final com.sbrat.util.FromLines<Sidebar> SIDEBAR = new com.sbrat.util.FromLines<>(DungeonScore::readSidebar);

	private static Tab readTab(List<String> lines) {
		double secrets = 0;
		int crypts = 0, rooms = 0, incomplete = 0;
		boolean inPuzzles = false;
		for (String raw : lines) {
			String line = raw.trim();
			Matcher m;
			if ((m = SECRETS.matcher(line)).find()) secrets = Double.parseDouble(m.group(1));
			if ((m = CRYPTS.matcher(line)).find()) crypts = Integer.parseInt(m.group(1));
			if ((m = ROOMS.matcher(line)).find()) rooms = Integer.parseInt(m.group(1));
			if (line.startsWith("Puzzles:")) { inPuzzles = true; continue; }
			if (inPuzzles) {
				Matcher p = PUZZLE.matcher(line);
				if (p.find()) { if (p.group(1).matches("[✖✦]")) incomplete++; }
				else inPuzzles = false;
			}
		}
		return new Tab(secrets, crypts, rooms, incomplete);
	}

	private static Sidebar readSidebar(List<String> lines) {
		int cleared = 0, seconds = 0;
		for (String line : lines) {
			Matcher m;
			if ((m = CLEARED.matcher(line)).find()) cleared = Integer.parseInt(m.group(1));
			if ((m = TIME.matcher(line)).find()) {
				seconds = (m.group(1) == null ? 0 : Integer.parseInt(m.group(1)) * 3600)
						+ (m.group(2) == null ? 0 : Integer.parseInt(m.group(2)) * 60) + Integer.parseInt(m.group(3));
			}
		}
		return new Sidebar(cleared, seconds);
	}

	static Input read() {
		Tab tab = TAB.of(SkyblockState.tabLines());
		Sidebar side = SIDEBAR.of(SkyblockState.sidebar());
		boolean paul = com.sbrat.data.Election.hasPerk("EZPZ");
		return new Input(SkyblockState.dungeonFloor(), tab.secrets, side.cleared, tab.rooms, tab.crypts, Devices.deaths(), tab.incomplete, side.seconds, mimic, paul);
	}

	public static void tick(net.minecraft.client.Minecraft mc) {
		if (mc.level != lastLevel) { // a requeue goes from one run straight to the next
			lastLevel = mc.level;
			mimic = said270 = said300 = false;
		}
		if (!SkyblockState.inDungeon()) {
			mimic = said270 = said300 = false;
			return;
		}
		if (mc.player == null || mc.player.tickCount % 20 != 0 || !SkyToolsConfig.get().dungeons.scoreAlerts) return;
		int s = score(read());
		if (s >= 270 && !said270) {
			said270 = true;
			Notify.title(Component.literal("270 score").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("S reached").withStyle(ChatFormatting.GRAY), 30);
			tellParty(mc, SkyToolsConfig.get().dungeons.scorePartyMessage, "270 score reached (S)");
		}
		if (s >= 300 && !said300) {
			said300 = true;
			Notify.title(Component.literal("300 score").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), Component.literal("S+ reached").withStyle(ChatFormatting.GRAY), 30);
			tellParty(mc, SkyToolsConfig.get().dungeons.scorePartyMessage, "300 score reached (S+)");
		}
	}

	/** One line in party chat, only if that setting is on and you're in a party. */
	static void tellParty(net.minecraft.client.Minecraft mc, boolean enabled, String text) {
		if (enabled && com.sbrat.feature.party.Party.inParty() && mc.getConnection() != null) mc.getConnection().sendCommand("pc " + text);
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().dungeons.scoreHud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inDungeon();
	}

	@Override
	public List<Component> lines() {
		if (DungeonRecap.showing()) return List.of();
		List<Component> out = build(read());
		var meter = com.sbrat.feature.rng.RngMeter.get(SkyblockState.dungeonFloor());
		if (SkyToolsConfig.get().rng.enabled && meter != null && !meter.goal.isEmpty()) {
			out.add(com.sbrat.feature.rng.RngMeter.row(SkyblockState.dungeonFloor(), meter, 0));
		}
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return build(new Input("F7", 82, 80, 24, 3, 1, 0, 400, false, false));
	}

	static List<Component> build(Input in) {
		int s = score(in);
		String r = rank(s);
		ChatFormatting c = s >= 300 ? ChatFormatting.GOLD : s >= 270 ? ChatFormatting.GREEN : s >= 230 ? ChatFormatting.YELLOW : ChatFormatting.RED;
		List<Component> out = new ArrayList<>();
		out.add(title("Score", ChatFormatting.GOLD).append(Component.literal("  " + s + " " + r).withStyle(c)));
		out.add(row("Secrets", pct(in.secretsPct()) + "%", ChatFormatting.WHITE));
		out.add(row("Crypts", in.crypts() + "/5", in.crypts() >= 5 ? ChatFormatting.GREEN : ChatFormatting.WHITE));
		if (in.deaths() > 0) out.add(row("Deaths", String.valueOf(in.deaths()), ChatFormatting.RED));
		if (in.incompletePuzzles() > 0) out.add(row("Puzzles left", String.valueOf(in.incompletePuzzles()), ChatFormatting.YELLOW));
		return out;
	}

	private static Component row(String label, String value, ChatFormatting color) {
		return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(color));
	}
}
