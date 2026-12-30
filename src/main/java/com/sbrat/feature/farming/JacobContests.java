package com.sbrat.feature.farming;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.feature.calendar.SkyblockTime;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jacob's Farming Contest crops. Hypixel only says which three crops are in each contest inside /calendar (a
 * month's page lists them under each day's "Jacob's Farming Contest"), so SB-Rat reads them there and remembers the
 * whole year (saved in config/sbrat/cache, about five real days). The Jacob's contests HUD then shows the current
 * contest, the next ones with their crops, and when the crop you're farming is up next. During a contest it also
 * shows your medal bracket from the scoreboard.
 */
public final class JacobContests extends HudWidget {
	private static final Pattern MONTH_VIEW = Pattern.compile("^((?:Early |Late )?(?:Spring|Summer|Autumn|Winter)), Year (\\d+)$");
	private static final Pattern DAY = Pattern.compile("^Day (\\d+)$");
	private static final Pattern CROP_LINE = Pattern.compile("^[○☘◆•]\\s*(.+?)(?:\\s+\\d+m\\s*\\d*s?)?$");
	private static final Pattern MEDAL = Pattern.compile("\\b(BRONZE|SILVER|GOLD|PLATINUM|DIAMOND)\\b.*?with\\s+([\\d,]+)");
	private static final Pattern COLLECTED = Pattern.compile("^Collected:?\\s+([\\d,]+)");
	private static final long LENGTH = 20 * 60_000L;

	/** Every Garden crop, in the order Hypixel lists them. */
	public static final List<String> CROPS = List.of("Wheat", "Carrot", "Potato", "Pumpkin", "Melon", "Mushroom",
			"Cactus", "Sugar Cane", "Nether Wart", "Cocoa Beans", "Sunflower", "Moonflower", "Wild Rose");

	/** Contest start (real millis) -> its crops. */
	private static final TreeMap<Long, List<String>> contests = new TreeMap<>();
	private static String medal = "";
	private static String collected = "";
	private static boolean loaded;
	private static int scanCooldown;

	public JacobContests() {
		super("jacob_contests", "Jacob's contests", 208, 4);
	}

	public static void init() {
		HudManager.add(new JacobContests());
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("sbrat").resolve("cache").resolve("jacob-contests.json");
	}

