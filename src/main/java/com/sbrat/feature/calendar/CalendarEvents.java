package com.sbrat.feature.calendar;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Upcoming SkyBlock events. Well-known seasonal events are computed from {@link SkyblockTime}; everything
 * else is read straight from the in-game "Calendar and Events" menu (its own "Starts in" times), so the
 * numbers come from Hypixel rather than hard-coded guesses. Can remind you shortly before an event.
 */
public final class CalendarEvents {
	/** An event from {@code atRealMs} (start) to {@code endRealMs}; both are equal when we don't know how long it lasts. */
	public record Upcoming(String name, long atRealMs, long endRealMs) {
		public Upcoming(String name, long atRealMs) {
			this(name, atRealMs, atRealMs + durationOf(name));
		}

		public boolean ongoing(long now) {
			return atRealMs <= now && now < endRealMs;
		}

		public boolean hasEnd() {
			return endRealMs > atRealMs;
		}
	}

	/** Seasonal events on a fixed calendar date each year (name, month 0-11, day). */
	private record Fixed(String name, int month, int day) {}

	private static final List<Fixed> FIXED = List.of(
			new Fixed("New Year Celebration", 11, 29),
			new Fixed("Traveling Zoo", 3, 1),
			new Fixed("Traveling Zoo", 9, 1),
			new Fixed("Hoppity's Hunt", 0, 1),
			new Fixed("Harvest Feast", 6, 1),
			new Fixed("Spooky Festival", 7, 29),
			new Fixed("Season of Jerry", 11, 24),
			new Fixed("Mayor election", 2, 27));

	/** How long each known event lasts, in real millis (Hypixel SkyBlock Wiki, "Event"). Unknown events: 0. */
	private static final Map<String, Long> DURATIONS = Map.ofEntries(
			Map.entry("New Year Celebration", 3 * SkyblockTime.DAY_MS),
			Map.entry("Traveling Zoo", 3 * SkyblockTime.DAY_MS),
			Map.entry("Hoppity's Hunt", 3 * SkyblockTime.MONTH_MS),
			Map.entry("Harvest Feast", 3 * SkyblockTime.MONTH_MS),
			Map.entry("Spooky Festival", 3 * SkyblockTime.DAY_MS),
			Map.entry("Season of Jerry", 3 * SkyblockTime.DAY_MS),
			Map.entry("Mayor election", SkyblockTime.DAY_MS),
			Map.entry("Dark Auction", 5 * 60_000L),
			Map.entry("Jacob's Farming Contest", 20 * 60_000L),
			Map.entry("Cult of the Fallen Star", 6 * SkyblockTime.HOUR_MS));

	/** Real millis an event lasts, or 0 if unknown. */
	public static long durationOf(String name) {
		return DURATIONS.getOrDefault(name, 0L);
	}
	/** Hourly events (real time): these show in the calendar but only send reminders if you pick them. */
	public static final java.util.Set<String> HOURLY = java.util.Set.of("Dark Auction", "Jacob's Farming Contest");

	private static final Pattern DURATION = Pattern.compile("(?:(\\d+)\\s*d)?\\s*(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m)?");

	/** Event name -> real start time, read from the Calendar menu. */
	private static final Map<String, Long> fromMenu = new ConcurrentHashMap<>();
	/** Event name -> the start time you were last reminded of. */
	private static final Map<String, Long> reminded = new ConcurrentHashMap<>();
	/** The pick for events only Hypixel's own calendar knows about. */
	public static final String OTHERS = "Other events";

