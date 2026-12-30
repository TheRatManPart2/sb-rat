package com.sbrat.feature.rng;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import com.sbrat.feature.chat.DropTooltips;
import com.sbrat.feature.slayer.Slayers;
import com.sbrat.util.Numbers;
import com.sbrat.util.Profile;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RNG meters of the slayers and Catacombs floors: how many more bosses or runs until the drop you picked is guaranteed.
 *
 * <p>What a meter holds comes from its menu, the "RNG Meter - 728,269 Stored XP" line after a boss, and the score of each
 * S (counts for 70%) or S+ run. What a drop needs comes from the menu, else from the NotEnoughUpdates list.
 */
public final class RngMeter {
	/** "You set your Revenant Horror RNG Meter to drop Warden Heart!" */
	public static final Pattern SET = Pattern.compile("^You set your (.+?) RNG Meter to drop (.+?)!$");
	/** "Team Score: 304 (S+)" at the end of a run. */
	public static final Pattern TEAM_SCORE = Pattern.compile("^Team Score: (\\d+) \\((S\\+|[SABCD])\\)");
	private static final Pattern STORED = Pattern.compile("(?i)\\bStored (?:[a-z]+ )*(?:XP|Score): ?([\\d,.]+[kKmM]?)|([\\d,.]+[kKmM]?) Stored (?:XP|[a-z ]*Score)");
	private static final Pattern FRACTION = Pattern.compile("([\\d,.]+[kKmM]?)\\s*/\\s*([\\d,.]+[kKmM]?)");
	private static final Pattern FLOOR_SHORT = Pattern.compile("\\b([FM][1-7])\\b");
	private static final Pattern FLOOR_LONG = Pattern.compile("(?i)\\bFloor ([IVX]+|[1-7])\\b");
	private static final String CACHE = "neu-rngscore.json";
	private static final long MAX_AGE_MS = 24 * 60 * 60_000L, RETRY_MS = 5 * 60_000L;
	/** More than any one boss gives, so a bigger jump means bosses were missed in between. */
	private static final double MOST_PER_BOSS = 5000;
	private static final int USUAL_SCORE = 300;

	/** Meter ("zombie", "F7") -> item ID -> what a guaranteed drop needs. From the NotEnoughUpdates repo. */
	private static volatile Map<String, Map<String, Double>> list = Map.of();
	private static volatile boolean loading;
	private static volatile long lastTry;
	/** What the menus said a drop needs, by "zombie|Warden Heart". */
	private static final Map<String, Double> seenNeeds = new HashMap<>();

	private RngMeter() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	// ---------------------------------------------------------------- the meters

	/** The meter of this profile, null if nothing is known about it. */
	public static SkyToolsConfig.RngMeterState get(String key) {
		return SkyToolsConfig.get().rng.meters.get(Profile.name() + "/" + key);
	}

	private static SkyToolsConfig.RngMeterState at(String key) {
		return SkyToolsConfig.get().rng.meters.computeIfAbsent(Profile.name() + "/" + key, k -> new SkyToolsConfig.RngMeterState());
	}

	/** Bosses or runs until the drop is guaranteed, counting the one that drops it; -1 if unknown. Public for the tests. */
	public static long until(double stored, double need, double each) {
		if (stored < 0 || !(need > 0) || !(each > 0)) return -1;
		return 1 + (long) Math.ceil(Math.max(0, need - stored) / each);
	}

	/** Which meter a menu title, item name or chat line is about: "zombie", "F7", "M3"... or "". Public for the tests. */
	public static String keyOf(String text) {
		String family = Slayers.QUEST.matcher(text).find() ? Slayers.slayerFamily(text) : "";
		if (!family.isEmpty()) return family;
		Matcher m = FLOOR_SHORT.matcher(text);
		if (m.find()) return m.group(1);
		m = FLOOR_LONG.matcher(text);
		if (!m.find()) return "";
		int n = Numbers.level(m.group(1).toUpperCase(java.util.Locale.ROOT));
		return n < 1 || n > 7 ? "" : (text.contains("Master") || text.contains("MM ") ? "M" : "F") + n;
	}

	private static boolean isFloor(String key) {
		return key.length() == 2;
	}

	// ---------------------------------------------------------------- chat

	private static void onChat(String plain) {
		if (!SkyblockState.inSkyblock() || !SkyToolsConfig.get().rng.enabled) return;
		Matcher m = SET.matcher(plain);
		if (m.matches()) {
			String key = keyOf(m.group(1));
			if (key.isEmpty()) return;
			setGoal(at(key), key, m.group(2).trim(), Double.NaN);
			SkyToolsConfig.save();
			return;
		}
		m = TEAM_SCORE.matcher(plain);
		if (m.find()) onRun(SkyblockState.dungeonFloor(), Integer.parseInt(m.group(1)), m.group(2));
	}

