package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.chat.ChatNames;
import com.sbrat.feature.chat.PlayerChat;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Coordinates posted in chat, kept as a list you can manage in Tools › Waypoints.
 *
 * Smart bits: {@link ChatCoords} reads almost any way of writing coordinates, several in one message too; only
 * from the chats you pick (all chat / party / guild / co-op / private), optionally only when the message mentions
 * one of your keywords; the same spot posted twice updates one entry instead of stacking; each one is labelled
 * with who posted it plus what they said is there ("Bob · Inquisitor"); it's only shown on the island it was
 * posted on, and for all chat only in that lobby; and it disappears when you get there or when its time runs out.
 *
 * The chat line gets a button: [Keep] saves the waypoint for good, and [Waypoint] makes one from a message your
 * chat or keyword settings skipped.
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
		public Source source;
		public final String island;
		/** The lobby (server id) you were in when it was posted, "" if unknown. */
		public String server;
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
			this.server = SkyblockState.serverId();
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

	private static final Pattern NOT_PLAYERS = Pattern.compile("^\\s*\\[(?:NPC|BOSS|STATUE|CROWD|SECRETS)]");
	private static final int MAX = 40;
	private static final double SAME_SPOT_SQ = 5 * 5;
	private static final double ARRIVED_SQ = 4 * 4;

	private static final List<Entry> entries = new ArrayList<>();
	private static int nextId = 1;
	/** Recent spots by id for the chat buttons, including ones that weren't added or have run out. */
	private static final int REMEMBER = 100;
	private static final Map<Integer, Entry> recent = new LinkedHashMap<>();
	/** Spots in the chat line being handled right now, for {@link #addButton}. */
	private static List<Entry> inThisLine = List.of();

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

	/** Looks at a chat line and adds (or refreshes) a waypoint for each spot in it. Returns the first, or null. */
	public static Entry onChat(String plain) {
		inThisLine = List.of();
		SkyToolsConfig.Chat c = SkyToolsConfig.get().chat;
		if (!c.coordsToWaypoint) return null;
		Source source = sourceOf(plain);
		if (source == null) return null;
		String sender = sender(plain);
		if (sender.isEmpty() || isMe(sender)) return null;
		int colon = plain.indexOf(": ");
		if (colon < 0) return null;
		String body = plain.substring(colon + 2);
		List<ChatCoords.Found> spots = ChatCoords.find(body, c.chatWaypointPlainNumbers);
		if (spots.isEmpty()) return null;

		boolean wanted = allowed(source) && mentionsKeyword(body, c.chatWaypointKeywords);
		List<Entry> line = new ArrayList<>();
		for (ChatCoords.Found f : spots) {
			Entry e = new Entry(nextId++, source, SkyblockState.area(), sender, f.note(), new BlockPos(f.x(), f.y(), f.z()),
					System.currentTimeMillis(), 0);
			if (wanted) e = show(e);
			if (!line.contains(e)) line.add(e); // two spots right next to each other share one
		}
		for (Entry e : line) remember(e);
		inThisLine = line;
		return wanted ? line.get(0) : null;
	}

	/** Puts a spot on the list, or refreshes the one already there. Returns the one on the list. */
	private static Entry show(Entry fresh) {
		long now = System.currentTimeMillis();
		fresh.createdAt = now;
		fresh.expiresAt = now + Math.max(10, SkyToolsConfig.get().chat.coordsWaypointSeconds) * 1000L;
		for (Entry e : entries) {
			if (e.island.equalsIgnoreCase(fresh.island) && e.pos.distSqr(fresh.pos) <= SAME_SPOT_SQ) {
				e.source = fresh.source;
				e.server = fresh.server;
				e.sender = fresh.sender;
				if (!fresh.note.isEmpty()) e.note = fresh.note;
				e.pos = fresh.pos;
				e.createdAt = now;
				e.expiresAt = fresh.expiresAt;
				e.hidden = false;
				return e;
			}
		}
		fresh.hidden = false;
		entries.add(fresh);
		while (entries.size() > MAX) entries.remove(0);
		return fresh;
	}

	private static void remember(Entry e) {
		recent.remove(e.id);
		recent.put(e.id, e);
		while (recent.size() > REMEMBER) recent.remove(recent.keySet().iterator().next());
	}

	/** Who posted the line, or "" for NPCs, bosses and Hypixel's own messages. */
	private static String sender(String plain) {
		String name = ChatNames.speaker(plain);
		if (name != null) return name;
		return NOT_PLAYERS.matcher(plain).find() ? "" : PlayerChat.sender(plain);
	}

	/** Adds the [Keep] or [Waypoint] button to the chat line {@link #onChat} just read. */
	public static Component addButton(Component message) {
		List<Entry> line = inThisLine;
		inThisLine = List.of();
		if (line.isEmpty() || !SkyToolsConfig.get().chat.chatWaypointButtons) return message;
		MutableComponent out = message.copy();
		for (Entry e : line) {
			boolean shown = entries.contains(e);
			String what = e.pos.getX() + ", " + e.pos.getY() + ", " + e.pos.getZ() + (e.note.isEmpty() ? "" : " · " + e.note);
			String tip = (shown ? "Save this waypoint for good\n" : "Make a waypoint here\n") + what;
			out.append(Component.literal(shown ? " [Keep]" : " [Waypoint]").withStyle(s -> s
					.withColor(shown ? ChatFormatting.GREEN : ChatFormatting.AQUA).withBold(false).withItalic(false)
					.withUnderlined(false).withStrikethrough(false).withObfuscated(false)
					.withClickEvent(new ClickEvent.RunCommand("/sbrat waypoints chat " + e.id))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal(tip)))));
		}
		return out;
	}

	/** A chat button was clicked: keeps the waypoint if it's showing, otherwise shows it. */
	public static void clicked(int id) {
		Entry e = recent.get(id);
		if (e == null) {
			Notify.chat("That waypoint is too old. Ask for the coordinates again.");
			return;
		}
		prune();
		if (!entries.contains(e)) {
			remember(show(e));
			Notify.chat("Waypoint added: " + e.label() + ".");
		} else {
			save(id);
			Notify.chat("Saved " + e.label() + ". It's under Tools › Waypoints.");
		}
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

	/** Keeps a chat waypoint for good, as a saved waypoint on the island it was posted on. */
	public static void save(int id) {
		for (Entry e : List.copyOf(entries)) {
			if (e.id != id) continue;
			Waypoints.add(e.island.isEmpty() ? Waypoints.islandKey() : e.island.toLowerCase(Locale.ROOT), e.label(), e.pos, e.source.color);
			entries.remove(e);
			return;
		}
	}

	private static void prune() {
		long now = System.currentTimeMillis();
		entries.removeIf(e -> e.expiresAt < now);
	}

	/** True if this waypoint belongs on the island you're on (and in this lobby, when it's from all chat). */
	public static boolean onThisIsland(Entry e) {
		if (!SkyToolsConfig.get().chat.chatWaypointsSameIsland) return true;
		boolean island = e.island.isEmpty() || SkyblockState.area().isEmpty() || e.island.equalsIgnoreCase(SkyblockState.area());
		return island && !otherLobby(e);
	}

	/** All chat only reaches your own lobby, so its spots mean nothing in another one. Parties and guilds can be spread out. */
	public static boolean otherLobby(Entry e) {
		String here = SkyblockState.serverId();
		return e.source == Source.ALL_CHAT && !e.server.isEmpty() && !here.isEmpty() && !e.server.equalsIgnoreCase(here);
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
