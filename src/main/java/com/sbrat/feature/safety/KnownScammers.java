package com.sbrat.feature.safety;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Warns you when a known scammer / ratter is in your lobby or talking in chat, so you can be careful before
 * you trade, click a link, or hand over items. Like {@link ScamGuard}, it never hides a message, kicks anyone,
 * or acts for you — it just flags the player.
 *
 * <p>Two lists are merged: a community list kept in this repository (fetched over HTTPS from
 * raw.githubusercontent.com, cached so it works offline), and your own local list in
 * {@code config/sbrat/scammers-local.json}, which you edit with {@code /sbr scammer add|remove|list}. Entries
 * are matched by UUID (authoritative) and, as a fallback, by name. Your local list wins on a conflict.
 */
public final class KnownScammers {
	/** Where the community list is cached between launches. */
	private static final String CACHE = "scammers.json";
	private static final long MAX_AGE_MS = 6 * 60 * 60 * 1000L; // refresh the community list every 6 h
	/** Sanity cap so a bad list can never blow up memory. */
	private static final int MAX_ENTRIES = 50_000;
	private static final Path LOCAL_FILE = FabricLoader.getInstance().getConfigDir()
			.resolve("sbrat").resolve("scammers-local.json");

	private static final Pattern MC_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
	/** Sender in a Hypixel chat line: optional channel words and [rank] tags, then "Name: message". */
	private static final Pattern CHAT_SENDER = Pattern.compile(
			"(?:\\[[^\\]]+\\] ?)*([A-Za-z0-9_]{2,16}): ");
	/** Re-warn about the same chat sender at most this often. */
	private static final long CHAT_WARN_GAP_MS = 60_000L;

	/** One listed player. {@code uuid} is 32 lowercase hex (or null), {@code name} is a username (or null). */
	public record Entry(String uuid, String name, String reason, boolean local) {}

	private static final Map<String, Entry> byUuid = new ConcurrentHashMap<>();
	private static final Map<String, Entry> byName = new ConcurrentHashMap<>();
	private static volatile List<Entry> remote = List.of();
	private static volatile List<Entry> local = List.of();
	private static final AtomicBoolean loading = new AtomicBoolean();

	// Warn each player once per server (lobby), and don't spam chat warnings.
	private static final java.util.Set<String> warnedHere = ConcurrentHashMap.newKeySet();
	private static final Map<String, Long> lastChatWarn = new ConcurrentHashMap<>();
	private static String lastServer = "";
	private static int ticks;

	private KnownScammers() {}

	// ---- setup ----

