package com.sbrat.feature.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.data.Http;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fairy soul helper: every soul you haven't found on the island you're on, as waypoints (the nearest few
 * labelled, the rest dots). Positions come from the NotEnoughUpdates repository. When Hypixel says you
 * found a soul — or that you already had it — the nearest one is ticked off and remembered.
 */
public final class FairySouls {
	private static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;
	private static final String CACHE = "neu-fairy-souls.json";

	/** Island names in the tab list -> Hypixel's internal names, used until /locraw has answered. */
	private static final Map<String, String> AREA_TO_MODE = Map.ofEntries(
			Map.entry("hub", "hub"), Map.entry("golemforge", "mining_1"), Map.entry("gold mine", "mining_1"), Map.entry("deep caverns", "mining_2"),
			Map.entry("dwarven mines", "mining_3"), Map.entry("spider's den", "combat_1"), Map.entry("the end", "combat_3"),
			Map.entry("the farming islands", "farming_1"), Map.entry("the park", "foraging_1"),
			Map.entry("jerry's workshop", "winter"), Map.entry("dungeon hub", "dungeon_hub"),
			Map.entry("crimson isle", "crimson_isle"), Map.entry("backwater bayou", "fishing_1"),
			Map.entry("galatea", "foraging_2"), Map.entry("moonglade marsh", "foraging_2"), Map.entry("torrhus canyon", "foraging_3"),
			Map.entry("safari", "safari"), Map.entry("critter safari", "safari"), Map.entry("lotus atoll", "lotus_atoll"),
			Map.entry("the rift", "rift"));

	/**
	 * World souls NEU's list leaves out. The Rift one only appears after you kill the Fairylosopher at the top of
	 * the Fairylosophy Tower (Hypixel SkyBlock wiki, Dec 2026). Skipped if NEU ever adds the island itself.
	 */
	private static final Map<String, List<BlockPos>> EXTRA = Map.of(
			"rift", List.of(new BlockPos(253, 123, 90)));

	private static volatile Map<String, List<BlockPos>> souls = Map.of();
	private static volatile boolean loading;
	/** When the last download started: a failed one is tried again after {@link #RETRY_MS}. */
	private static volatile long lastTry;
	private static final long RETRY_MS = 5 * 60 * 1000L;