	private CalendarEvents() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
			if (!title.contains("calendar") && !title.contains("event")) return;
			scan(container);
			ScreenEvents.afterTick(screen).register(s -> scan(container));
		});
	}

	private static void scan(AbstractContainerScreen<?> screen) {
		long now = System.currentTimeMillis();
		for (Slot slot : screen.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = cleanName(SkyblockItems.name(stack));
			if (name.isEmpty()) continue;
			for (String line : SkyblockItems.lore(stack)) {
				String low = line.toLowerCase(Locale.ROOT);
				if (!low.contains("starts in") && !low.contains("begins in")) continue;
				long dur = parseDuration(line);
				if (dur > 0) fromMenu.put(name, now + dur);
			}
		}
	}

	private static long parseDuration(String line) {
		Matcher m = DURATION.matcher(line.toLowerCase(Locale.ROOT));
		long best = 0;
		while (m.find()) {
			if (m.group(0).isBlank()) continue;
			long d = num(m.group(1)), h = num(m.group(2)), min = num(m.group(3));
			long total = ((d * 24 + h) * 60 + min) * 60_000L;
			if (total > best) best = total;
		}
		return best;
	}

	private static long num(String s) {
		return s == null ? 0 : Long.parseLong(s);
	}

	private static String cleanName(String name) {
		return name.replaceAll("^[▶◆✦\\s]+", "").trim();
	}

	/** The soonest upcoming events, nearest first. Menu times win over the computed seasonal ones. */
	public static List<Upcoming> upcoming(int limit) {
		long now = System.currentTimeMillis();
		Map<String, Long> all = new LinkedHashMap<>();
		int year = SkyblockTime.now().year();
		for (Fixed f : FIXED) {
			// Still counts while it's on: an event that started but hasn't ended shows as happening now.
			long since = now - durationOf(f.name());
			long t = SkyblockTime.realMillisOf(year - 1, f.month(), f.day());
			for (int y = year; t <= since && y <= year + 1; y++) t = SkyblockTime.realMillisOf(y, f.month(), f.day());
			all.merge(f.name(), t, Math::min);
		}
		for (Upcoming u : recurring(now)) all.merge(u.name(), u.atRealMs(), Math::min);
		for (Map.Entry<String, Long> e : fromMenu.entrySet()) {
			if (e.getValue() > now) all.put(e.getKey(), e.getValue());
		}
		List<Upcoming> out = new ArrayList<>();
		all.forEach((n, t) -> out.add(new Upcoming(n, t)));
		out.sort((a, b) -> Long.compare(a.atRealMs(), b.atRealMs()));
		return out.size() > limit ? out.subList(0, limit) : out;
	}

	/**
	 * The hourly and recurring events Hypixel's calendar leaves out (Dark Auction, Jacob's Farming Contest, Cult of
	 * the Fallen Star): the one happening now, else the next one. Soonest first. Public for the self-test.
	 */
	public static List<Upcoming> recurring(long now) {
		List<Upcoming> out = new ArrayList<>(List.of(
				new Upcoming("Dark Auction", nextAtMinute(now - durationOf("Dark Auction"), 55)),
				new Upcoming("Jacob's Farming Contest", nextAtMinute(now - durationOf("Jacob's Farming Contest"), 15)),
				new Upcoming("Cult of the Fallen Star", nextStarCult(now - durationOf("Cult of the Fallen Star")))));
		out.sort((a, b) -> Long.compare(a.atRealMs(), b.atRealMs()));
		return out;
	}

	/**
	 * "3:55 PM – 4:00 PM" in your own time zone (24h if the HUD clock is set to it). The weekday is added when the
	 * event doesn't start and end on the same day; events we don't know the length of show only their start.
	 */
	public static String range(Upcoming u, boolean h24, java.time.ZoneId zone) {
		java.time.format.DateTimeFormatter time = java.time.format.DateTimeFormatter.ofPattern(h24 ? "HH:mm" : "h:mm a", Locale.ROOT).withZone(zone);
		java.time.format.DateTimeFormatter dayTime = java.time.format.DateTimeFormatter.ofPattern(h24 ? "EEE HH:mm" : "EEE h:mm a", Locale.ROOT).withZone(zone);
		java.time.Instant a = java.time.Instant.ofEpochMilli(u.atRealMs()), b = java.time.Instant.ofEpochMilli(u.endRealMs());
		if (!u.hasEnd()) return time.format(a);
		boolean sameDay = a.atZone(zone).toLocalDate().equals(b.atZone(zone).toLocalDate());
		boolean today = a.atZone(zone).toLocalDate().equals(java.time.LocalDate.now(zone));
		if (sameDay) return (today ? "" : dayTime.format(a).substring(0, 4)) + time.format(a) + " – " + time.format(b);
		return dayTime.format(a) + " – " + dayTime.format(b);
	}

	/** {@link #range} with the player's clock setting and time zone. */
	public static String range(Upcoming u) {
		return range(u, SkyToolsConfig.get().hud.clock24h, java.time.ZoneId.systemDefault());
	}

	/** The next real time the clock shows this minute past the hour (Dark Auction :55, Jacob's :15). Public for the self-test. */
	public static long nextAtMinute(long now, int minute) {
		java.time.ZonedDateTime t = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneOffset.UTC)
				.withMinute(minute).withSecond(0).withNano(0);
		if (!t.toInstant().isAfter(java.time.Instant.ofEpochMilli(now))) t = t.plusHours(1);
		return t.toInstant().toEpochMilli();
	}

	/** The Cult of the Fallen Star meets on the 7th, 14th, 21st and 28th of every SkyBlock month. Public for the self-test. */
	public static long nextStarCult(long now) {
		SkyblockTime.Date d = SkyblockTime.at(now);
		for (int m = 0; m < 2; m++) {
			int month = (d.month() + m) % 12, year = d.year() + (d.month() + m) / 12;
			for (int day : new int[]{7, 14, 21, 28}) {
				long t = SkyblockTime.realMillisOf(year, month, day);
				if (t > now) return t;
			}
		}
		return now + SkyblockTime.MONTH_MS;
	}

	public static boolean hasMenuData() {
		return !fromMenu.isEmpty();
	}

	/** Every event you can pick reminders for, the most frequent first. */
	public static List<String> pickable() {
		List<String> out = new ArrayList<>(List.of("Dark Auction", "Jacob's Farming Contest", "Cult of the Fallen Star"));
		for (Fixed f : FIXED) if (!out.contains(f.name())) out.add(f.name());
		out.add(OTHERS);
		return out;
	}

	/** Whether you want a reminder for this event: your pick, else all but the hourly ones. Public for the self-test. */
	public static boolean reminds(SkyToolsConfig c, String event) {
		String key = pickable().contains(event) ? event : OTHERS;
		Boolean pick = c.misc.eventReminderPicks.get(key);
		return pick != null ? pick : !HOURLY.contains(key);
	}

	public static void setReminds(SkyToolsConfig c, String event, boolean on) {
		c.misc.eventReminderPicks.put(event, on);
	}

	/**
	 * Whether it's time to remind you of an event starting at {@code start}. Times read from Hypixel's menu are
	 * rounded, so a start that moved by a few minutes is still the same event. Public for the self-test.
	 */
	public static boolean due(long now, long start, int minutes, Long remindedOf) {
		long in = start - now;
		return in > 0 && in <= minutes * 60_000L && (remindedOf == null || Math.abs(start - remindedOf) > 10 * 60_000L);
	}

	public static void tick() {
		if (!SkyToolsConfig.get().misc.eventReminders || !SkyblockState.inSkyblock()) return;
		SkyToolsConfig c = SkyToolsConfig.get();
		long now = System.currentTimeMillis();
		if (now - lastCheck < 1000) return;
		lastCheck = now;
		for (Upcoming u : upcoming(Integer.MAX_VALUE)) {
			if (!due(now, u.atRealMs(), c.misc.eventReminderMinutes, reminded.get(u.name())) || !reminds(c, u.name())) continue;
			// in the Garden, Jacob's contests have their own reminder with the crops
			if (u.name().equals("Jacob's Farming Contest") && c.farming.jacobReminder && com.sbrat.feature.farming.Garden.inGarden()) continue;
			reminded.put(u.name(), u.atRealMs());
			long minutes = Math.max(1, Math.round((u.atRealMs() - now) / 60_000.0));
			String when = "starts in " + minutes + (minutes == 1 ? " minute" : " minutes");
			Notify.chat(Component.literal(u.name()).withStyle(ChatFormatting.AQUA)
					.append(Component.literal(" " + when).withStyle(ChatFormatting.YELLOW)));
			if (c.misc.eventReminderTitle && !SkyblockState.inDungeon()) {
				Notify.title(Component.literal(u.name()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
						Component.literal(when).withStyle(ChatFormatting.GRAY), 50);
			}
			Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 1.2f);
		}
	}

	private static long lastCheck;
}
