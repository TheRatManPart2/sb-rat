package com.sbrat.feature.safety;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Warns you when a <b>known</b> scammer or ratter (account thief) talks to you, invites you to a party, joins
 * yours, or sends you a trade or friend request. "Known" means the player's UUID is on the SkyblockZ scammer
 * list, which the SkyblockZ Discord's staff keep up to date after checking proof. Nothing else is flagged: no
 * guessing from links or phrases. It only warns; nothing is hidden or blocked.
 */
public final class ScamGuard {
	private static final String CACHE = "scammers.json";
	private static final long REFRESH_MS = 6 * 3600_000L;
	private static final int MAX_LIST_BYTES = 16 * 1024 * 1024;

	private static volatile Map<String, ScamCheck.Entry> list = Map.of();
	private static volatile long lastFetch;
	private static final AtomicBoolean fetching = new AtomicBoolean();
	private static boolean cacheRead;

	/** name (lowercase) -> uuid without dashes; "" = no such player. Filled from the tab list and Mojang. */
	private static final Map<String, String> uuids = new ConcurrentHashMap<>();
	/** Names waiting for a Mojang lookup (one at a time, a second apart). */
	private static final Deque<String> lookups = new ArrayDeque<>();
	private static final AtomicBoolean lookingUp = new AtomicBoolean();
	private static long lastLookup;
	/** Players already warned about this session (uuid). */
	private static final Set<String> warned = ConcurrentHashMap.newKeySet();

	private ScamGuard() {}

