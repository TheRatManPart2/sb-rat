package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.chat.PlayerChat;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Coordinates posted in chat, kept as a list you can manage in Tools › Waypoints.
 *
 * Smart bits: only from the chats you pick (all chat / party / guild / co-op / private), optionally only
 * when the message mentions one of your keywords; the same spot posted twice updates one entry instead
 * of stacking; each one is labelled with who posted it plus any text next to the coordinates
 * ("Bob · Inquisitor"); it's only shown on the island it was posted on; and it disappears when you get
 * there or when its time runs out.
 */
public final class ChatWaypoints {
	public enum Source {
		ALL_CHAT("All chat", 0xFFD24D),
		PARTY("Party", 0x6C8CFF),
		GUILD("Guild", 0x3DDC84),
		COOP("Co-op", 0x4FD1E0),
		PRIVATE("Private", 0xFF77E0);

		public final String label;
		public final int color;

		Source(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	public static final class Entry {
		public final int id;
		public final Source source;
		public final String island;
		public String sender;
		public String note;
		public BlockPos pos;
		public long createdAt;
		public long expiresAt;
		public boolean hidden;

		Entry(int id, Source source, String island, String sender, String note, BlockPos pos, long now, long expiresAt) {
			this.id = id;
			this.source = source;
			this.island = island;
			this.sender = sender;
			this.note = note;
			this.pos = pos;
			this.createdAt = now;
			this.expiresAt = expiresAt;
		}

		public String label() {
			return note.isEmpty() ? sender : sender + " · " + note;
		}
	}

	static final Pattern COORDS = Pattern.compile(
			"x:? ?(-?\\d{1,7})(?:\\.\\d+)?,? ?y:? ?(-?\\d{1,4})(?:\\.\\d+)?,? ?z:? ?(-?\\d{1,7})(?:\\.\\d+)?", Pattern.CASE_INSENSITIVE);
	private static final int MAX = 40;
	private static final double SAME_SPOT_SQ = 5 * 5;
	private static final double ARRIVED_SQ = 4 * 4;

	private static final List<Entry> entries = new ArrayList<>();
	private static int nextId = 1;

	private ChatWaypoints() {}

	/** Which chat a line came from, or null if it isn't a message from another player we'd use. */
	public static Source sourceOf(String plain) {
		if (plain.startsWith("Party > ")) return Source.PARTY;
		if (plain.startsWith("Guild > ") || plain.startsWith("Officer > ")) return Source.GUILD;
		if (plain.startsWith("Co-op > ")) return Source.COOP;
		if (plain.startsWith("From ")) return Source.PRIVATE;
		if (plain.startsWith("To ")) return null; // your own private message
		return Source.ALL_CHAT;
	}

	public static boolean allowed(Source s) {
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		return switch (s) {
			case ALL_CHAT -> c.chatWaypointsFromAll;
			case PARTY -> c.chatWaypointsFromParty;
			case GUILD -> c.chatWaypointsFromGuild;
			case COOP -> c.chatWaypointsFromCoop;
			case PRIVATE -> c.chatWaypointsFromPrivate;
		};
	}

	public static void setAllowed(Source s, boolean on) {
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		switch (s) {
			case ALL_CHAT -> c.chatWaypointsFromAll = on;
			case PARTY -> c.chatWaypointsFromParty = on;
			case GUILD -> c.chatWaypointsFromGuild = on;
			case COOP -> c.chatWaypointsFromCoop = on;
			case PRIVATE -> c.chatWaypointsFromPrivate = on;
		}
	}

	/** Looks at a chat line and adds (or refreshes) a waypoint if it qualifies. Returns it, or null. */
	public static Entry onChat(String plain) {
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		if (!c.coordsToWaypoint) return null;
		Source source = sourceOf(plain);
		if (source == null || !allowed(source)) return null;
		String sender = PlayerChat.sender(plain);
		if (sender.isEmpty() || isMe(sender)) return null;
		String body = plain.substring(plain.indexOf(": ") + 2);
		Matcher m = COORDS.matcher(body);
		if (!m.find()) return null;
		if (!mentionsKeyword(body, c.chatWaypointKeywords)) return null;

		BlockPos pos;
		try {
			pos = new BlockPos(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
		} catch (NumberFormatException e) {
			return null;
		}
		String note = note(body.substring(0, m.start()), body.substring(m.end()));
		String island = SkyblockState.area();
		long now = System.currentTimeMillis();
		long expires = now + Math.max(10, c.coordsWaypointSeconds) * 1000L;

		for (Entry e : entries) {
			if (e.island.equalsIgnoreCase(island) && e.pos.distSqr(pos) <= SAME_SPOT_SQ) {
				e.sender = sender;
				if (!note.isEmpty()) e.note = note;
				e.pos = pos;
				e.createdAt = now;
				e.expiresAt = expires;
				e.hidden = false;
				return e;
			}
		}
		Entry e = new Entry(nextId++, source, island, sender, note, pos, now, expires);
		entries.add(e);
		while (entries.size() > MAX) entries.remove(0);
		return e;
	}

	private static boolean isMe(String sender) {
		var player = Minecraft.getInstance().player;
		return player != null && player.getGameProfile().name().equalsIgnoreCase(sender);
	}

	/** True when there are no keywords, or the message contains one of them (any case). */
	public static boolean mentionsKeyword(String body, List<String> keywords) {
		boolean any = false;
		String text = body.toLowerCase(Locale.ROOT);
		for (String k : keywords) {
			if (k == null || k.isBlank()) continue;
			any = true;
			if (text.contains(k.trim().toLowerCase(Locale.ROOT))) return true;
		}
		return !any;
	}

	/** The text around the coordinates ("Inquisitor here!"), tidied and kept short. */
	static String note(String before, String after) {
		String a = tidy(after);
		String b = tidy(before).replaceAll("(?i)\\s*(?:at|@|here)$", "");
		String n = !a.isEmpty() ? a : b;
		return n.length() > 28 ? n.substring(0, 27).trim() + "…" : n;
	}

	private static String tidy(String s) {
		return s.replaceAll("^[\\s|,:;\\-–—>]+", "").replaceAll("[\\s|,:;\\-–—<]+$", "").trim();
	}

	/** Current chat waypoints, newest last (expired ones dropped). */
	public static List<Entry> all() {
		prune();
		return List.copyOf(entries);
	}

	public static void remove(int id) {
		entries.removeIf(e -> e.id == id);
	}

	public static void clear() {
		entries.clear();
	}

	public static void toggleHidden(int id) {
		for (Entry e : entries) if (e.id == id) e.hidden = !e.hidden;
	}

	/** Keeps a chat waypoint for good, as a saved waypoint on the current island. */
	public static void save(int id) {
		for (Entry e : List.copyOf(entries)) {
			if (e.id != id) continue;
			Waypoints.add(e.label(), e.pos, e.source.color);
			entries.remove(e);
			return;
		}
	}

	private static void prune() {
		long now = System.currentTimeMillis();
		entries.removeIf(e -> e.expiresAt < now);
	}

	/** True if this waypoint belongs on the island you're on. */
	public static boolean onThisIsland(Entry e) {
		return !SkyToolsConfig.get().chat.chatWaypointsSameIsland || e.island.isEmpty()
				|| SkyblockState.area().isEmpty() || e.island.equalsIgnoreCase(SkyblockState.area());
	}

	public static void tick(Minecraft mc) {
		if (entries.isEmpty() || mc.player == null) return;
		prune();
		SkyToolsConfig cfg = SkyToolsConfig.get();
		if (!cfg.misc.waypoints) return;
		Vec3 me = mc.player.position();
		long now = System.currentTimeMillis();
		for (Entry e : List.copyOf(entries)) {
			if (e.hidden || !onThisIsland(e)) continue;
			if (cfg.chat.chatWaypointsRemoveOnArrival && now - e.createdAt > 3000
					&& me.distanceToSqr(Vec3.atCenterOf(e.pos)) <= ARRIVED_SQ) {
				entries.remove(e);
				continue;
			}
			Waypoints.draw(mc, e.label(), e.pos, e.source.color);
			if (cfg.misc.chatWaypointBeacons) Waypoints.beam(e.pos, cfg.look.beaconChat);
		}
	}
}
