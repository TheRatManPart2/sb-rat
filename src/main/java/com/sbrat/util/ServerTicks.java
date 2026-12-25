package com.sbrat.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Counts the server's own ticks, for timers that have to slow down when the server lags. Hypixel sends one ping packet
 * per tick; on a server that sends none, the game's own ticks are counted instead.
 */
public final class ServerTicks {
	private static ClientLevel level;
	private static boolean heard;
	private static int lastId;
	private static long count;

	private ServerTicks() {}

	/** Only ever goes up. Compare two values to see how many ticks passed. */
	public static long now() {
		return count;
	}

	/** From the ping packet, on the game thread. The same one can arrive twice. */
	public static void onPing(int id) {
		if (heard && id == lastId) return;
		heard = true;
		lastId = id;
		count++;
	}

	public static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			heard = false;
		}
		if (!heard) count++;
	}
}
