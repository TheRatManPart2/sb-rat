package com.sbrat.feature.calendar;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** HUD box: the current SkyBlock date/time and the next few events. */
public final class EventsHud extends HudWidget {
	public EventsHud() {
		super("calendar", "Calendar & events", 4, 230);
	}

	public static void init() {
		HudManager.add(new EventsHud());
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.events;
	}

	@Override
	public List<Component> lines() {
		SkyblockTime.Date date = SkyblockTime.now();
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(date.dateString()).withStyle(ChatFormatting.AQUA)
				.append(Component.literal(" " + date.timeString()).withStyle(ChatFormatting.GRAY)));
		long now = System.currentTimeMillis();
		for (CalendarEvents.Upcoming u : CalendarEvents.upcoming(4)) {
			String when = u.ongoing(now) ? "now" : SkyblockTime.durationShort(u.atRealMs() - now);
			out.add(Component.literal(u.name()).withStyle(ChatFormatting.WHITE)
					.append(Component.literal(" " + when).withStyle(u.ongoing(now) ? ChatFormatting.GREEN : ChatFormatting.YELLOW))
					.append(Component.literal(" " + CalendarEvents.range(u)).withStyle(ChatFormatting.DARK_GRAY)));
		}
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(
				Component.literal("Late Summer 15th, Year 300").withStyle(ChatFormatting.AQUA),
				Component.literal("Traveling Zoo").withStyle(ChatFormatting.WHITE)
						.append(Component.literal(" 2d 3h").withStyle(ChatFormatting.YELLOW))
						.append(Component.literal(" Sat 3:00 PM – Sat 4:00 PM").withStyle(ChatFormatting.DARK_GRAY)),
				Component.literal("New Year Celebration").withStyle(ChatFormatting.WHITE)
						.append(Component.literal(" 4d 1h").withStyle(ChatFormatting.YELLOW))
						.append(Component.literal(" Sun 6:20 PM – Sun 7:20 PM").withStyle(ChatFormatting.DARK_GRAY)));
	}
}
