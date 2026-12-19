package com.sbrat.feature.calendar;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel's /calendar leaves out the events that come round every hour or every few days (Dark Auction, Jacob's
 * Farming Contest, Cult of the Fallen Star). Instead of a box beside it, SB-Rat puts them inside the calendar
 * itself so it still looks exactly like Hypixel's:
 * <ul>
 *   <li>In the full calendar each one takes an empty glass-pane slot on the bottom row, with its own icon and a
 *   Hypixel-style tooltip: how long until it starts (or that it's on now), and its start – end time.</li>
 *   <li>In a month's view, each day's tooltip lists the extra events that fall on it with their SkyBlock
 *   "start-end" times, written the same way Hypixel writes its own ("9:00 pm-3:00 am: Dark Auction").</li>
 * </ul>
 */
public final class CalendarMenuExtras {
	private static final Pattern MONTH_VIEW = Pattern.compile("^((?:Early |Late )?(?:Spring|Summer|Autumn|Winter)), Year (\\d+)$");
	private static final Pattern DAY = Pattern.compile("^Day (\\d+)$");
	private static final Pattern YEAR_VIEW = Pattern.compile("^(?:SkyBlock )?Year \\d+$");
	private static final String MAIN = "Calendar and Events";
	private static final String CULT = "Cult of the Fallen Star";

	/** Slot index -> the event drawn in it, for the calendar that's open now. */
	private static final Map<Integer, CalendarEvents.Upcoming> placed = new LinkedHashMap<>();
	private static AbstractContainerScreen<?> placedOn;

	private CalendarMenuExtras() {}

	private static boolean on() {
		return SkyToolsConfig.get().misc.calendarExtras && SkyblockState.inSkyblock();
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			if (!fullCalendar(Text.strip(screen.getTitle()).trim())) return;
			ScreenOverlays.add(screen, (s, g, mx, my, delta) -> {
				if (on()) drawSlots(container, g, mx, my);
				else placed.clear();
			});
			ScreenEvents.remove(screen).register(s -> {
				if (placedOn == container) {
					placed.clear();
					placedOn = null;
				}
			});
		});
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!on()) return;
			var screen = Minecraft.getInstance().gui.screen();
			if (screen == null) return;
			if (screen == placedOn && screen instanceof AbstractContainerScreen<?> container) {
				Slot hovered = ((ContainerScreenAccessor) container).sbrat$hoveredSlot();
				CalendarEvents.Upcoming u = hovered == null ? null : placed.get(hovered.index);
				if (u != null && hovered.getItem() == stack) {
					lines.clear();
					lines.addAll(tooltip(u, System.currentTimeMillis()));
					return;
				}
			}
			Matcher month = MONTH_VIEW.matcher(Text.strip(screen.getTitle()).trim());
			if (!month.matches()) return;
			Matcher day = DAY.matcher(Text.strip(SkyblockItems.name(stack)).trim());
			if (!day.matches()) return;
			int m = monthIndex(month.group(1));
			if (m < 0) return;
			List<Component> extra = dayLines(Integer.parseInt(month.group(2)), m, Integer.parseInt(day.group(1)), SkyblockItems.lore(stack));
			lines.addAll(Math.min(lines.size(), 1), extra);
		});
	}

	/**
	 * The full calendar ("View Full Calendar" and the month pages), where the icons go. Not the "Calendar and Events"
	 * menu before it: icons there looked like Hypixel items that do nothing. Public for the self-test.
	 */
	public static boolean fullCalendar(String title) {
		if (title.equals(MAIN)) return false;
		return MONTH_VIEW.matcher(title).matches() || YEAR_VIEW.matcher(title).matches()
				|| title.toLowerCase(Locale.ROOT).contains("calendar");
	}

	private static int monthIndex(String name) {
		for (int i = 0; i < SkyblockTime.MONTHS.length; i++) if (SkyblockTime.MONTHS[i].equals(name)) return i;
		return -1;
	}

	/** The events shown in the calendar's empty slots, soonest first. Public for the self-test. */
	public static List<CalendarEvents.Upcoming> extras(long now) {
		return CalendarEvents.recurring(now);
	}

	// ---- main menu: icons in the empty slots ----

	private static boolean filler(ItemStack stack) {
		if (stack.isEmpty()) return false;
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("stained_glass_pane")
				&& Text.strip(SkyblockItems.name(stack)).isBlank();
	}

	/** Which container slots to use: the empty panes of the bottom row from the right, then the rows above. */
	private static List<Slot> freeSlots(AbstractContainerScreen<?> screen, int wanted) {
		List<Slot> slots = screen.getMenu().slots;
		int size = Math.max(0, slots.size() - 36);
		List<Slot> out = new ArrayList<>();
		for (int row = size / 9 - 1; row >= 0 && out.size() < wanted; row--) {
			for (int col = 8; col >= 0 && out.size() < wanted; col--) {
				Slot s = slots.get(row * 9 + col);
				if (filler(s.getItem())) out.add(s);
			}
		}
		return out;
	}

	private static ItemStack icon(String name) {
		return new ItemStack(switch (name) {
			case "Dark Auction" -> Items.WITHER_SKELETON_SKULL;
			case "Jacob's Farming Contest" -> Items.WHEAT;
			default -> Items.NETHER_STAR;
		});
	}

	private static void drawSlots(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		long now = System.currentTimeMillis();
		List<CalendarEvents.Upcoming> events = extras(now);
		List<Slot> free = freeSlots(screen, events.size());
		placed.clear();
		placedOn = screen;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (int i = 0; i < free.size(); i++) {
			Slot slot = free.get(i);
			CalendarEvents.Upcoming u = events.get(i);
			placed.put(slot.index, u);
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B); // vanilla's empty-slot grey, covering the pane
			g.item(icon(u.name()), x, y);
			if (mx >= x - 1 && mx < x + 17 && my >= y - 1 && my < y + 17) {
				g.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
				// Hypixel hides the filler pane's tooltip, so the item tooltip hook never runs: draw ours directly.
				g.setTooltipForNextFrame(Minecraft.getInstance().font,
						tooltip(u, now).stream().map(Component::getVisualOrderText).toList(), mx, my);
			}
		}
	}

	/** The tooltip of an event's slot, in Hypixel's calendar style. Public for the self-test. */
	public static List<Component> tooltip(CalendarEvents.Upcoming u, long now) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(u.name()).withStyle(ChatFormatting.GREEN));
		out.add(Component.literal(every(u.name())).withStyle(ChatFormatting.DARK_GRAY));
		out.add(Component.empty());
		if (u.ongoing(now)) {
			out.add(Component.literal("Happening now!").withStyle(ChatFormatting.GREEN));
			out.add(Component.literal("Ends in: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(SkyblockTime.durationShort(u.endRealMs() - now)).withStyle(ChatFormatting.YELLOW)));
		} else {
			out.add(Component.literal("Starts in: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(SkyblockTime.durationShort(u.atRealMs() - now)).withStyle(ChatFormatting.YELLOW)));
		}
		out.add(Component.literal("Time: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(CalendarEvents.range(u)).withStyle(ChatFormatting.YELLOW)));
		SkyblockTime.Date start = SkyblockTime.at(u.atRealMs());
		out.add(Component.literal("SkyBlock: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(start.monthName() + " " + SkyblockTime.ordinal(start.day()) + ", "
						+ sbRange(u.atRealMs(), u.endRealMs())).withStyle(ChatFormatting.AQUA)));
		out.add(Component.empty());
		out.add(Component.literal("Added by SB-Rat").withStyle(ChatFormatting.DARK_GRAY));
		return out;
	}

	private static String every(String name) {
		return switch (name) {
			case "Dark Auction" -> "Every hour at :55";
			case "Jacob's Farming Contest" -> "Every hour at :15";
			case CULT -> "7th, 14th, 21st and 28th of every month";
			default -> "";
		};
	}

	// ---- month view: extra lines in each day's tooltip ----

	/**
	 * The extra tooltip lines for one day of a month's view (year, month 0-11, day 1-31): every Dark Auction, Jacob's
	 * contest and Cult meeting that starts that day, as "start-end: name" in SkyBlock time. Events Hypixel already
	 * lists in that day's lore are skipped. Public for the self-test.
	 */
	public static List<Component> dayLines(int year, int month, int day, List<String> lore) {
		List<Component> out = new ArrayList<>();
		if (day < 1 || day > 31) return out;
		String all = String.join("\n", lore);
		long dayStart = SkyblockTime.realMillisOf(year, month, day), dayEnd = dayStart + SkyblockTime.DAY_MS;
		List<CalendarEvents.Upcoming> found = new ArrayList<>();
		if (day % 7 == 0 && day <= 28) found.add(new CalendarEvents.Upcoming(CULT, dayStart));
		addHourly(found, "Dark Auction", 55, dayStart, dayEnd);
		addHourly(found, "Jacob's Farming Contest", 15, dayStart, dayEnd);
		found.sort((a, b) -> Long.compare(a.atRealMs(), b.atRealMs()));
		for (CalendarEvents.Upcoming u : found) {
			if (all.contains(u.name())) continue;
			out.add(Component.literal(sbRange(u.atRealMs(), u.endRealMs()) + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(u.name()).withStyle(ChatFormatting.AQUA)));
		}
		return out;
	}

	private static void addHourly(List<CalendarEvents.Upcoming> into, String name, int minute, long from, long to) {
		for (long t = CalendarEvents.nextAtMinute(from - 1, minute); t < to; t += 3_600_000L) into.add(new CalendarEvents.Upcoming(name, t));
	}

	/** "9:00 pm-3:00 am", SkyBlock time, the way Hypixel writes it. Public for the self-test. */
	public static String sbRange(long startMs, long endMs) {
		String a = sbTime(startMs);
		return endMs > startMs ? a + "-" + sbTime(endMs) : a;
	}

	private static String sbTime(long ms) {
		SkyblockTime.Date d = SkyblockTime.at(ms + 1); // +1 ms so an exact boundary doesn't round down a step
		int h12 = d.hour() % 12;
		if (h12 == 0) h12 = 12;
		return String.format(Locale.ROOT, "%d:%02d %s", h12, d.minute() - d.minute() % 10, d.hour() < 12 ? "am" : "pm");
	}
}
