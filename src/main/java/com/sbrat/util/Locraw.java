package com.sbrat.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.core.ChatBus;
import net.minecraft.client.Minecraft;

/**
 * Hypixel's internal name for the island you're on ("hub", "mining_3", "winter"...), from its /locraw
 * reply. Asked a few seconds after each server change (like other SkyBlock mods do), and the reply
 * is kept out of chat. If you type /locraw yourself, you still see it.
 */
public final class Locraw {
	private static volatile String mode = "";
	private static volatile String map = "";
	private static String askedFor = "";
	private static String seenServer = "";
	private static long serverSeenAt;
	private static long hideUntil, askedAt;
	private static boolean retried;

	private Locraw() {}

	/** e.g. "hub", "mining_3", "winter"; empty until known. */
	public static String mode() { return mode; }
	/** e.g. "Hub", "Dwarven Mines", "Jerry's Workshop". */
	public static String map() { return map; }

	public static void init() {
		ChatBus.onChat((message, plain) -> read(plain));
		ChatBus.filter((message, plain) -> System.currentTimeMillis() < hideUntil && plain.trim().startsWith("{\"server\""));
	}

	public static void tick(Minecraft mc) {
		if (!SkyblockState.inSkyblock() || mc.getConnection() == null) return;
		String server = SkyblockState.serverId();
		if (server.isEmpty()) return;
		long now = System.currentTimeMillis();
		if (!server.equals(seenServer)) {
			seenServer = server;
			serverSeenAt = now;
			mode = "";
			map = "";
		}
		// wait a moment after joining so the server is ready, then ask
		if (!server.equals(askedFor) && now - serverSeenAt > 2500) {
			askedFor = server;
			askedAt = now;
			retried = false;
			hideUntil = now + 5000;
			mc.getConnection().sendCommand("locraw");
		} else if (server.equals(askedFor) && mode.isEmpty() && !retried && now - askedAt > 15_000) {
			// the reply got lost: one more try, or everything tied to an island stays off until the next one
			retried = true;
			hideUntil = now + 5000;
			mc.getConnection().sendCommand("locraw");
		}
	}

	/** Reads a /locraw reply. Public for the self-test. */
	public static void read(String plain) {
		String t = plain.trim();
		if (!t.startsWith("{") || !t.contains("\"gametype\"")) return;
		try {
			JsonObject o = JsonParser.parseString(t).getAsJsonObject();
			if (!"SKYBLOCK".equals(str(o, "gametype"))) return;
			mode = str(o, "mode");
			map = str(o, "map");
		} catch (RuntimeException ignored) {
			// not a locraw reply after all
		}
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
	}
}
