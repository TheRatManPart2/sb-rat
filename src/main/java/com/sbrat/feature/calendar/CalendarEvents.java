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
	public record Upcoming(String name, long atRealMs) {}

	/** Seasonal events on a fixed calendar date each year (name, month 0-11, day). */
	private record Fixed(String name, int month, int day) {}

	private static final List<Fixed> FIXED = List.of(
			new Fixed("New Year Celebration", 11, 29),
			new Fixed("Traveling Zoo", 3, 1),
			new Fixed("Traveling Zoo", 9, 1),
			new Fixed("Hoppity's Hunt", 0, 1));

	private static final Pattern DURATION = Pattern.compile("(?:(\\d+)\\s*d)?\\s*(?:(\\d+)\\s*h)?\\s*(?:(\\d+)\\s*m)?");

	/** Event name -> real start time, read from the Calendar menu. */
	private static final Map<String, Long> fromMenu = new ConcurrentHashMap<>();
	private static final java.util.Set<String> reminded = ConcurrentHashMap.newKeySet();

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
			long t = SkyblockTime.realMillisOf(year, f.month(), f.day());
			if (t <= now) t = SkyblockTime.realMillisOf(year + 1, f.month(), f.day());
			all.merge(f.name(), t, Math::min);
		}
		for (Map.Entry<String, Long> e : fromMenu.entrySet()) {
			if (e.getValue() > now) all.put(e.getKey(), e.getValue());
		}
		List<Upcoming> out = new ArrayList<>();
		all.forEach((n, t) -> out.add(new Upcoming(n, t)));
		out.sort((a, b) -> Long.compare(a.atRealMs(), b.atRealMs()));
		return out.size() > limit ? out.subList(0, limit) : out;
	}

	public static boolean hasMenuData() {
		return !fromMenu.isEmpty();
	}

	public static void tick() {
		if (!SkyToolsConfig.get().misc.eventReminders || !SkyblockState.inSkyblock()) return;
		long now = System.currentTimeMillis();
		long window = 5 * 60_000L;
		for (Upcoming u : upcoming(12)) {
			long in = u.atRealMs() - now;
			if (in <= 0 || in > window) continue;
			if (reminded.add(u.name() + "@" + (u.atRealMs() / 60_000L))) {
				Notify.chat(Component.literal(u.name()).withStyle(ChatFormatting.AQUA)
						.append(Component.literal(" starts in " + SkyblockTime.durationShort(in)).withStyle(ChatFormatting.YELLOW)));
				Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 1.2f);
			}
		}
	}
}
