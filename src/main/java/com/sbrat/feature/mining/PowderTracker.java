package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.Locraw;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Mining powder: how much Mithril, Gemstone and Glacite powder you have, gained this session and per hour. */
public final class PowderTracker extends HudWidget {
	public static final Pattern POWDER = Pattern.compile("^\\s*(Mithril|Gemstone|Glacite)(?: Powder)?: ([\\d,]+)\\s*$");
	private static final Set<String> MINES = Set.of("mining_3", "crystal_hollows", "mineshaft");
	private static final Map<String, Integer> PURPLE = Map.of("Mithril", 0x55FF55, "Gemstone", 0xFF55FF, "Glacite", 0x55FFFF);

	private record Track(long firstAt, double first, long lastChangeAt, double now) {}

	private static final Map<String, Track> tracks = new LinkedHashMap<>();

	public PowderTracker() {
		super("powder", "Powder tracker", 4, 229);
	}

	public static void init() {
		HudManager.add(new PowderTracker());
	}

	static boolean inMines() {
		return SkyblockState.inSkyblock() && MINES.contains(Locraw.mode().toLowerCase(Locale.ROOT));
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 20 != 0 || !inMines()) return;
		read(SkyblockState.tabLines(), System.currentTimeMillis());
	}

	/** Reads "Mithril: 1,234" style tab lines. Public for the self-test. */
	public static void read(List<String> tab, long now) {
		for (String line : tab) {
			Matcher m = POWDER.matcher(line);
			if (!m.matches()) continue;
			double v = Numbers.parse(m.group(2));
			if (Double.isNaN(v)) continue;
			Track t = tracks.get(m.group(1));
			if (t == null || v < t.now()) tracks.put(m.group(1), new Track(now, v, now, v)); // first seen, or powder was spent
			else if (v != t.now()) tracks.put(m.group(1), new Track(t.firstAt(), t.first(), now, v));
		}
	}

	/** {@link #miningEvent}, for the HUD and the waypoints. */
	static final com.sbrat.util.FromLines<String> EVENT = new com.sbrat.util.FromLines<>(PowderTracker::miningEvent);

	/** The current mining event from the tab list ("Goblin Raid (ends in 27h)"), or "". Public for the self-test. */
	public static String miningEvent(List<String> tab) {
		String name = "", ends = "";
		for (String raw : tab) {
			String l = raw.trim();
			if (l.startsWith("Event: ")) name = l.substring(7).trim();
			else if (l.startsWith("Ends In: ") && !name.isEmpty()) ends = l.substring(9).trim();
		}
		if (name.isEmpty()) return "";
		String pretty = name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT);
		return ends.isEmpty() ? pretty : pretty + " (ends in " + ends + ")";
	}

	/** Powder gained since first seen, for the self-test. */
	public static double gained(String type) {
		Track t = tracks.get(type);
		return t == null ? 0 : t.now() - t.first();
	}

	public static void clear() {
		tracks.clear();
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().mining.powderTracker;
	}

	@Override
	public boolean visible() {
		return inMines() && !tracks.isEmpty();
	}

	@Override
	public List<Component> lines() {
		List<Component> out = new ArrayList<>();
		out.add(title("Powder", ChatFormatting.DARK_PURPLE));
		long now = System.currentTimeMillis();
		for (Map.Entry<String, Track> e : tracks.entrySet()) {
			Track t = e.getValue();
			double gained = t.now() - t.first();
			long span = Math.max(60_000L, t.lastChangeAt() - t.firstAt());
			int color = PURPLE.getOrDefault(e.getKey(), 0xFFFFFF);
			var line = Component.literal(e.getKey() + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(Numbers.coins(t.now())).withStyle(s -> s.withColor(color)));
			if (gained > 0) {
				line.append(Component.literal("  +" + Numbers.coins(gained)).withStyle(ChatFormatting.GREEN));
				if (now - t.firstAt() > 60_000) line.append(Component.literal("  " + Numbers.coins(gained * 3_600_000.0 / span) + "/h").withStyle(ChatFormatting.YELLOW));
			}
			out.add(line);
		}
		String event = EVENT.of(SkyblockState.tabLines());
		if (!event.isEmpty()) out.add(Component.literal("Event: ").withStyle(ChatFormatting.GRAY).append(Component.literal(event).withStyle(ChatFormatting.GOLD)));
		if (MiningAlerts.worms() > 0 && Locraw.mode().equalsIgnoreCase("crystal_hollows")) {
			long s = MiningAlerts.secondsSinceWorm();
			out.add(Component.literal("Worms: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(MiningAlerts.worms())).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(s >= 0 ? "  last " + (s < 60 ? s + "s" : s / 60 + "m") + " ago" : "").withStyle(ChatFormatting.DARK_GRAY)));
		}
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(title("Powder", ChatFormatting.DARK_PURPLE),
				Component.literal("Mithril: ").withStyle(ChatFormatting.GRAY).append(Component.literal("2.4M").withStyle(ChatFormatting.GREEN))
						.append(Component.literal("  +38.2K  95.5K/h").withStyle(ChatFormatting.YELLOW)),
				Component.literal("Gemstone: ").withStyle(ChatFormatting.GRAY).append(Component.literal("1.1M").withStyle(ChatFormatting.LIGHT_PURPLE)));
	}
}
