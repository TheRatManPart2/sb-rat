package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.data.DungeonRoomData;
import com.sbrat.feature.dungeon.RoomMatcher.Seg;
import com.sbrat.feature.dungeon.RoomMatcher.State;
import com.sbrat.util.SkyblockState;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon secret waypoints. SB-Rat works out which room you're in from its blocks (see {@link RoomMatcher}),
 * then boxes every secret in it (chests, items, bats, wither essence, redstone keys) plus the spots that lead
 * to them (superbooms, stonks, entrances, levers…). A secret disappears once you open it, pick it up or kill
 * its bat, and every secret goes once the action bar says the room's secrets are all found.
 */
public final class SecretWaypoints {
	private static final Pattern SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
	private static final Pattern INDEX = Pattern.compile("^(\\d+(?:/\\d+)*)");
	/** Real secrets (each counts towards the room's total); everything else is a route spot. */
	private static final Set<String> SECRET_TYPES = Set.of("chest", "item", "bat", "wither", "key");
	private static final Set<String> CLICKED = Set.of("chest", "wither", "key", "lever");
	private static final Map<String, Integer> COLORS = Map.ofEntries(
			Map.entry("chest", 0x33D6FF), Map.entry("item", 0x4D7CFF), Map.entry("bat", 0xD98A3A),
			Map.entry("wither", 0xBBBBCC), Map.entry("key", 0xE03A3A), Map.entry("lever", 0xFFD84D),
			Map.entry("superboom", 0xFF4444), Map.entry("stonk", 0xA64DFF), Map.entry("aotv", 0xFF7A1A),
			Map.entry("pearl", 0x4FB3BF), Map.entry("prince", 0xD0453A), Map.entry("entrance", 0x55FF55),
			Map.entry("fairysoul", 0xFF66FF));
	private static final int GIVE_UP_AFTER = 3;

	/** One waypoint in the world. */
	static final class Spot {
		final String name, category;
		final BlockPos pos;
		final Set<Integer> indices;
		boolean found;

		Spot(String name, String category, BlockPos pos, Set<Integer> indices) {
			this.name = name;
			this.category = category;
			this.pos = pos;
			this.indices = indices;
		}

		boolean secret() { return SECRET_TYPES.contains(category); }
	}

	private static final class RoomState {
		final Set<Seg> segs;
		final String shape;
		RoomMatcher.Match match;
		final LongOpenHashSet checked = new LongOpenHashSet();
		List<Spot> spots = List.of();
		boolean gaveUp;
		long waitUntil;

		RoomState(Set<Seg> segs, String shape) {
			this.segs = segs;
			this.shape = shape;
		}

		boolean matched() {
			return match != null && (match.state() == State.DOUBLE_CHECKING || match.state() == State.MATCHED);
		}
	}

	private static final Map<Seg, RoomState> rooms = new HashMap<>();
	private static final Map<Seg, Integer> failures = new HashMap<>();
	private static final Map<Seg, Long> cooldown = new HashMap<>();
	private static final Map<Block, Integer> ids = new IdentityHashMap<>();
	private static ClientLevel lastLevel;
	private static long outsideSince;
	private static boolean failureShown;

	private SecretWaypoints() {}