	public static void init() {
		load();
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().misc.scammerWarnings || !SkyblockState.onHypixel()) return;
			String sender = chatSender(plain);
			if (sender == null) return;
			Entry e = check(null, sender);
			if (e != null) warnChat(sender, e);
		});
		ClientTickEvents.END_CLIENT_TICK.register(KnownScammers::tick);
	}

	/** Reads the local list and the cached community list right away, then refreshes the community list. */
	public static void load() {
		local = readLocal();
		Http.readCache(CACHE).ifPresent(body -> {
			try {
				remote = parse(body, false);
			} catch (RuntimeException e) {
				SkyTools.LOGGER.debug("Scammer cache unreadable, will re-download");
			}
		});
		rebuild();
		if (remote.isEmpty() || Http.cacheAgeMillis(CACHE) > MAX_AGE_MS) refresh();
	}

	/** Re-downloads the community list from the repository. */
	public static void refresh() {
		if (!loading.compareAndSet(false, true)) return;
		Http.get(Http.Endpoints.SCAMMERS)
				.thenAccept(body -> {
					List<Entry> list = parse(body, false);
					Http.writeCache(CACHE, body);
					remote = list;
					rebuild();
					SkyTools.LOGGER.info("Loaded {} known-scammer entries", byUuid.size() + byName.size());
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.debug("Known-scammer list download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> loading.set(false));
	}

	/** Rebuilds the lookup maps from the community list, then the local list (local wins). */
	private static synchronized void rebuild() {
		byUuid.clear();
		byName.clear();
		for (Entry e : remote) index(e);
		for (Entry e : local) index(e);
	}

	private static void index(Entry e) {
		if (e.uuid() != null) byUuid.put(e.uuid(), e);
		if (e.name() != null) byName.put(e.name().toLowerCase(Locale.ROOT), e);
	}

	// ---- lookup ----

	/** The entry for this player (UUID first, then name), or null. {@code uuid} may have dashes or not. Public for the self-test. */
	public static Entry check(String uuid, String name) {
		String u = normUuid(uuid);
		if (u != null) {
			Entry e = byUuid.get(u);
			if (e != null) return e;
		}
		if (name != null) {
			Entry e = byName.get(name.toLowerCase(Locale.ROOT));
			if (e != null) return e;
		}
		return null;
	}

	// ---- scanning the lobby ----

	private static void tick(Minecraft mc) {
		if (!SkyToolsConfig.get().misc.scammerWarnings || ++ticks % 20 != 0 || !SkyblockState.onHypixel()) return;
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) return;
		String server = SkyblockState.serverId();
		if (!server.equals(lastServer)) {
			lastServer = server;
			warnedHere.clear();
		}
		UUID self = mc.player != null ? mc.player.getUUID() : null;
		for (PlayerInfo info : conn.getOnlinePlayers()) {
			var gp = info.getProfile();
			if (gp == null || gp.id() == null) continue;
			if (self != null && self.equals(gp.id())) continue;
			String uuid = gp.id().toString().replace("-", "").toLowerCase(Locale.ROOT);
			Entry e = check(uuid, gp.name());
			if (e == null || !warnedHere.add(uuid)) continue;
			warn("⚠ " + displayName(e, gp.name()) + " is a known scammer/ratter and is in your lobby");
		}
	}

	// ---- warnings ----

	private static void warnChat(String sender, Entry e) {
		long now = System.currentTimeMillis();
		Long last = lastChatWarn.get(sender.toLowerCase(Locale.ROOT));
		if (last != null && now - last < CHAT_WARN_GAP_MS) return;
		lastChatWarn.put(sender.toLowerCase(Locale.ROOT), now);
		warn("⚠ " + displayName(e, sender) + " is a known scammer/ratter");
	}

	private static void warn(String headline) {
		Notify.chat(Component.literal(headline
						+ ". Be careful: don't trade, click their links, or give items to \"claim\" anything.")
				.withStyle(ChatFormatting.RED));
		Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 0.5f);
	}

	private static String displayName(Entry e, String fallback) {
		String base = e.name() != null ? e.name() : fallback;
		return e.reason() != null && !e.reason().isBlank() ? base + " (" + e.reason() + ")" : base;
	}

	// ---- editing the local list ----

	/** Adds a name or UUID to your local list. Returns a message to show. Public for the self-test. */
	public static String addLocal(String who, String reason) {
		String u = normUuid(who);
		String name = u == null && MC_NAME.matcher(who).matches() ? who : null;
		if (u == null && name == null) return "\"" + who + "\" isn't a Minecraft name or a UUID.";
		String r = reason == null || reason.isBlank() ? null : reason.strip();
		List<Entry> next = new ArrayList<>();
		for (Entry e : local) {
			boolean same = (u != null && u.equals(e.uuid())) || (name != null && name.equalsIgnoreCase(e.name()));
			if (!same) next.add(e);
		}
		next.add(new Entry(u, name, r, true));
		local = List.copyOf(next);
		writeLocal(local);
		rebuild();
		return "Added " + (name != null ? name : u) + " to your scammer list" + (r != null ? " (" + r + ")" : "") + ".";
	}

	/** Removes a name or UUID from your local list. Returns a message to show. */
	public static String removeLocal(String who) {
		String u = normUuid(who);
		List<Entry> next = new ArrayList<>();
		boolean removed = false;
		for (Entry e : local) {
			boolean same = (u != null && u.equals(e.uuid())) || who.equalsIgnoreCase(e.name());
			if (same) removed = true;
			else next.add(e);
		}
		if (!removed) return "\"" + who + "\" isn't on your local scammer list.";
		local = List.copyOf(next);
		writeLocal(local);
		rebuild();
		return "Removed " + who + " from your scammer list.";
	}

	/** Your local entries, for the command and the self-test. */
	public static List<Entry> localEntries() {
		return local;
	}

	// ---- parsing / files ----

	/** Reads a scammer list. Accepts a bare array or {@code {"scammers":[...]}}. Public for the self-test. */
	public static List<Entry> parse(String json, boolean localList) {
		JsonElement root = JsonParser.parseString(json);
		JsonArray arr;
		if (root.isJsonArray()) {
			arr = root.getAsJsonArray();
		} else if (root.isJsonObject() && root.getAsJsonObject().has("scammers")
				&& root.getAsJsonObject().get("scammers").isJsonArray()) {
			arr = root.getAsJsonObject().getAsJsonArray("scammers");
		} else {
			return List.of();
		}
		List<Entry> out = new ArrayList<>();
		for (JsonElement el : arr) {
			if (out.size() >= MAX_ENTRIES) break;
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			String uuid = normUuid(str(o, "uuid"));
			String name = str(o, "name");
			if (name != null && !MC_NAME.matcher(name).matches()) name = null;
			String reason = str(o, "reason");
			if (uuid == null && name == null) continue;
			out.add(new Entry(uuid, name, reason == null || reason.isBlank() ? null : reason.strip(), localList));
		}
		return out;
	}

	private static List<Entry> readLocal() {
		try {
			if (!Files.isRegularFile(LOCAL_FILE) || Files.size(LOCAL_FILE) > 4L * 1024 * 1024) return List.of();
			List<Entry> list = parse(Files.readString(LOCAL_FILE, StandardCharsets.UTF_8), true);
			return List.copyOf(list);
		} catch (Exception e) {
			SkyTools.LOGGER.warn("Could not read {}: {}", LOCAL_FILE.getFileName(), e.toString());
			return List.of();
		}
	}

	private static void writeLocal(List<Entry> list) {
		try {
			Files.createDirectories(LOCAL_FILE.getParent());
			JsonArray arr = new JsonArray();
			for (Entry e : list) {
				JsonObject o = new JsonObject();
				if (e.uuid() != null) o.addProperty("uuid", e.uuid());
				if (e.name() != null) o.addProperty("name", e.name());
				if (e.reason() != null) o.addProperty("reason", e.reason());
				arr.add(o);
			}
			JsonObject root = new JsonObject();
			root.add("scammers", arr);
			String body = new GsonBuilder().setPrettyPrinting().create().toJson(root);
			Path tmp = LOCAL_FILE.resolveSibling(LOCAL_FILE.getFileName() + ".tmp");
			Files.writeString(tmp, body, StandardCharsets.UTF_8);
			Files.move(tmp, LOCAL_FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			SkyTools.LOGGER.error("Could not save the scammer list: {}", e.toString());
		}
	}

	// ---- helpers ----

	/** The sender name from a Hypixel chat line, or null. Public for the self-test. */
	public static String chatSender(String plain) {
		Matcher m = CHAT_SENDER.matcher(plain);
		return m.find() ? m.group(1) : null;
	}

	/** 32 lowercase hex, dashes allowed on input, or null if it isn't a UUID. */
	static String normUuid(String s) {
		if (s == null) return null;
		String h = s.trim().toLowerCase(Locale.ROOT).replace("-", "");
		return h.matches("[0-9a-f]{32}") ? h : null;
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	/** For the self-test only: load a list directly without touching the network or disk. */
	public static void setForTest(List<Entry> remoteList, List<Entry> localList) {
		remote = remoteList == null ? List.of() : List.copyOf(remoteList);
		local = localList == null ? List.of() : List.copyOf(localList);
		rebuild();
	}
}