	/** The stored XP Hypixel names after a slayer boss. Called by {@link Slayers}. */
	public static void onSlayerStored(String family, double stored) {
		if (family.isEmpty() || !(stored >= 0) || !SkyToolsConfig.get().rng.enabled) return;
		SkyToolsConfig.RngMeterState s = at(family);
		double gain = stored - s.stored;
		if (s.stored >= 0 && gain > 0 && gain <= MOST_PER_BOSS) s.each = gain;
		s.stored = stored;
		if (!s.goal.isEmpty() && !(s.need > 0)) setGoal(s, family, s.goal, Double.NaN); // picked before the list was loaded
		SkyToolsConfig.save();
	}

	private static void onRun(String floor, int score, String rank) {
		if (!isFloor(floor)) return;
		double gain = scoreGain(score, rank);
		SkyToolsConfig.RngMeterState s = get(floor);
		if (s == null || s.stored < 0 || gain <= 0) return; // unknown until you've opened that floor's meter
		if (!s.goal.isEmpty() && !(s.need > 0)) setGoal(s, floor, s.goal, Double.NaN);
		s.stored = afterRun(s.stored, s.need, gain);
		s.each = gain;
		SkyToolsConfig.save();
		if (SkyToolsConfig.get().rng.runMessage && !s.goal.isEmpty()) Notify.chat(row(floor, s, 0));
	}

	/** What a run adds: all of an S+ score, 70% of an S one, nothing below that. Public for the tests. */
	public static double scoreGain(int score, String rank) {
		return rank.equals("S+") ? score : rank.equals("S") ? Math.floor(score * 0.7) : 0;
	}

	/** A meter that was full before the run paid out the drop, which takes what it needed. Public for the tests. */
	public static double afterRun(double stored, double need, double gain) {
		return (need > 0 && stored >= need ? stored - need : stored) + gain;
	}

	private static void setGoal(SkyToolsConfig.RngMeterState s, String key, String goal, double need) {
		if (Double.isNaN(need)) need = seenNeeds.getOrDefault(key + "|" + goal, Double.NaN);
		if (Double.isNaN(need)) need = listed(key, goal);
		if (Double.isNaN(need)) need = goal.equals(s.goal) ? s.need : 0;
		s.goal = goal;
		s.need = need;
	}

	private static double listed(String key, String goal) {
		Map<String, Double> drops = list.get(key);
		String id = drops == null ? "" : DropTooltips.idFor(goal);
		return id.isEmpty() ? Double.NaN : drops.getOrDefault(id, Double.NaN);
	}

	// ---------------------------------------------------------------- menus

