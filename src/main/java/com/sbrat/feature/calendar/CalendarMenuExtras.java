package com.sbrat.feature.calendar;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hypixel's /calendar leaves out the events that come round every hour or every few days. While it's open,
 * a panel beside it lists them (Dark Auction, Jacob's Farming Contest, Cult of the Fallen Star) with how long
 * until each one and the time it starts; in a month's view, the days the Cult meets say so in their tooltip.
 */
public final class CalendarMenuExtras {
	private static final Pattern MONTH_VIEW = Pattern.compile("^(?:Early |Late )?(?:Spring|Summer|Autumn|Winter), Year \\d+$");
	private static final Pattern DAY = Pattern.compile("^Day (\\d+)$");
	private static final String CULT = "Cult of the Fallen Star";

	private CalendarMenuExtras() {}

	private static boolean on() {
		return SkyToolsConfig.get().misc.calendarExtras && SkyblockState.inSkyblock();
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			String title = Text.strip(screen.getTitle()).trim();
			if (!title.equals("Calendar and Events") && !MONTH_VIEW.matcher(title).matches()) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (on()) drawPanel(container, g);
			});
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!on()) return;
			var screen = Minecraft.getInstance().gui.screen();
			if (screen == null || !MONTH_VIEW.matcher(Text.strip(screen.getTitle()).trim()).matches()) return;
			Matcher day = DAY.matcher(SkyblockItems.name(stack).trim());
			if (!day.matches()) return;
			List<String> lore = SkyblockItems.lore(stack);
			Component extra = dayLine(Integer.parseInt(day.group(1)), lore);
			if (extra != null) lines.add(Math.min(lines.size(), 1), extra);
		});
	}

	/** The extra tooltip line for a day of the month view, or null (not a Cult day, or Hypixel lists it already). Public for the self-test. */
	public static Component dayLine(int day, List<String> lore) {
		if (day % 7 != 0 || day > 28) return null;
		for (String l : lore) if (l.contains(CULT)) return null;
		return Component.literal("12:00 am-6:00 am: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(CULT).withStyle(ChatFormatting.AQUA));
	}

	/** The events the panel lists, soonest first. Public for the self-test. */
	public static List<CalendarEvents.Upcoming> extras(long now) {
		List<CalendarEvents.Upcoming> out = new ArrayList<>(List.of(
				new CalendarEvents.Upcoming("Dark Auction", CalendarEvents.nextAtMinute(now, 55)),
				new CalendarEvents.Upcoming("Jacob's Farming Contest", CalendarEvents.nextAtMinute(now, 15)),
				new CalendarEvents.Upcoming(CULT, CalendarEvents.nextStarCult(now))));
		out.sort((a, b) -> Long.compare(a.atRealMs(), b.atRealMs()));
		return out;
	}

	private static void drawPanel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		Font font = Minecraft.getInstance().font;
		long now = System.currentTimeMillis();
		DateTimeFormatter clock = DateTimeFormatter.ofPattern(SkyToolsConfig.get().hud.clock24h ? "HH:mm" : "h:mm a", Locale.ROOT)
				.withZone(ZoneId.systemDefault());
		List<String> lines = new ArrayList<>();
		lines.add("§6Also coming up");
		for (CalendarEvents.Upcoming u : extras(now)) {
			lines.add("§f" + u.name());
			lines.add("§7  in §e" + SkyblockTime.durationShort(u.atRealMs() - now) + " §8(" + clock.format(Instant.ofEpochMilli(u.atRealMs())) + ")");
		}
		int width = 0;
		for (String l : lines) width = Math.max(width, font.width(l));
		var acc = (com.sbrat.mixin.ContainerScreenAccessor) screen;
		int left = acc.sbrat$left(), right = left + acc.sbrat$imageWidth();
		boolean leftSide = com.sbrat.feature.item.QuickNav.onRight() || right + 8 + width + 6 > screen.width;
		int x = leftSide ? Math.max(2, left - width - 12) : right + 8;
		int y = acc.sbrat$top();
		int ph = lines.size() * 10 + 6;
		Theme.panel(g, x - 4, y - 3, width + 8, ph, Theme.HUD_BG);
		Theme.outline(g, x - 4, y - 3, width + 8, ph, 0x1CFFFFFF);
		for (String l : lines) {
			g.text(font, l, x, y, 0xFFFFFFFF, false);
			y += 10;
		}
	}
}