	private FairySouls() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!plain.contains(": ") && isSoulMessage(plain)) markNearestFound();
		});
	}

	public static void load() {
		long now = System.currentTimeMillis();
		if (loading || !souls.isEmpty() || now - lastTry < RETRY_MS) return;
		lastTry = now;
		var cached = Http.readCache(CACHE);
		if (cached.isPresent()) {
			try { parse(cached.get()); } catch (RuntimeException ignored) { }
			// a fresh cache that parsed is enough; an unreadable one is downloaded again
			if (!souls.isEmpty() && Http.cacheAgeMillis(CACHE) < MAX_AGE_MS) return;
		}
		loading = true;
		Http.get(Http.Endpoints.NEU_FAIRY_SOULS).thenAccept(body -> {
			parse(body);
			Http.writeCache(CACHE, body);
		}).exceptionally(e -> {
			SkyTools.LOGGER.warn("Could not download fairy soul data: {}", e.toString());
			return null;
		}).whenComplete((a, b) -> loading = false);
	}

	/** Reads NEU's fairy_souls.json. Public for the self-test. */
	public static void parse(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		Map<String, List<BlockPos>> out = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.entrySet()) {
			if (!e.getValue().isJsonArray()) continue;
			List<BlockPos> list = new ArrayList<>();
			for (JsonElement p : e.getValue().getAsJsonArray()) {
				BlockPos pos = parsePos(p.getAsString());
				if (pos != null) list.add(pos);
			}
			out.put(e.getKey().toLowerCase(Locale.ROOT), List.copyOf(list));
		}
		EXTRA.forEach(out::putIfAbsent);
		souls = Map.copyOf(out);
	}

	private static BlockPos parsePos(String s) {
		String[] p = s.split(",");
		if (p.length != 3) return null;
		try {
			return new BlockPos(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** "SOUL! You found a Fairy Soul!" or "You have already found that Fairy Soul!". Public for the self-test. */
	public static boolean isSoulMessage(String plain) {
		String l = plain.toLowerCase(Locale.ROOT);
		return l.contains("found a fairy soul") || l.contains("already found that fairy soul");
	}

	/** The island the player is on, as Hypixel names it ("hub", "mining_3"...), or empty. */
	public static String island() {
		if (!Locraw.mode().isEmpty()) return Locraw.mode().toLowerCase(Locale.ROOT);
		return AREA_TO_MODE.getOrDefault(SkyblockState.area().toLowerCase(Locale.ROOT), "");
	}

	public static List<BlockPos> all(String island) {
		return souls.getOrDefault(island, List.of());
	}

	/** Every fairy soul in SkyBlock (0 until the data is loaded). */
	public static int total() {
		int n = 0;
		for (List<BlockPos> l : souls.values()) n += l.size();
		return n;
	}

	public static List<String> foundOn(String island) {
		return SkyToolsConfig.get().fairySouls.found.computeIfAbsent(island, k -> new ArrayList<>());
	}

	private static String key(BlockPos p) {
		return p.getX() + "," + p.getY() + "," + p.getZ();
	}

	/** Souls on this island you haven't found, nearest first. */
	public static List<BlockPos> missing(String island, Vec3 from) {
		List<String> found = foundOn(island);
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos p : all(island)) if (!found.contains(key(p))) out.add(p);
		if (from != null) out.sort(Comparator.comparingDouble(p -> from.distanceToSqr(Vec3.atCenterOf(p))));
		return out;
	}

	/** Ticks off the unfound soul closest to {@code from} (within 10 blocks). Public for the self-test. */
	public static boolean markFoundNear(String island, Vec3 from) {
		List<BlockPos> left = missing(island, from);
		if (left.isEmpty() || from.distanceToSqr(Vec3.atCenterOf(left.get(0))) > 10 * 10) return false;
		foundOn(island).add(key(left.get(0)));
		SkyToolsConfig.save();
		return true;
	}

	private static void markNearestFound() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String island = island();
		if (!island.isEmpty()) markFoundNear(island, mc.player.position());
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	private static final com.sbrat.util.PerTick<List<BlockPos>> LEFT = new com.sbrat.util.PerTick<>(() -> missing(island(), Minecraft.getInstance().player.position()));

	public static void render(Minecraft mc) {
		SkyToolsConfig.FairySouls cfg = SkyToolsConfig.get().fairySouls;
		if (!cfg.enabled || mc.player == null || !SkyblockState.inSkyblock() || !SkyToolsConfig.get().misc.waypoints) return;
		if (souls.isEmpty()) load(); // the first download may have failed; load() waits a few minutes between tries
		String island = island();
		if (island.isEmpty()) return;
		List<BlockPos> left = LEFT.get();
		for (int i = 0; i < left.size(); i++) {
			Vec3 at = Vec3.atCenterOf(left.get(i));
			int color = SkyToolsConfig.get().look.fairySouls;
			if (i < cfg.labelled) Waypoints.drawMarker(mc, "Fairy Soul", at, color);
			else Waypoints.drawDot(at, color);
		}
	}

	// ---- /sbr souls ----

	public static void summary() {
		String island = island();
		if (island.isEmpty()) {
			Notify.chat("Still figuring out which island you're on. Try again in a few seconds.");
			return;
		}
		int total = all(island).size();
		int found = total - missing(island, null).size();
		Notify.chat(Component.literal("Fairy souls here: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(found + "/" + total).withStyle(ChatFormatting.LIGHT_PURPLE))
				.append(Component.literal(SkyToolsConfig.get().fairySouls.enabled ? "  finder on" : "  finder off (Settings › Islands)")
						.withStyle(SkyToolsConfig.get().fairySouls.enabled ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
	}

	public static void markAll() {
		String island = island();
		if (island.isEmpty()) return;
		List<String> f = foundOn(island);
		f.clear();
		for (BlockPos p : all(island)) f.add(key(p));
		SkyToolsConfig.save();
		Notify.chat("Done, every fairy soul on this island is marked as found.");
	}

	public static void reset() {
		String island = island();
		if (island.isEmpty()) return;
		foundOn(island).clear();
		SkyToolsConfig.save();
		Notify.chat("Fairy souls on this island are reset, so they'll all show up again.");
	}
}