	/** What an item in a meter menu says. {@code stored} and {@code need} are NaN if it doesn't. */
	public record Seen(double stored, double need, String goal, boolean selected) {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 10 != 0 || !SkyblockState.inSkyblock() || !SkyToolsConfig.get().rng.enabled) return;
		load();
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		String title = Text.strip(screen.getTitle()).trim();
		if (!title.contains("RNG Meter")) return;
		String menu = keyOf(title);
		boolean changed = false;
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || slot.container == mc.player.getInventory()) continue;
			String name = SkyblockItems.name(stack).trim();
			// a list of meters names one on each item; a meter's own menu has it in the title
			String key = menu.isEmpty() ? keyOf(name) : menu;
			if (!key.isEmpty()) changed |= learn(key, name, read(SkyblockItems.lore(stack)), !menu.isEmpty());
		}
		if (changed) SkyToolsConfig.save();
	}

	private static boolean learn(String key, String name, Seen seen, boolean ownMenu) {
		boolean hasNeed = !Double.isNaN(seen.need());
		String goal = !seen.goal().isEmpty() ? seen.goal() : ownMenu && seen.selected() ? name : "";
		if (hasNeed && ownMenu) seenNeeds.put(key + "|" + (seen.goal().isEmpty() ? name : seen.goal()), seen.need());
		if (goal.isEmpty() && Double.isNaN(seen.stored())) return false;
		SkyToolsConfig.RngMeterState s = at(key);
		String oldGoal = s.goal;
		double oldNeed = s.need, oldStored = s.stored;
		if (!goal.isEmpty()) setGoal(s, key, goal, seen.need());
		if (!Double.isNaN(seen.stored())) s.stored = seen.stored();
		return !oldGoal.equals(s.goal) || oldNeed != s.need || oldStored != s.stored;
	}

	/** Reads one item's lore: stored XP or score, "Selected Drop", "SELECTED" and "12,345/274,119". Public for the tests. */
	public static Seen read(List<String> lore) {
		double stored = Double.NaN, need = Double.NaN;
		String goal = "";
		boolean selected = false;
		for (int i = 0; i < lore.size(); i++) {
			String line = lore.get(i).trim();
			Matcher m = STORED.matcher(line);
			if (m.find()) stored = Numbers.parse(m.group(1) != null ? m.group(1) : m.group(2));
			else if ((m = FRACTION.matcher(line)).find() && Double.isNaN(need)) {
				double b = Numbers.parse(m.group(2));
				if (b > 0) need = b;
			}
			if (line.equalsIgnoreCase("SELECTED")) selected = true;
			if (line.startsWith("Selected Drop")) {
				goal = line.substring("Selected Drop".length()).replaceFirst("^:", "").trim();
				if (goal.isEmpty() && i + 1 < lore.size()) goal = lore.get(i + 1).trim();
				if (goal.equalsIgnoreCase("None")) goal = "";
			}
		}
		return new Seen(stored, need, goal, selected);
	}

	// ---------------------------------------------------------------- the list

	private static void load() {
		long now = System.currentTimeMillis();
		if (loading || !list.isEmpty() || now - lastTry < RETRY_MS) return;
		lastTry = now;
		var cached = Http.readCache(CACHE);
		if (cached.isPresent()) {
			try { list = parse(cached.get()); } catch (RuntimeException ignored) { }
			if (!list.isEmpty() && Http.cacheAgeMillis(CACHE) < MAX_AGE_MS) return;
		}
		loading = true;
		Http.get(Http.Endpoints.NEU_RNG).thenAccept(body -> {
			list = parse(body);
			Http.writeCache(CACHE, body);
		}).exceptionally(e -> {
			SkyTools.LOGGER.warn("Could not download RNG meter data: {}", e.toString());
			return null;
		}).whenComplete((a, b) -> loading = false);
	}

	/** NEU's rngscore.json by meter. Public for the tests. */
	public static Map<String, Map<String, Double>> parse(String json) {
		Map<String, Map<String, Double>> out = new HashMap<>();
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		for (String part : List.of("slayer", "catacombs")) {
			for (Map.Entry<String, JsonElement> meter : root.getAsJsonObject(part).entrySet()) {
				String key = keyOf(meter.getKey());
				if (key.isEmpty()) continue;
				Map<String, Double> drops = new HashMap<>();
				for (Map.Entry<String, JsonElement> d : meter.getValue().getAsJsonObject().entrySet()) drops.put(d.getKey(), d.getValue().getAsDouble());
				out.put(key, Map.copyOf(drops));
			}
		}
		return Map.copyOf(out);
	}

	// ---------------------------------------------------------------- text

	/**
	 * "Warden Heart: 3,545 bosses  (728K/2.5M)", or what's stored if you haven't picked a drop.
	 *
	 * @param usual what one boss is worth when none has been seen yet, 0 for unknown (ignored for floors)
	 */
	public static MutableComponent row(String key, SkyToolsConfig.RngMeterState s, double usual) {
		boolean floor = isFloor(key);
		if (s.goal.isEmpty() || !(s.need > 0)) {
			return label(s.goal.isEmpty() ? "RNG Meter" : s.goal)
					.append(Component.literal(s.stored < 0 ? "?" : Numbers.full(s.stored) + (floor ? " score" : " XP")).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		MutableComponent out = label(s.goal);
		long n = until(s.stored, s.need, s.each > 0 ? s.each : floor ? USUAL_SCORE : usual);
		if (n == 1) out.append(Component.literal(floor ? "next run" : "next boss").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		else if (n > 1) out.append(Component.literal(Numbers.full(n) + (floor ? " runs" : " bosses")).withStyle(ChatFormatting.LIGHT_PURPLE));
		String have = (s.stored < 0 ? "?" : Numbers.coins(s.stored)) + "/" + Numbers.coins(s.need);
		return out.append(Component.literal((n > 0 ? "  (" : "(") + have + ")").withStyle(ChatFormatting.DARK_GRAY));
	}

	private static MutableComponent label(String text) {
		return Component.literal(text + ": ").withStyle(ChatFormatting.GRAY);
	}

	/** /sbr rng: every meter of this profile. */
	public static void show() {
		String prefix = Profile.name() + "/";
		boolean any = false;
		for (Map.Entry<String, SkyToolsConfig.RngMeterState> e : new java.util.TreeMap<>(SkyToolsConfig.get().rng.meters).entrySet()) {
			if (!e.getKey().startsWith(prefix)) continue;
			String key = e.getKey().substring(prefix.length());
			if (!any) Notify.chat(Component.literal("Until your RNG meter drops are guaranteed:").withStyle(ChatFormatting.YELLOW));
			any = true;
			String name = isFloor(key) ? key : key.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + key.substring(1);
			Notify.chat(Component.literal(name + " · ").withStyle(ChatFormatting.GOLD).append(row(key, e.getValue(), 0)));
		}
		if (!any) Notify.chat("No RNG meters seen yet. Open one in Hypixel's /rngmeter menu and SB-Rat keeps count from there.");
	}
}
