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
import net.minecraft.world.level.Level;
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
 * its bat, or when the action bar's secret count goes up while you're at it; every secret goes once the action
 * bar says the room's are all found. Found secrets stay gone for the rest of the run.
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
		/** When it was marked found by what you clicked or picked up (0 = not that way, or already counted). */
		long uncountedSince;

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
		/** Found from afar (for the map) rather than by walking in; how far its block sweep has got. */
		boolean remote;
		int sweep;
		/** The action bar's "found/total Secrets" the last time you were in this room (-1: never). */
		int barFound = -1, barTotal = -1;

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
	/** Every secret found this run (block positions), so it stays gone even if its room is recognised again. */
	private static final LongOpenHashSet foundThisRun = new LongOpenHashSet();
	/** The room the action bar's "3/7 Secrets" last belonged to, and what it said. */
	private static RoomState countRoom;
	private static int countFound = -1, countTotal = -1;
	private static ClientLevel lastLevel;
	private static long outsideSince;
	private static boolean failureShown;
	/** Segments already tried from afar (each is tried once; walking in tries again the normal way). */
	private static final Set<Seg> remoteTried = new HashSet<>();
	/** The room being recognised from afar for the map, and when to look for the next one. */
	private static RoomState remoteRoom;
	private static long nextRemotePick;
	/** Segments to skip from afar for a moment because part of their room wasn't loaded yet. */
	private static final Map<Seg, Long> remoteWait = new HashMap<>();
	/** Room blocks swept from afar: y 69–104 (the floor below is the same in every room). */
	private static final int SWEEP_Y = 69, SWEEP_H = 36, SWEEP_SEG = 31 * 31 * SWEEP_H;
	/** A prime bigger than any room's sweep, so stepping by it visits every block once in a scattered order. */
	private static final int SWEEP_STEP = 1_000_003;

	/** What the map shows for a room: its segments and how many secrets are found out of its total. */
	public record RoomSecrets(Set<Seg> segs, int found, int total) {}

	private SecretWaypoints() {}

	public static void init() {
		DungeonRoomData.onFirstDownload(() -> Minecraft.getInstance().execute(() ->
				Notify.chat("Downloading dungeon room data for secret waypoints. It's about 16 MB and only happens once.")));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) onClick(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> onUnload(entity));
		ChatBus.onActionBar((message, plain) -> onActionBar(plain));
	}

	/** Boxes in the world. */
	private static boolean enabled() {
		return SkyToolsConfig.get().dungeons.secretWaypoints && SkyblockState.inDungeon();
	}

	/** Room recognition and secret tracking: for the waypoints, or for the counts on the dungeon map. */
	private static boolean tracking() {
		return SkyblockState.inDungeon() && (SkyToolsConfig.get().dungeons.secretWaypoints || mapCounts());
	}

	private static boolean mapCounts() {
		SkyToolsConfig.Dungeons d = SkyToolsConfig.get().dungeons;
		return d.dungeonMap && d.mapSecretCounts;
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			reset();
		}
		if (!tracking() || mc.player == null || mc.level == null) {
			if (outsideSince == 0) outsideSince = System.currentTimeMillis();
			else if (System.currentTimeMillis() - outsideSince > 120_000L && DungeonRoomData.loaded()) DungeonRoomData.unload();
			return;
		}
		outsideSince = 0;
		BlockPos p = mc.player.blockPosition();
		Seg seg = RoomMatcher.segmentOf(p.getX(), p.getZ());
		if (!RoomMatcher.onGrid(seg)) return;
		if (mapCounts()) scanRemote(mc, p);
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
		room.remote = false; // you're in it now: a mismatch counts like any other
		scan(mc, room, p);
	}

	/**
	 * For the map: recognises the other rooms in loaded chunks, one at a time, nearest first, by sweeping a
	 * few hundred of their blocks each tick. A room that doesn't match is left alone until you walk into it.
	 */
	private static void scanRemote(Minecraft mc, BlockPos p) {
		RoomState r = remoteRoom;
		if (r != null && (rooms.get(r.segs.iterator().next()) != r || r.gaveUp || r.match != null
				&& r.match.state() == State.MATCHED || r.sweep >= r.segs.size() * SWEEP_SEG)) {
			remoteRoom = r = null;
		}
		long now = System.currentTimeMillis();
		if (r == null) {
			if (now < nextRemotePick) return;
			nextRemotePick = now + 1_000L;
			r = remoteRoom = pickRemote(mc.level, p, now);
			if (r == null) return;
		}
		if (!ready(r, now)) return;
		ClientLevel level = mc.level;
		List<Seg> segs = new ArrayList<>(r.segs);
		int total = segs.size() * SWEEP_SEG;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int reads = 0; reads < 400 && r.sweep < total; reads++) {
			int i = sweepIndex(r.sweep++, total);
			Seg s = segs.get(i / SWEEP_SEG);
			int rest = i % SWEEP_SEG;
			pos.set(s.x() + rest % 31, SWEEP_Y + rest / 961, s.z() + rest % 961 / 31);
			if (!RoomMatcher.notInDoorway(pos)) continue;
			int id = idOf(level.getBlockState(pos).getBlock());
			if (id == 0 || !r.checked.add(pos.asLong())) continue;
			if (!check(r, pos.immutable(), id)) return;
		}
	}

	/** The k-th block of a room's sweep, out of {@code total}: every block once, spread over the room. Public for the unit test. */
	public static int sweepIndex(int k, int total) {
		return (int) ((long) k * SWEEP_STEP % total);
	}

	/** The nearest loaded room segment nobody has tried yet, as a new room, or null. */
	private static RoomState pickRemote(ClientLevel level, BlockPos p, long now) {
		Seg best = null;
		double bestD = Double.MAX_VALUE;
		for (int i = 0; i < RoomMatcher.GRID_SEGMENTS; i++) {
			for (int j = 0; j < RoomMatcher.GRID_SEGMENTS; j++) {
				Seg s = new Seg(RoomMatcher.GRID_MIN + i * 32, RoomMatcher.GRID_MIN + j * 32);
				if (rooms.containsKey(s) || remoteTried.contains(s) || now < remoteWait.getOrDefault(s, 0L)) continue;
				int cx = s.x() + 15, cz = s.z() + 15;
				if (!level.getChunkSource().hasChunk(cx >> 4, cz >> 4)) continue;
				double d = (cx - p.getX()) * (double) (cx - p.getX()) + (cz - p.getZ()) * (double) (cz - p.getZ());
				if (d < bestD) {
					bestD = d;
					best = s;
				}
			}
		}
		if (best == null) return null;
		if (level.getBlockState(new BlockPos(best.x() + 15, 67, best.z() + 15)).isAir()) { // no floor: not a room
			remoteTried.add(best);
			return null;
		}
		Set<Seg> segs = segmentsAt(level, best);
		if (segs == null) { // part of it isn't loaded yet: try the others first
			remoteWait.put(best, now + 10_000L);
			return null;
		}
		remoteTried.addAll(segs);
		String shape = RoomMatcher.shape(segs);
		if (shape == null) return null;
		for (Seg s : segs) if (rooms.containsKey(s)) return null;
		RoomState room = new RoomState(segs, shape);
		room.remote = true;
		for (Seg s : segs) {
			room.gaveUp |= failures.getOrDefault(s, 0) >= GIVE_UP_AFTER;
			rooms.put(s, room);
		}
		return room;
	}

	private static void reset() {
		rooms.clear();
		failures.clear();
		cooldown.clear();
		foundThisRun.clear();
		remoteTried.clear();
		remoteWait.clear();
		remoteRoom = null;
		countRoom = null;
		countFound = countTotal = -1;
	}

	/** Marks a secret found for the rest of the run. {@code direct}: you clicked or picked it up just now. */
	private static void markFound(Spot s, boolean direct) {
		if (s.found) return;
		s.found = true;
		s.uncountedSince = direct ? System.currentTimeMillis() : 0;
		foundThisRun.add(s.pos.asLong());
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
	static Boolean joined(Level level, Seg s, int dx, int dz) {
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
		if (!ready(room, System.currentTimeMillis())) return;
		ClientLevel level = mc.level;
		int budget = 300;
		for (BlockPos pos : BlockPos.betweenClosed(p.offset(-5, -5, -5), p.offset(5, 5, 5))) {
			if (pos.getY() < 0 || pos.getY() > 255) continue;
			if (!room.segs.contains(RoomMatcher.segmentOf(pos.getX(), pos.getZ())) || !RoomMatcher.notInDoorway(pos)) continue;
			if (!room.checked.add(pos.asLong())) continue;
			int id = idOf(level.getBlockState(pos).getBlock());
			if (id == 0) continue;
			if (!check(room, pos.immutable(), id) || --budget <= 0) return;
		}
	}

	/** Whether the room's candidates are loaded (starting the download if they aren't). */
	private static boolean ready(RoomState room, long now) {
		if (room.gaveUp || now < room.waitUntil) return false;
		if (room.match != null) return room.match.state() != State.MATCHED && room.match.state() != State.FAILED;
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
				return false;
			}
			if (!f.isDone()) return false;
			data.addAll(f.join());
		}
		room.match = new RoomMatcher.Match(room.segs, room.shape, data);
		return true;
	}

	/** Checks one block against the room's candidates. False once there's nothing more to check (matched or failed). */
	private static boolean check(RoomState room, BlockPos pos, int id) {
		State before = room.match.state();
		State after = room.match.check(pos, id);
		if (after == State.DOUBLE_CHECKING && before == State.MATCHING) room.spots = spots(room.match);
		if (after == State.FAILED) {
			fail(room);
			return false;
		}
		if (after == State.MATCHED) {
			room.checked.clear();
			room.checked.trim();
			return false;
		}
		return true;
	}

	/** No known room fits: forget it and look again in a few seconds (it may have been the wrong shape). */
	private static void fail(RoomState room) {
		long retry = System.currentTimeMillis() + 2_500L;
		for (Seg s : room.segs) {
			rooms.remove(s);
			// From afar a room can fail because of a block your team changed: that doesn't count against it.
			if (!room.remote) failures.merge(s, 1, Integer::sum);
			cooldown.put(s, retry);
		}
	}

	private static List<Spot> spots(RoomMatcher.Match m) {
		List<Spot> out = new ArrayList<>();
		for (DungeonRoomData.Secret s : m.room().secrets()) {
			BlockPos pos = RoomMatcher.toWorld(m.dir(), m.cornerX(), m.cornerZ(), s.x(), s.y(), s.z());
			Spot spot = new Spot(s.name(), s.category(), pos, indices(s.name()));
			spot.found = foundThisRun.contains(pos.asLong());
			out.add(spot);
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
		if (!tracking()) return;
		for (RoomState r : matchedRooms()) {
			for (Spot s : r.spots) {
				if (CLICKED.contains(s.category) && s.pos.distSqr(pos) <= 2) markFound(s, true);
			}
		}
	}

	private static void onUnload(Entity entity) {
		if (!tracking()) return;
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
		if (best != null) markFound(best, true);
	}

	/**
	 * The action bar's "3/7 Secrets" for the room you're in. All found: every secret in the room goes. One more
	 * found than before: that's the secret you just got, so the closest one still showing goes (unless a click or
	 * pickup already took it off). That catches secrets the click / pickup checks miss.
	 */
	private static void onActionBar(String plain) {
		if (!tracking()) return;
		Matcher m = SECRETS.matcher(plain);
		if (!m.find()) return;
		int found = Integer.parseInt(m.group(1)), total = Integer.parseInt(m.group(2));
		RoomState room = current();
		if (room == null) return;
		room.barFound = found;
		room.barTotal = total;
		if (!room.matched() || total == 0) return;
		int newly = room == countRoom ? newlyFound(countFound, countTotal, found, total) : 0;
		countRoom = room;
		countFound = found;
		countTotal = total;
		if (found >= total) {
			for (Spot s : room.spots) if (s.secret()) markFound(s, false);
			return;
		}
		if (newly <= 0) return;
		long now = System.currentTimeMillis();
		// Secrets you clicked or picked up in the last few seconds are the ones Hypixel just counted.
		for (Spot s : room.spots) {
			if (newly > 0 && s.uncountedSince > 0 && now - s.uncountedSince < 5_000L) {
				s.uncountedSince = 0;
				newly--;
			}
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		for (; newly > 0; newly--) {
			Spot s = closestLeft(room, mc.player.position());
			if (s == null) break;
			markFound(s, false);
		}
	}

	/**
	 * How many secrets were just found, from the last and the new "found/total" (0 when there's no earlier count,
	 * or the total changed: that's a different room's count). Public for the self-test.
	 */
	public static int newlyFound(int lastFound, int lastTotal, int found, int total) {
		if (lastFound < 0 || lastTotal != total || found <= lastFound) return 0;
		return found - lastFound;
	}

	/** The secret still showing closest to you: within 6 blocks, or a bat within 24 (they're shot from afar). */
	private static Spot closestLeft(RoomState room, Vec3 at) {
		Spot best = null;
		double bestD = Double.MAX_VALUE;
		for (Spot s : room.spots) {
			if (!s.secret() || s.found) continue;
			double d = Vec3.atCenterOf(s.pos).distanceToSqr(at);
			double max = s.category.equals("bat") ? 24 * 24 : 6 * 6;
			if (d <= max && d < bestD) {
				bestD = d;
				best = s;
			}
		}
		return best;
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

	/**
	 * For the map: the secrets of the room at a grid segment, or null while it isn't known. The action bar's
	 * count wins once you've been in the room; before that it's the room data's total and what you've found.
	 */
	public static RoomSecrets secretsAt(Seg seg) {
		RoomState r = rooms.get(seg);
		if (r == null) return null;
		if (r.barTotal >= 0) return new RoomSecrets(r.segs, Math.min(r.barFound, r.barTotal), r.barTotal);
		if (!r.matched()) return null;
		int total = 0, found = 0;
		for (Spot s : r.spots) {
			if (!s.secret()) continue;
			total++;
			if (s.found) found++;
		}
		return new RoomSecrets(r.segs, found, total);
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

	/** Settings › Dungeons › This room: which room this is and what's left in it. */
	public static void info() {
		if (!SkyblockState.inDungeon()) {
			Notify.chat("Secret waypoints only work inside a dungeon room.");
			return;
		}
		if (!SkyToolsConfig.get().dungeons.secretWaypoints) {
			Notify.chat("Secret waypoints are turned off. You can switch them on in Settings › Dungeons.");
			return;
		}
		RoomState room = current();
		if (room != null && room.gaveUp) {
			Notify.chat("SB-Rat doesn't have secrets for this room (the entrance, blood and fairy rooms have none).");
			return;
		}
		if (room == null || room.match == null) {
			Notify.chat("Still figuring out which room this is. Walk around inside it for a moment.");
			return;
		}
		if (!room.matched()) {
			Notify.chat("Still figuring out which room this is (" + room.match.remaining() + " could match). Walk around a bit more.");
			return;
		}
		DungeonRoomData.Room r = room.match.room();
		long secrets = room.spots.stream().filter(Spot::secret).count();
		long left = room.spots.stream().filter(s -> s.secret() && !s.found).count();
		Notify.chat(Component.literal(r.name()).withStyle(ChatFormatting.GOLD)
				.append(Component.literal("  (" + room.shape + ", " + secrets + " secret" + (secrets == 1 ? "" : "s") + ", " + left + " left)").withStyle(ChatFormatting.GRAY)));
	}
}
