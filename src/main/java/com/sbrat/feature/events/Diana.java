package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Diana's Mythological Ritual: counts burrows, every mythological mob you dig out, coins, and how many mobs
 * since your last Minos Inquisitor — with a big alert when you dig one out.
 */
public final class Diana extends HudWidget {
	public static final Pattern DUG = Pattern.compile("^[A-Za-z' ]+! You dug out (?:an? )?(.+?)!$");
	public static final Pattern COINS = Pattern.compile("^[A-Za-z' ]+! You dug out ([\\d,]+) coins!$");
	public static final Pattern BURROW = Pattern.compile("(?i)griffin burrow.*\\((\\d+)/\\d+\\)");
	public static final Set<String> MOBS = Set.of("Minos Hunter", "Siamese Lynxes", "Siamese Lynx", "Minotaur", "Gaia Construct",
			"Minos Champion", "Minos Inquisitor", "Sphinx", "Manticore", "King Minos", "Harpy");

	private static final Map<String, Integer> mobs = new LinkedHashMap<>();
	private static int burrows, sinceInquisitor;
	private static double coins;

	public Diana() {
		super("diana", "Diana", 4, 120);
	}

	public static void init() {
		HudManager.add(new Diana());
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	public static void onChat(String plain) {
		if (plain.contains(": ")) return; // not a player's message
		Matcher c = COINS.matcher(plain);
		if (c.matches()) {
			coins += Numbers.parse(c.group(1));
			return;
		}
		Matcher b = BURROW.matcher(plain);
		if (b.find()) {
			burrows++;
			return;
		}
		Matcher m = DUG.matcher(plain);
		if (!m.matches() || !MOBS.contains(m.group(1))) return;
		String mob = m.group(1).equals("Siamese Lynx") ? "Siamese Lynxes" : m.group(1);
		mobs.merge(mob, 1, Integer::sum);
		if (mob.equals("Minos Inquisitor")) {
			int since = sinceInquisitor;
			sinceInquisitor = 0;
			if (SkyToolsConfig.get().misc.inquisitorAlert) {
				Notify.title(Component.literal("INQUISITOR!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
						Component.literal("after " + since + " mobs").withStyle(ChatFormatting.GRAY), 60);
				Notify.ping();
			}
			if (SkyToolsConfig.get().misc.inquisitorShare) {
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					var p = mc.player.blockPosition();
					mc.player.connection.sendCommand("pc x: " + p.getX() + ", y: " + p.getY() + ", z: " + p.getZ() + " | Minos Inquisitor");
				}
			}
		} else {
			sinceInquisitor++;
		}
	}

	public static int count(String mob) { return mobs.getOrDefault(mob, 0); }

	public static int burrows() { return burrows; }

	public static int sinceInquisitor() { return sinceInquisitor; }

	public static void clear() {
		mobs.clear();
		burrows = 0;
		sinceInquisitor = 0;
		coins = 0;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().misc.dianaTracker;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && (burrows > 0 || !mobs.isEmpty());
	}

	@Override
	public List<Component> lines() {
		return build(burrows, mobs, sinceInquisitor, coins);
	}

	@Override
	public List<Component> exampleLines() {
		Map<String, Integer> m = new LinkedHashMap<>();
		m.put("Minos Champion", 4);
		m.put("Minos Inquisitor", 1);
		return build(37, m, 12, 840_000);
	}

	static List<Component> build(int burrows, Map<String, Integer> mobs, int since, double coins) {
		List<Component> out = new ArrayList<>();
		out.add(title("Diana", ChatFormatting.GOLD));
		out.add(Component.literal("Burrows: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(burrows)).withStyle(ChatFormatting.WHITE)));
		for (Map.Entry<String, Integer> e : mobs.entrySet()) {
			boolean inq = e.getKey().equals("Minos Inquisitor");
			out.add(Component.literal(e.getKey() + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.valueOf(e.getValue())).withStyle(inq ? ChatFormatting.GOLD : ChatFormatting.WHITE)));
		}
		out.add(Component.literal("Since Inquisitor: ").withStyle(ChatFormatting.GRAY).append(Component.literal(since + " mobs").withStyle(ChatFormatting.YELLOW)));
		if (coins > 0) out.add(Component.literal("Coins: ").withStyle(ChatFormatting.GRAY).append(Component.literal(Numbers.coins(coins)).withStyle(ChatFormatting.GOLD)));
		return out;
	}
}
