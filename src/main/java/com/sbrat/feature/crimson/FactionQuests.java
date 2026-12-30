package com.sbrat.feature.crimson;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Crimson Isle: your daily faction quests (from the tab list) on the HUD, done ones ticked green. */
public final class FactionQuests extends HudWidget {
	public static final Pattern QUEST = Pattern.compile("^\\s*([✖✔]) (.+?)(?: x(\\d+))?$");

	public record Quest(String name, int amount, boolean done) {}

	public FactionQuests() {
		super("faction_quests", "Faction quests", 4, 191);
	}

	public static void init() {
		HudManager.add(new FactionQuests());
	}

	/** The quests listed under "Faction Quests:" in the tab list. Public for the self-test. */
	public static List<Quest> parse(List<String> tab) {
		List<Quest> out = new ArrayList<>();
		boolean in = false;
		for (String line : tab) {
			if (line.trim().equals("Faction Quests:")) {
				in = true;
				continue;
			}
			if (!in) continue;
			Matcher m = QUEST.matcher(line);
			if (!m.matches()) break;
			out.add(new Quest(m.group(2).trim(), m.group(3) == null ? 1 : Integer.parseInt(m.group(3)), m.group(1).equals("✔")));
		}
		return out;
	}

	private static final com.sbrat.util.FromLines<List<Quest>> SHOWN = new com.sbrat.util.FromLines<>(FactionQuests::parse);

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().crimson.factionQuests;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("crimson_isle") && !SHOWN.of(SkyblockState.tabLines()).isEmpty();
	}

	@Override
	public List<Component> lines() {
		return build(SHOWN.of(SkyblockState.tabLines()));
	}

	@Override
	public List<Component> exampleLines() {
		return build(List.of(new Quest("Kill Ashfang", 1, true), new Quest("Catch Lava Horse", 2, false)));
	}

	static List<Component> build(List<Quest> quests) {
		List<Component> out = new ArrayList<>();
		long done = quests.stream().filter(Quest::done).count();
		out.add(title("Faction quests " + done + "/" + quests.size(), ChatFormatting.GOLD));
		for (Quest q : quests) {
			out.add(Component.literal(q.done() ? "✔ " : "✖ ").withStyle(q.done() ? ChatFormatting.GREEN : ChatFormatting.RED)
					.append(Component.literal(q.name() + (q.amount() > 1 ? " ×" + q.amount() : "")).withStyle(q.done() ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE)));
		}
		return out;
	}
}