	private static boolean on() {
		return SkyToolsConfig.get().misc.scamWarnings && SkyblockState.onHypixel();
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!on()) return;
			String name = ScamCheck.playerIn(plain);
			if (name.isEmpty() || isMe(name)) return;
			check(name);
		});
		// Every chat line from a listed player gets a red ⚠ in front, so you can't miss who it is.
		ChatBus.modifyChat((message, plain) -> {
			if (!on()) return message;
			String name = ScamCheck.chatSender(plain);
			if (name.isEmpty()) return message;
			ScamCheck.Entry e = entryFor(name);
			if (e == null) return message;
			return Component.literal(e.ratter() ? "⚠ RATTER " : "⚠ SCAMMER ").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
					.append(message);
		});
	}

	public static void tick(Minecraft mc) {
		// Runs with warnings off too while a /sbr scamcheck is waiting for an answer.
		if (!SkyblockState.onHypixel() || !SkyToolsConfig.get().misc.scamWarnings && asked.isEmpty()) return;
		if (!cacheRead) {
			cacheRead = true;
			Http.readCache(CACHE).ifPresent(body -> {
				try {
					list = ScamCheck.parse(body);
				} catch (RuntimeException e) {
					SkyTools.LOGGER.warn("Scammer list cache unreadable: {}", e.toString());
				}
			});
			// A fresh cache counts as this session's download.
			if (!list.isEmpty()) lastFetch = System.currentTimeMillis() - Math.min(REFRESH_MS, Http.cacheAgeMillis(CACHE));
		}
		if (System.currentTimeMillis() - lastFetch > REFRESH_MS) refresh();
		nextLookup();
	}

	private static void refresh() {
		if (!fetching.compareAndSet(false, true)) return;
		lastFetch = System.currentTimeMillis();
		Http.getGithubFile(Http.Endpoints.SCAMMER_LIST, MAX_LIST_BYTES)
				.thenAccept(bytes -> {
					String body = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
					Map<String, ScamCheck.Entry> parsed = ScamCheck.parse(body);
					if (parsed.isEmpty()) return; // never swap a good list for an empty one
					list = parsed;
					Http.writeCache(CACHE, body);
					SkyTools.LOGGER.info("Scammer list: {} players", parsed.size());
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Scammer list download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> fetching.set(false));
	}

	/** Number of players on the list (0 until it has loaded). */
	public static int listSize() {
		return list.size();
	}

	/** What the list says about this player, or null if they aren't on it (or their UUID isn't known yet). */
	public static ScamCheck.Entry entryFor(String name) {
		String uuid = uuidOf(name);
		return uuid == null || uuid.isEmpty() ? null : list.get(uuid);
	}

	/** Looks the player up and warns once if they're listed. */
	static void check(String name) {
		String uuid = uuidOf(name);
		if (uuid == null) {
			queueLookup(name);
			return;
		}
		warnIfListed(name, uuid);
	}

	private static void warnIfListed(String name, String uuid) {
		ScamCheck.Entry e = list.get(uuid);
		if (e == null || !warned.add(uuid)) return;
		String what = e.ratter() ? "known RATTER (steals accounts)" : "known SCAMMER";
		Notify.chatLater(Component.literal("⚠ " + name + " is a " + what).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD)
				.append(Component.literal(e.reason().isEmpty() ? "" : ": " + e.reason()).withStyle(ChatFormatting.RED))
				.append(Component.literal(e.ratter()
						? "  Don't download anything they send, open their links, or log in anywhere for them."
						: "  Don't trade, lend or pay first. (SkyblockZ scammer list)").withStyle(ChatFormatting.GRAY)));
		Notify.title(Component.literal(e.ratter() ? "KNOWN RATTER" : "KNOWN SCAMMER").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
				Component.literal(name).withStyle(ChatFormatting.RED), 60);
		Notify.sound(SoundEvents.NOTE_BLOCK_BASS, 0.5f);
	}

	/** uuid (no dashes), "" if no such player, or null if not known yet. Players in your lobby are instant. */
	private static String uuidOf(String name) {
		String key = name.toLowerCase(Locale.ROOT);
		String known = uuids.get(key);
		if (known != null) return known;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() != null) {
			PlayerInfo info = mc.getConnection().getPlayerInfo(name);
			// Hypixel's tab list has fake entries (v4 UUIDs are real players; NPCs and tab lines are v2).
			if (info != null && info.getProfile().id().version() == 4) {
				String uuid = info.getProfile().id().toString().replace("-", "");
				uuids.put(key, uuid);
				return uuid;
			}
		}
		return null;
	}

	private static void queueLookup(String name) {
		synchronized (lookups) {
			if (lookups.contains(name) || lookups.size() >= 50) return;
			lookups.addLast(name);
		}
	}

	/** One Mojang name -> UUID lookup at a time, at most one a second (Mojang rate-limits this endpoint). */
	private static void nextLookup() {
		if (lookingUp.get() || System.currentTimeMillis() - lastLookup < 1000) return;
		String name;
		synchronized (lookups) {
			name = lookups.pollFirst();
		}
		if (name == null || !name.matches("\\w{1,16}")) return;
		if (uuids.containsKey(name.toLowerCase(Locale.ROOT))) {
			String known = uuids.get(name.toLowerCase(Locale.ROOT));
			if (asked.contains(name.toLowerCase(Locale.ROOT))) answer(name, known);
			else warnIfListed(name, known);
			return;
		}
		lookingUp.set(true);
		lastLookup = System.currentTimeMillis();
		Http.get(Http.Endpoints.mojangProfile(name))
				.thenAccept(body -> {
					JsonObject o = JsonParser.parseString(body).getAsJsonObject();
					String uuid = o.has("id") ? ScamCheck.normalizeUuid(o.get("id").getAsString()) : null;
					uuids.put(name.toLowerCase(Locale.ROOT), uuid == null ? "" : uuid);
					Minecraft.getInstance().execute(() -> {
						if (asked.contains(name.toLowerCase(Locale.ROOT))) answer(name, uuid == null ? "" : uuid);
						else if (uuid != null) warnIfListed(name, uuid);
					});
				})
				.exceptionally(e -> {
					// 404 / 204: no such player. Anything else (rate limit, offline): try again next time they talk.
					Throwable cause = e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
					if (cause instanceof Http.HttpError h && (h.status == 404 || h.status == 204)) {
						uuids.put(name.toLowerCase(Locale.ROOT), "");
						Minecraft.getInstance().execute(() -> {
							if (asked.contains(name.toLowerCase(Locale.ROOT))) answer(name, "");
						});
					} else if (asked.remove(name.toLowerCase(Locale.ROOT))) {
						Notify.chatLater(Component.literal("Couldn't look up " + name + " right now, try again soon.").withStyle(ChatFormatting.GRAY));
					}
					return null;
				})
				.whenComplete((a, b) -> lookingUp.set(false));
	}

	private static boolean isMe(String name) {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.getGameProfile().name().equalsIgnoreCase(name);
	}

	/** Names asked about with /sbr scamcheck, answered once their UUID is known. */
	private static final Set<String> asked = ConcurrentHashMap.newKeySet();

	/** /sbr scamcheck <player>: says whether the player is on the list, before you trade with them. */
	public static void manualCheck(String name) {
		if (!name.matches("\\w{1,16}")) {
			Notify.chat(Component.literal("That isn't a Minecraft name.").withStyle(ChatFormatting.RED));
			return;
		}
		if (list.isEmpty()) {
			if (!SkyblockState.onHypixel()) {
				Notify.chat(Component.literal("The scammer list loads once you're on Hypixel.").withStyle(ChatFormatting.GRAY));
				return;
			}
			asked.add(name.toLowerCase(Locale.ROOT)); // keeps the list loading even with warnings off
			Notify.chat(Component.literal("The scammer list is still downloading, try again in a moment.").withStyle(ChatFormatting.GRAY));
			return;
		}
		String uuid = uuidOf(name);
		if (uuid == null) {
			asked.add(name.toLowerCase(Locale.ROOT));
			queueLookup(name);
			Notify.chat(Component.literal("Looking up " + name + "...").withStyle(ChatFormatting.GRAY));
			return;
		}
		answer(name, uuid);
	}

	private static void answer(String name, String uuid) {
		asked.remove(name.toLowerCase(Locale.ROOT));
		if (uuid.isEmpty()) {
			Notify.chat(Component.literal("No Minecraft player is called " + name + ".").withStyle(ChatFormatting.GRAY));
			return;
		}
		ScamCheck.Entry e = list.get(uuid);
		if (e == null) {
			Notify.chat(Component.literal(name + " isn't on the SkyblockZ scammer list (" + list.size()
					+ " players). That isn't a guarantee: still don't pay or lend first.").withStyle(ChatFormatting.GREEN));
			return;
		}
		warned.remove(uuid); // a check you asked for always answers
		warnIfListed(name, uuid);
	}

	/** Only used by the self-test: put a player on the list. */
	public static void addForSelfTest(String name, String uuid, String reason) {
		uuids.put(name.toLowerCase(Locale.ROOT), uuid);
		Map<String, ScamCheck.Entry> copy = new java.util.HashMap<>(list);
		copy.put(uuid, new ScamCheck.Entry(reason, ScamCheck.isRatter(reason)));
		list = copy;
	}
}
