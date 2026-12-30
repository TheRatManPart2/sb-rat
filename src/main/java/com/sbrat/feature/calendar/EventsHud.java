package com.sbrat.feature.calendar;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudEditorScreen;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.feature.mining.CrystalHollowsMap;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** HUD box: the current SkyBlock date/time and the next few events. */
public final class EventsHud extends HudWidget {
	public EventsHud() {
		super("calendar", "Calendar & events", 208, 4);
	}

	/** Top-right corner, or further left where a map has that corner. */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		SkyToolsConfig c = SkyToolsConfig.get();
		boolean map = c.dungeons.dungeonMap && (SkyblockState.inDungeon() || HudEditorScreen.showing("dungeon_map"))
				|| c.mining.crystalHollowsMap && (CrystalHollowsMap.inHollows() || HudEditorScreen.showing("crystal_hollows_map"));
		return new int[]{map ? defaultX : screenW - width - 2, map ? defaultY : 2};
	}

	public static void init() {
		HudManager.add(new EventsHud());
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.events;
	}

	private List<Component> made = List.of();
	private int madeAt = -1;

	/** Nothing in here is finer than a minute, so twice a second is plenty. */
	@Override
	public List<Component> lines() {
		int now = com.sbrat.util.ClientTicks.now();
		if (madeAt < 0 || now - madeAt >= 10) {
			made = write();
			madeAt = now;
		}
		return made;
	}

	private static List<Component> write() {
		SkyblockTime.Date date = SkyblockTime.now();
		List<Component> out = new ArrayList<>();
		out.add(head(date.dateString(), date.timeString()));
		long now = System.currentTimeMillis();
		for (CalendarEvents.Upcoming u : CalendarEvents.upcoming(4)) {
			String when = u.ongoing(now) ? "now" : SkyblockTime.durationShort(u.atRealMs() - now);
			out.add(event(u.name(), CalendarEvents.range(u), when, u.ongoing(now) ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
		}
		return out;
	}

	private static Component head(String date, String time) {
		return title(date, ChatFormatting.AQUA).append(Component.literal("  " + time).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)));
	}

	/** "Traveling Zoo Sat 3:00 PM – Sat 4:00 PM   2d 3h" */
	private static Component event(String name, String range, String when, ChatFormatting color) {
		return Component.literal(name).withStyle(ChatFormatting.WHITE)
				.append(Component.literal(" " + range).withStyle(ChatFormatting.DARK_GRAY))
				.append(Component.literal("  " + when).withStyle(color));
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(
				head("Late Summer 15th, Year 300", "3:20pm"),
				event("Traveling Zoo", "Sat 3:00 PM – Sat 4:00 PM", "2d 3h", ChatFormatting.YELLOW),
				event("New Year Celebration", "Sun 6:20 PM – Sun 7:20 PM", "4d 1h", ChatFormatting.YELLOW));
	}
}
