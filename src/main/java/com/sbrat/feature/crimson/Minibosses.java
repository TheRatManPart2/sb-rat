package com.sbrat.feature.crimson;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Crimson Isle minibosses: how long ago each one went down ("BLADESOUL DOWN!"), so you know when to head back. */
public final class Minibosses extends HudWidget {
	public static final Pattern DOWN = Pattern.compile("^(ASHFANG|BARBARIAN DUKE X|BLADESOUL|MAGE OUTLAW|MAGMA BOSS) DOWN!$");
	/** They respawn within a few minutes, so an old time says nothing any more. */
	private static final long KEEP_MS = 15 * 60_000;
	private static final Map<String, Long> downAt = new LinkedHashMap<>();
	/** The server those went down on: another one has its own minibosses. */
	private static String server = "";

	public Minibosses() {
		super("crimson_minibosses", "Crimson minibosses", 4, 156);
	}

	public static void init() {
		HudManager.add(new Minibosses());
		ChatBus.onChat((message, plain) -> {
			String name = minibossDown(plain);
			if (name == null) return;
			if (!SkyblockState.serverId().equals(server)) downAt.clear();
			server = SkyblockState.serverId();
			downAt.put(name, System.currentTimeMillis());
		});
	}

	/** "Bladesoul" for "BLADESOUL DOWN!" (centered with spaces), or null. Public for the self-test. */
	public static String minibossDown(String plain) {
		Matcher m = DOWN.matcher(plain.trim());
		if (!m.matches()) return null;
		StringBuilder out = new StringBuilder();
		for (String w : m.group(1).split(" ")) {
			if (!out.isEmpty()) out.append(' ');
			out.append(w.equals("X") ? w : w.charAt(0) + w.substring(1).toLowerCase(java.util.Locale.ROOT));
		}
		return out.toString();
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().crimson.minibossTimers;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("crimson_isle") && server.equals(SkyblockState.serverId())
				&& downAt.values().stream().anyMatch(at -> System.currentTimeMillis() - at < KEEP_MS);
	}

	@Override
	public List<Component> lines() {
		List<Component> out = new ArrayList<>();
		out.add(title("Minibosses", ChatFormatting.RED));
		long now = System.currentTimeMillis();
		for (Map.Entry<String, Long> e : downAt.entrySet()) {
			if (now - e.getValue() >= KEEP_MS) continue;
			long s = (now - e.getValue()) / 1000;
			out.add(Component.literal(e.getKey() + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal("down " + (s < 60 ? s + "s" : s / 60 + "m " + s % 60 + "s") + " ago").withStyle(ChatFormatting.WHITE)));
		}
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(title("Minibosses", ChatFormatting.RED),
				Component.literal("Bladesoul: ").withStyle(ChatFormatting.GRAY).append(Component.literal("down 1m 20s ago").withStyle(ChatFormatting.WHITE)));
	}
}
