package com.sbrat.feature.foraging;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Foraging HUD: trees felled this session, trees per hour, the last tree and your last sweep. */
public final class Foraging extends HudWidget {
	public static final Pattern TIMBER = Pattern.compile("^TIMBER! You felled the entire (.+?) Tree!");
	public static final Pattern SWEEP = Pattern.compile("^Sweep Details: ([\\d,.]+)\\S* Sweep");

	private static int trees;
	private static long firstAt, lastAt;
	private static String lastTree = "";
	private static String lastSweep = "";

	public Foraging() {
		super("foraging", "Foraging", 4, 156);
	}

	public static void init() {
		HudManager.add(new Foraging());
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	public static void onChat(String plain) {
		Matcher t = TIMBER.matcher(plain);
		if (t.find()) {
			long now = System.currentTimeMillis();
			if (firstAt == 0) firstAt = now;
			lastAt = now;
			trees++;
			lastTree = t.group(1);
			return;
		}
		Matcher s = SWEEP.matcher(plain);
		if (s.find()) lastSweep = s.group(1);
	}

	public static int trees() { return trees; }

	/** /sbr reset foraging: starts the trees-per-hour count over. */
	public static void reset() {
		trees = 0;
		firstAt = 0;
		lastAt = 0;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().foraging.hud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && trees > 0 && System.currentTimeMillis() - lastAt < 10 * 60_000;
	}

	@Override
	public List<Component> lines() {
		return build(trees, lastAt - firstAt, lastTree, lastSweep);
	}

	@Override
	public List<Component> exampleLines() {
		return build(42, 20 * 60_000L, "Fig", "128.5");
	}

	static List<Component> build(int trees, long spanMs, String last, String sweep) {
		List<Component> out = new ArrayList<>();
		out.add(title("Foraging", ChatFormatting.DARK_GREEN));
		out.add(Component.literal("Trees: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(trees)).withStyle(ChatFormatting.WHITE)));
		if (spanMs > 60_000) {
			out.add(Component.literal("Per hour: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.format(Locale.ROOT, "%.0f", trees / (spanMs / 3_600_000.0))).withStyle(ChatFormatting.GREEN)));
		}
		if (!last.isEmpty()) out.add(Component.literal("Last: ").withStyle(ChatFormatting.GRAY).append(Component.literal(last + " Tree").withStyle(ChatFormatting.WHITE)));
		if (!sweep.isEmpty()) out.add(Component.literal("Sweep: ").withStyle(ChatFormatting.GRAY).append(Component.literal(sweep).withStyle(ChatFormatting.AQUA)));
		return out;
	}
}