	private static void load() {
		if (loaded) return;
		loaded = true;
		try {
			Path f = file();
			if (!Files.exists(f)) return;
			JsonObject o = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : o.entrySet()) {
				List<String> crops = new ArrayList<>();
				for (JsonElement c : e.getValue().getAsJsonArray()) crops.add(c.getAsString());
				contests.put(Long.parseLong(e.getKey()), List.copyOf(crops));
			}
		} catch (Exception e) {
			SkyTools.LOGGER.warn("Couldn't read the saved Jacob's contests: {}", e.toString());
		}
	}

	private static void save() {
		try {
			JsonObject o = new JsonObject();
			for (Map.Entry<Long, List<String>> e : contests.entrySet()) {
				JsonArray a = new JsonArray();
				e.getValue().forEach(a::add);
				o.add(String.valueOf(e.getKey()), a);
			}
			Path f = file();
			Files.createDirectories(f.getParent());
			Files.writeString(f, o.toString(), StandardCharsets.UTF_8);
		} catch (Exception e) {
			SkyTools.LOGGER.warn("Couldn't save Jacob's contests: {}", e.toString());
		}
	}

	private static List<String> lastSidebar;

	/** Every tick: reads crops from an open calendar month page (once a second) and the medal from the scoreboard. */
	static void tick(Minecraft mc) {
		load();
		List<String> sidebar = SkyblockState.sidebar();
		if (sidebar != lastSidebar) { // a new list twice a second
			readSidebar(sidebar);
			lastSidebar = sidebar;
		}
		if (--scanCooldown > 0) return;
		scanCooldown = 20;
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		Matcher month = MONTH_VIEW.matcher(Text.strip(screen.getTitle()).trim());
		if (!month.matches()) return;
		int m = monthIndex(month.group(1));
		if (m < 0) return;
		int year = Integer.parseInt(month.group(2));
		boolean changed = false;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack s = slot.getItem();
			if (s.isEmpty()) continue;
			Matcher day = DAY.matcher(Text.strip(SkyblockItems.name(s)).trim());
			if (!day.matches()) continue;
			List<String> crops = cropsIn(SkyblockItems.lore(s));
			if (crops.isEmpty()) continue;
			long at = SkyblockTime.realMillisOf(year, m, Integer.parseInt(day.group(1)));
			if (!crops.equals(contests.put(at, crops))) changed = true;
		}
		if (changed) {
			contests.headMap(System.currentTimeMillis() - LENGTH).clear();
			save();
		}
	}

	private static int monthIndex(String name) {
		for (int i = 0; i < SkyblockTime.MONTHS.length; i++) if (SkyblockTime.MONTHS[i].equals(name)) return i;
		return -1;
	}

	/** The crops listed under "Jacob's Farming Contest" in a calendar day's lore, or empty. Public for the self-test. */
	public static List<String> cropsIn(List<String> lore) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (String raw : lore) {
			String line = raw.trim();
			if (line.contains("Jacob's Farming Contest")) {
				in = true;
				continue;
			}
			if (!in) continue;
			String crop = cropOf(line);
			if (crop.isEmpty()) {
				if (!out.isEmpty()) break;
				continue;
			}
			if (!out.contains(crop)) out.add(crop);
		}
		return out;
	}

	/** The crop on a "○ Wheat" style line (also the scoreboard's "☘ Wheat 12m 30s"), or "". Public for the self-test. */
	public static String cropOf(String line) {
		Matcher c = CROP_LINE.matcher(line.trim());
		if (!c.matches()) return "";
		String name = c.group(1).trim();
		for (String crop : CROPS) if (crop.equalsIgnoreCase(name)) return crop;
		return "";
	}

	/** During a contest the scoreboard shows the bracket you're in ("GOLD with 12,345") and what you've collected. */
	private static void readSidebar(List<String> sidebar) {
		String med = "", col = "";
		for (String raw : sidebar) {
			String line = raw.trim();
			Matcher m = MEDAL.matcher(line);
			if (m.find()) med = m.group(1) + " with " + m.group(2);
			Matcher c = COLLECTED.matcher(line);
			if (c.find()) col = c.group(1);
		}
		medal = med;
		collected = col;
	}

	/** Remembers a contest (used by the self-test). */
	public static void put(long at, List<String> crops) {
		contests.put(at, List.copyOf(crops));
	}

	/** The contests that haven't ended yet, soonest first: {start, crops}. Public for the self-test. */
	public static List<Map.Entry<Long, List<String>>> upcoming(long now, int limit) {
		return upcoming(contests, now, limit);
	}

	private static List<Map.Entry<Long, List<String>>> upcoming(TreeMap<Long, List<String>> from, long now, int limit) {
		List<Map.Entry<Long, List<String>>> out = new ArrayList<>();
		for (Map.Entry<Long, List<String>> e : from.tailMap(now - LENGTH + 1).entrySet()) {
			out.add(e);
			if (out.size() >= limit) break;
		}
		return out;
	}

	/** Start of the next contest (or the current one) with this crop, or -1 if none is known. Public for the self-test. */
	public static long nextWith(String crop, long now) {
		return nextWith(contests, crop, now);
	}

	private static long nextWith(TreeMap<Long, List<String>> from, String crop, long now) {
		for (Map.Entry<Long, List<String>> e : from.tailMap(now - LENGTH + 1).entrySet()) {
			if (e.getValue().contains(crop)) return e.getKey();
		}
		return -1;
	}

	/** The crops of the contest starting at this time, or empty if we don't know them. */
	public static List<String> cropsAt(long start) {
		return contests.getOrDefault(start, List.of());
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().farming.jacobHud;
	}

	@Override
	public void setEnabled(boolean on) {
		SkyToolsConfig.get().farming.jacobHud = on;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && Garden.inGarden();
	}

	@Override
	public List<Component> lines() {
		return build(System.currentTimeMillis(), Garden.heldCrop(), medal, collected);
	}

	@Override
	public List<Component> exampleLines() {
		long now = System.currentTimeMillis();
		long start = com.sbrat.feature.calendar.CalendarEvents.nextAtMinute(now - LENGTH, 15);
		TreeMap<Long, List<String>> ex = new TreeMap<>();
		ex.put(start, List.of("Wheat", "Cactus", "Melon"));
		ex.put(start + 3_600_000L, List.of("Carrot", "Nether Wart", "Pumpkin"));
		ex.put(start + 7_200_000L, List.of("Wheat", "Sugar Cane", "Mushroom"));
		return build(ex, now, "Wheat", start <= now ? "GOLD with 41,250" : "", "");
	}

	static List<Component> build(long now, String held, String medal, String collected) {
		return build(contests, now, held, medal, collected);
	}

	/** The HUD's lines. Public for the self-test. */
	public static List<Component> build(TreeMap<Long, List<String>> from, long now, String held, String medal, String collected) {
		List<Component> out = new ArrayList<>();
		out.add(title("Jacob's contests", ChatFormatting.GOLD));
		List<Map.Entry<Long, List<String>>> next = upcoming(from, now, 3);
		if (next.isEmpty()) {
			out.add(Component.literal("Open a month in /calendar").withStyle(ChatFormatting.GRAY));
			out.add(Component.literal("to load the crops.").withStyle(ChatFormatting.GRAY));
			int until = Garden.jacobMinutesUntil(now), left = Garden.jacobMinutesLeft(now);
			out.add(Component.literal(left >= 0 ? "Now: " + left + "m left" : "Next in " + until + "m").withStyle(ChatFormatting.YELLOW));
			return out;
		}
		for (Map.Entry<Long, List<String>> e : next) {
			long start = e.getKey();
			boolean on = start <= now;
			String when = on ? "Now (" + SkyblockTime.durationShort(start + LENGTH - now) + " left)" : SkyblockTime.durationShort(start - now);
			MutableComponent line = Component.literal(when + ": ").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
			for (int i = 0; i < e.getValue().size(); i++) {
				String crop = e.getValue().get(i);
				if (i > 0) line.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
				line.append(Component.literal(crop).withStyle(crop.equals(held) ? ChatFormatting.AQUA : ChatFormatting.WHITE));
			}
			out.add(line);
		}
		if (!medal.isEmpty()) out.add(Component.literal("Bracket: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(medal).withStyle(medalColor(medal))));
		else if (!collected.isEmpty()) out.add(Component.literal("Collected: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(collected).withStyle(ChatFormatting.WHITE)));
		if (!held.isEmpty()) {
			long t = nextWith(from, held, now);
			String when = t < 0 ? "not in the known contests" : t <= now ? "on now!" : "in " + SkyblockTime.durationShort(t - now);
			out.add(Component.literal(held + ": ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal(when).withStyle(t >= 0 && t <= now ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
		}
		return out;
	}

	private static ChatFormatting medalColor(String medal) {
		if (medal.startsWith("DIAMOND")) return ChatFormatting.AQUA;
		if (medal.startsWith("PLATINUM")) return ChatFormatting.DARK_AQUA;
		if (medal.startsWith("GOLD")) return ChatFormatting.GOLD;
		if (medal.startsWith("SILVER")) return ChatFormatting.WHITE;
		return ChatFormatting.RED;
	}
}