	public static void init() {
		DungeonRoomData.onFirstDownload(() -> Minecraft.getInstance().execute(() ->
				Notify.chat("Downloading dungeon room data for secret waypoints (once, about 16 MB)...")));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) onClick(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> onUnload(entity));
		ChatBus.onActionBar((message, plain) -> onActionBar(plain));
	}

	private static boolean enabled() {
		return SkyToolsConfig.get().dungeons.secretWaypoints && SkyblockState.inDungeon();
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			reset();
		}
		if (!enabled() || mc.player == null || mc.level == null) {
			if (outsideSince == 0) outsideSince = System.currentTimeMillis();
			else if (System.currentTimeMillis() - outsideSince > 120_000L && DungeonRoomData.loaded()) DungeonRoomData.unload();
			return;
		}
		outsideSince = 0;
		BlockPos p = mc.player.blockPosition();
		Seg seg = RoomMatcher.segmentOf(p.getX(), p.getZ());
		if (!RoomMatcher.onGrid(seg)) return;
		RoomState room = rooms.get(seg);
		if (room == null) {
			long now = System.currentTimeMillis();
			if (now < cooldown.getOrDefault(seg, 0L)) return;
			Set<Seg> segs = segmentsAt(mc.level, seg);
			if (segs == null) { // part of the room isn't loaded yet: look again in a moment
				cooldown.put(seg, now + 500L);
				return;
			}
			String shape = RoomMatcher.shape(segs);
			if (shape == null) return;
			room = new RoomState(segs, shape);
			for (Seg s : segs) {
				room.gaveUp |= failures.getOrDefault(s, 0) >= GIVE_UP_AFTER;
				rooms.put(s, room);
			}
		}
		scan(mc, room, p);
	}

	private static void reset() {
		rooms.clear();
		failures.clear();
		cooldown.clear();
	}

	/**
	 * Which grid segments make up the room containing {@code start}. Next to a separate room the one-block
	 * gap between segments is empty apart from the doorway; inside a bigger room it's floor and wall, so a
	 * filled gap means the same room. Null while part of it isn't loaded.
	 */
	static Set<Seg> segmentsAt(ClientLevel level, Seg start) {
		Set<Seg> segs = new LinkedHashSet<>();
		ArrayDeque<Seg> queue = new ArrayDeque<>();
		segs.add(start);
		queue.add(start);
		while (!queue.isEmpty()) {
			Seg s = queue.poll();
			int[][] steps = {{32, 0}, {-32, 0}, {0, 32}, {0, -32}};
			for (int[] d : steps) {
				Seg next = new Seg(s.x() + d[0], s.z() + d[1]);
				if (!RoomMatcher.onGrid(next) || segs.contains(next)) continue;
				Boolean joined = joined(level, s, d[0], d[1]);
				if (joined == null) return null;
				if (joined) {
					segs.add(next);
					queue.add(next);
					if (segs.size() > 4) return null;
				}
			}
		}
		return segs;
	}

	/** Whether the gap between a segment and its neighbour is built over. Null if it isn't loaded. */
	private static Boolean joined(ClientLevel level, Seg s, int dx, int dz) {
		int filled = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int t = 3; t <= 27; t++) {
			if (t >= 12 && t <= 18) continue; // the doorway
			int x = dx > 0 ? s.x() + 31 : dx < 0 ? s.x() - 1 : s.x() + t;
			int z = dz > 0 ? s.z() + 31 : dz < 0 ? s.z() - 1 : s.z() + t;
			if (!level.getChunkSource().hasChunk(x >> 4, z >> 4)) return null;
			for (int y = 60; y <= 80; y++) {
				if (!level.getBlockState(pos.set(x, y, z)).isAir()) filled++;
			}
		}
		return filled >= 30;
	}

	private static int idOf(Block block) {
		return ids.computeIfAbsent(block, b -> RoomMatcher.BLOCK_IDS.getOrDefault(BuiltInRegistries.BLOCK.getKey(b).toString(), 0));
	}

	private static void scan(Minecraft mc, RoomState room, BlockPos p) {
		if (room.gaveUp || room.match != null && room.match.state() == State.MATCHED) return;
		long now = System.currentTimeMillis();
		if (now < room.waitUntil) return;
		if (room.match == null) {
			List<DungeonRoomData.Room> data = new ArrayList<>();
			for (String shape : RoomMatcher.dataShapes(room.shape)) {
				CompletableFuture<List<DungeonRoomData.Room>> f = DungeonRoomData.shape(shape);
				if (f.isCompletedExceptionally()) {
					if (!failureShown) {
						failureShown = true;
						Notify.chat(Component.literal("SB-Rat couldn't download the dungeon room data, so secret waypoints are off for now. It'll try again in a few minutes.")
								.withStyle(ChatFormatting.RED));
					}
					room.waitUntil = now + 60_000L;
					return;
				}
				if (!f.isDone()) return;
				data.addAll(f.join());
			}
			room.match = new RoomMatcher.Match(room.segs, room.shape, data);
		}
		ClientLevel level = mc.level;
		int budget = 300;
		for (BlockPos pos : BlockPos.betweenClosed(p.offset(-5, -5, -5), p.offset(5, 5, 5))) {
			if (pos.getY() < 0 || pos.getY() > 255) continue;
			if (!room.segs.contains(RoomMatcher.segmentOf(pos.getX(), pos.getZ())) || !RoomMatcher.notInDoorway(pos)) continue;
			if (!room.checked.add(pos.asLong())) continue;
			int id = idOf(level.getBlockState(pos).getBlock());
			if (id == 0) continue;
			State before = room.match.state();
			State after = room.match.check(pos, id);
			if (after == State.DOUBLE_CHECKING && before == State.MATCHING) room.spots = spots(room.match);
			if (after == State.FAILED) {
				fail(room);
				return;
			}
			if (after == State.MATCHED || --budget <= 0) return;
		}
	}

	/** No known room fits: forget it and look again in a few seconds (it may have been the wrong shape). */
	private static void fail(RoomState room) {
		long retry = System.currentTimeMillis() + 2_500L;
		for (Seg s : room.segs) {
			rooms.remove(s);
			failures.merge(s, 1, Integer::sum);
			cooldown.put(s, retry);
		}
	}

	private static List<Spot> spots(RoomMatcher.Match m) {
		List<Spot> out = new ArrayList<>();
		for (DungeonRoomData.Secret s : m.room().secrets()) {
			BlockPos pos = RoomMatcher.toWorld(m.dir(), m.cornerX(), m.cornerZ(), s.x(), s.y(), s.z());
			out.add(new Spot(s.name(), s.category(), pos, indices(s.name())));
		}
		return out;
	}

	/** "2/3 - Entrance" -> {2, 3}; a name without a number -> {}. Public for the self-test. */
	public static Set<Integer> indices(String name) {
		Matcher m = INDEX.matcher(name.trim());
		if (!m.find()) return Set.of();
		Set<Integer> out = new HashSet<>();
		for (String n : m.group(1).split("/")) out.add(Integer.parseInt(n));
		return Set.copyOf(out);
	}

	private static RoomState current() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		BlockPos p = mc.player.blockPosition();
		return rooms.get(RoomMatcher.segmentOf(p.getX(), p.getZ()));
	}

	private static Set<RoomState> matchedRooms() {
		Set<RoomState> out = new HashSet<>();
		for (RoomState r : rooms.values()) if (r.matched()) out.add(r);
		return out;
	}

	private static void onClick(BlockPos pos) {
		if (!enabled()) return;
		for (RoomState r : matchedRooms()) {
			for (Spot s : r.spots) {
				if (CLICKED.contains(s.category) && s.pos.distSqr(pos) <= 2) s.found = true;
			}
		}
	}

	private static void onUnload(Entity entity) {
		if (!enabled()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		boolean item = entity instanceof ItemEntity, bat = entity instanceof Bat;
		if (!item && !bat) return;
		double reach = item ? 6 : 24, near = item ? 3 : 16;
		if (mc.player.distanceTo(entity) > reach) return;
		Vec3 at = entity.position();
		Spot best = null;
		double bestDist = near * near;
		for (RoomState r : matchedRooms()) {
			for (Spot s : r.spots) {
				if (s.found || !s.category.equals(item ? "item" : "bat")) continue;
				double d = Vec3.atCenterOf(s.pos).distanceToSqr(at);
				if (d <= bestDist) {
					bestDist = d;
					best = s;
				}
			}
		}
		if (best != null) best.found = true;
	}

	private static void onActionBar(String plain) {
		if (!enabled()) return;
		Matcher m = SECRETS.matcher(plain);
		if (!m.find()) return;
		int found = Integer.parseInt(m.group(1)), total = Integer.parseInt(m.group(2));
		RoomState room = current();
		if (room == null || !room.matched() || total == 0 || found < total) return;
		for (Spot s : room.spots) if (s.secret()) s.found = true;
	}

	/** Whether a spot should still be drawn: secrets until found, route spots until every secret they lead to is found. */
	static boolean visible(Spot s, List<Spot> all, boolean routeSpots) {
		if (s.secret()) return !s.found;
		if (!routeSpots) return false;
		Set<Integer> foundIdx = new HashSet<>();
		Set<Integer> secretIdx = new HashSet<>();
		for (Spot o : all) {
			if (!o.secret()) continue;
			secretIdx.addAll(o.indices);
			if (o.found) foundIdx.addAll(o.indices);
		}
		return routeSpotVisible(s.indices, secretIdx, foundIdx);
	}

	/**
	 * A route spot ("2/3 - Entrance") stays until every secret it leads to (2 and 3) is found; one with no
	 * number, or whose numbers match no secret, always shows. Public for the self-test.
	 */
	public static boolean routeSpotVisible(Set<Integer> spot, Set<Integer> secrets, Set<Integer> found) {
		if (spot.isEmpty()) return true;
		boolean leadsToSecret = false;
		for (int i : spot) {
			if (!secrets.contains(i)) continue;
			leadsToSecret = true;
			if (!found.contains(i)) return true;
		}
		return !leadsToSecret;
	}

	public static void render(Minecraft mc) {
		if (!enabled() || mc.player == null) return;
		RoomState room = current();
		if (room == null || !room.matched()) return;
		boolean route = SkyToolsConfig.get().dungeons.secretRouteSpots;
		for (Spot s : room.spots) {
			if (!visible(s, room.spots, route)) continue;
			Waypoints.draw(mc, s.name, s.pos, COLORS.getOrDefault(s.category, 0xBEFFFC));
		}
	}

	/** /sbr secrets: which room this is and what's left in it. */
	public static void info() {
		if (!SkyblockState.inDungeon()) {
			Notify.chat("Secret waypoints work inside dungeon rooms.");
			return;
		}
		if (!SkyToolsConfig.get().dungeons.secretWaypoints) {
			Notify.chat("Secret waypoints are turned off (Settings > Dungeons).");
			return;
		}
		RoomState room = current();
		if (room != null && room.gaveUp) {
			Notify.chat("This room isn't in the room data (the entrance, blood and fairy rooms aren't).");
			return;
		}
		if (room == null || room.match == null) {
			Notify.chat("Still working out which room this is (walk around inside it).");
			return;
		}
		if (!room.matched()) {
			Notify.chat("Still working out which room this is: " + room.match.remaining() + " possible.");
			return;
		}
		DungeonRoomData.Room r = room.match.room();
		long secrets = room.spots.stream().filter(Spot::secret).count();
		long left = room.spots.stream().filter(s -> s.secret() && !s.found).count();
		Notify.chat(Component.literal(r.name()).withStyle(ChatFormatting.GOLD)
				.append(Component.literal("  (" + room.shape + ", " + secrets + " secret" + (secrets == 1 ? "" : "s") + ", " + left + " left)").withStyle(ChatFormatting.GRAY)));
	}

	/** /sbr secrets reset: show this room's secrets again. */
	public static void resetRoom() {
		RoomState room = current();
		if (room == null || !room.matched()) {
			Notify.chat("No recognised room here.");
			return;
		}
		for (Spot s : room.spots) s.found = false;
		Notify.chat("Showing this room's secrets again.");
	}
}
