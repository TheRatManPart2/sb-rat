package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.Numbers;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows the last skill XP gain from the action bar, your progress, and XP per hour. */
public final class SkillTracker extends HudWidget {
	private static final Pattern GAIN = Pattern.compile("\\+([\\d,.]+) ([A-Z][a-z]+(?: [A-Z][a-z]+)?) \\(([^)]+)\\)");
	private static final long WINDOW_MS = 5 * 60_000L;

	private record Gain(long at, double amount) {}

	private static String skill = "";
	private static String progress = "";
	private static double lastAmount;
	private static long lastGainAt;
	/** When the current gain was last on the action bar (Hypixel re-sends it every half second while it shows). */
	private static long lastSeenAt;
	private static final Deque<Gain> recent = new ArrayDeque<>();

	public SkillTracker() {
		super("skill_tracker", "Skill tracker", 4, 60);
	}

	public static void init() {
		ChatBus.onActionBar((message, plain) -> {
			Matcher m = GAIN.matcher(plain);
			if (!m.find()) return;
			double amount = Numbers.parse(m.group(1));
			String name = m.group(2);
			String prog = m.group(3);
			long now = System.currentTimeMillis();
			// The same gain stays on the action bar for a few seconds and is re-sent while it does: count it once.
			// (Timed from when it was last seen, not first seen, so a long-showing gain isn't counted twice.)
			if (name.equals(skill) && prog.equals(progress) && now - lastSeenAt < 1500) {
				lastSeenAt = now;
				return;
			}
			lastSeenAt = now;
			if (!name.equals(skill)) recent.clear();
			skill = name;
			progress = prog;
			lastAmount = amount;
			lastGainAt = now;
			recent.addLast(new Gain(now, amount));
		});
		HudManager.add(new SkillTracker());
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.skillTracker;
	}

	@Override
	public List<Component> lines() {
		long now = System.currentTimeMillis();
		if (skill.isEmpty() || now - lastGainAt > 3 * 60_000L) return List.of();
		while (!recent.isEmpty() && now - recent.peekFirst().at() > WINDOW_MS) recent.removeFirst();
		double sum = 0;
		for (Gain g : recent) sum += g.amount();
		long span = recent.isEmpty() ? 1 : Math.max(30_000L, now - recent.peekFirst().at());
		double perHour = sum * 3_600_000.0 / span;
		List<Component> out = new java.util.ArrayList<>(List.of(
				Component.literal(skill).withStyle(ChatFormatting.AQUA)
						.append(Component.literal(" +" + Numbers.coins(lastAmount)).withStyle(ChatFormatting.GREEN)),
				Component.literal(progress).withStyle(ChatFormatting.GRAY),
				Component.literal(Numbers.coins(perHour) + " XP/h").withStyle(ChatFormatting.YELLOW)));
		String eta = levelUpIn(progress, perHour);
		if (!eta.isEmpty()) out.add(Component.literal("Level up in " + eta).withStyle(ChatFormatting.LIGHT_PURPLE));
		return out;
	}

	/** "12m 30s" until the next level from "1,234/5,000" progress at this XP/h, or "". Public for the self-test. */
	public static String levelUpIn(String progress, double perHour) {
		int slash = progress.indexOf('/');
		if (slash < 0 || perHour <= 0) return "";
		double cur = Numbers.parse(progress.substring(0, slash).trim());
		double max = Numbers.parse(progress.substring(slash + 1).trim());
		if (Double.isNaN(cur) || Double.isNaN(max) || max <= cur) return "";
		return Numbers.duration((long) ((max - cur) / perHour * 3_600_000L));
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(Component.literal("Farming +12.5").withStyle(ChatFormatting.AQUA),
				Component.literal("45.2%").withStyle(ChatFormatting.GRAY),
				Component.literal("1.2M XP/h").withStyle(ChatFormatting.YELLOW));
	}
}
