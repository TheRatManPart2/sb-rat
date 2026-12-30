package com.sbrat.feature.winter;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Locale;
import java.util.Set;

/**
 * Jerry's Workshop (the winter island):
 * <ul>
 *   <li><b>Sea creature popup</b> — a big title + sound when a Reindrake, Yeti or Nutcracker appears;</li>
 *   <li><b>Frozen treasures</b> — the items frozen in the ice of the Glacial Cave are outlined with their
 *       name, so you know which ice to break (and they vanish once taken);</li>
 *   <li><b>White Gift finder</b> — the 20 hidden White Gifts, with how many you've found (#/20).</li>
 * </ul>
 * Players give each other White Gifts all the time, and those look just like the hidden ones. So a gift only
 * shows while it sits on its own (placed gifts pile up side by side and carry "From:" / "To:" tags) for a few
 * seconds, and a spot is only remembered once Hypixel says you found a hidden gift there. The hidden gifts are
 * in the same places every year, so remembered spots come back each new year.
 */
public final class JerryWorkshop {
	private static final int TREASURE = 0x55FFFF;
	private static final int GIFT = 0xFFFFFF;
	/** The White Gift's head texture (from the NotEnoughUpdates item data). */
	public static final String WHITE_GIFT = "10f5398510b1a05afc5b201ead8bfc583e57d7202f5193b0b761fcbd0ae2";
	/** "... (5/20)" in the chat line you get for opening a hidden White Gift. */
	public static final java.util.regex.Pattern GIFT_COUNT = java.util.regex.Pattern.compile("\\((\\d+)/20\\)");
	private static java.util.List<BlockPos> gifts = java.util.List.of();
	/** When each lone gift in view was first seen at its spot (ms). */
	private static java.util.Map<BlockPos, Long> firstSeen = java.util.Map.of();
	/** Lone gifts seen in the last few seconds (ms), to tell which one you just opened. */
	private static final java.util.Map<BlockPos, Long> recentGifts = new java.util.HashMap<>();
	/** A gift has to sit still this long before it's shown (opening animations and passing gifts don't). */
	public static final long SETTLE_MS = 4_000;
	/** Two gifts this close (blocks) are placed gifts piled up at a gifting spot, never hidden ones. */
	public static final int PILE_GAP = 3;
	/**
	 * 8-block cells where the sidebar has said "Glacial Cave" this visit. Hypixel's cave area stops short of
	 * the cave's walls, so the sidebar flips to another area along the edges; near a known cave cell still counts.
	 */
	private static final java.util.Set<Long> caveCells = new java.util.HashSet<>();
	private static int giftsFound = -1;
	/** Gifts you right-clicked this visit, hidden until Hypixel confirms them or you leave the island. */
	private static final java.util.Set<BlockPos> opened = new java.util.HashSet<>();
	private static final Set<String> ICE = Set.of("ice", "packed_ice", "blue_ice");

	/** Catch message -> creature name and color. */
	private static final String[][] CREATURES = {
			{"A Reindrake forms from the depths.", "REINDRAKE", "c"},
			{"What is this creature!?", "YETI", "f"},
			{"You found a forgotten Nutcracker laying beneath the ice.", "NUTCRACKER", "6"},
	};

	private JerryWorkshop() {}

	public static boolean onIsland() {
		return SkyblockState.inSkyblock() && SkyblockState.areaIs("Jerry's Workshop");
	}

	/** In the Glacial Cave, where the frozen treasures are (the sidebar, smoothed along the cave's edges). */
	private static boolean inGlacialCave(Minecraft mc) {
		if (!onIsland() || mc.player == null) return false;
		BlockPos at = mc.player.blockPosition();
		if (SkyblockState.location().equalsIgnoreCase("Glacial Cave")) {
			caveCells.add(caveCell(at));
			return true;
		}
		return nearCave(caveCells, at);
	}

	/** The 8-block cell a block is in. Public for the self-test. */
	public static long caveCell(BlockPos p) {
		return BlockPos.asLong(p.getX() >> 3, p.getY() >> 3, p.getZ() >> 3);
	}

	/** Whether a block is in or next to one of these cells. Public for the self-test. */
	public static boolean nearCave(java.util.Set<Long> cells, BlockPos p) {
		if (cells.isEmpty()) return false;
		int cx = p.getX() >> 3, cy = p.getY() >> 3, cz = p.getZ() >> 3;
		for (int dx = -1; dx <= 1; dx++)
			for (int dy = -1; dy <= 1; dy++)
				for (int dz = -1; dz <= 1; dz++)
					if (cells.contains(BlockPos.asLong(cx + dx, cy + dy, cz + dz))) return true;
		return false;
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (onIsland()) onGiftChat(plain);
			if (!SkyToolsConfig.get().winter.seaCreatureAlert) return;
			String creature = creatureFor(plain);
			if (creature == null) return;
			Notify.title(Component.literal(creature + "!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					Component.literal("Rare sea creature spawned").withStyle(ChatFormatting.GRAY), 60);
			Notify.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.0f);
		});
		// Right-clicking a White Gift opens it: hide it straight away. Only a click on the gift itself counts:
		// right-clicking near one (Aspect of the Void, a wand, a door...) leaves it be.
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && entity instanceof ArmorStand stand && wearsWhiteGift(stand))
				giftClicked(BlockPos.containing(headCentre(stand)));
			return net.minecraft.world.InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && level.getBlockEntity(hit.getBlockPos()) instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull
					&& WHITE_GIFT.equals(com.sbrat.util.SkyblockItems.profileTexture(skull.getOwnerProfile())))
				giftClicked(hit.getBlockPos());
			return net.minecraft.world.InteractionResult.PASS;
		});
	}

	/**
	 * You right-clicked a White Gift: hide it until you leave the island. It's only remembered for good once
	 * Hypixel says you found a hidden gift (a gift a player placed for someone looks just the same).
	 */
	private static void giftClicked(BlockPos at) {
		if (!onIsland() || !SkyToolsConfig.get().winter.giftFinder) return;
		BlockPos gift = clickedGift(gifts, at);
		if (gift != null) opened.add(gift);
	}

	/** The shown gift at a clicked gift's spot (or the block next to it), or null. Public for the self-test. */
	public static BlockPos clickedGift(java.util.List<BlockPos> shown, BlockPos at) {
		for (BlockPos p : shown) if (p.distManhattan(at) <= 1) return p;
		return null;
	}

	/** The White Gift closest to a spot, within {@code range} blocks, or null. */
	private static BlockPos nearestGift(net.minecraft.world.phys.Vec3 at, double range) {
		BlockPos nearest = null;
		double best = range * range;
		for (BlockPos p : gifts) {
			double d = p.distToCenterSqr(at);
			if (d < best) {
				best = d;
				nearest = p;
			}
		}
		return nearest;
	}

	/** The gifts come back every SkyBlock year. Public for the self-test. */
	public static boolean newGiftYear(int savedYear, int year) {
		return savedYear != 0 && savedYear != year;
	}

	/**
	 * The rare winter sea creature a chat line announces, or null. Covers your own catch messages and the
	 * lobby-wide Reindrake announcement. Public for the self-test.
	 */
	public static String creatureFor(String plain) {
		String t = plain.trim();
		if (t.contains(": ")) return null; // player chat
		for (String[] c : CREATURES) if (t.equals(c[0])) return c[1];
		String l = t.toLowerCase(Locale.ROOT);
		if (l.contains("reindrake") && (l.contains("summoned") || l.contains("from the depths") || l.contains("spawned"))) return "REINDRAKE";
		return null;
	}

	/** How many hidden White Gifts a chat line says you've found ("... (5/20)"), or -1. Public for the self-test. */
	public static int giftsFound(String plain) {
		if (plain.contains(": ") || !plain.toLowerCase(Locale.ROOT).contains("gift")) return -1; // never from player chat
		java.util.regex.Matcher m = GIFT_COUNT.matcher(plain);
		return m.find() ? Integer.parseInt(m.group(1)) : -1;
	}

	/**
	 * Hypixel says you found a hidden White Gift: count it, remember where it is (for next year too) and hide it
	 * for the rest of this year. It's the lone gift you were standing by, possibly gone already.
	 */
	private static void onGiftChat(String plain) {
		int n = giftsFound(plain);
		if (n < 0) return;
		SkyToolsConfig.Winter cfg = SkyToolsConfig.get().winter;
		var found = cfg.whiteGiftsFound;
		if (n <= 1 && found.size() > 1) found.clear(); // a new SkyBlock year: they're all back
		giftsFound = n;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		long now = System.currentTimeMillis();
		BlockPos gift = null;
		double best = 6 * 6;
		for (var e : recentGifts.entrySet()) {
			double d = e.getKey().distToCenterSqr(mc.player.position());
			if (now - e.getValue() < 10_000 && d < best) {
				best = d;
				gift = e.getKey();
			}
		}
		if (gift == null) gift = nearestGift(mc.player.position(), 8);
		if (gift == null) {
			SkyToolsConfig.save();
			return;
		}
		String key = key(gift);
		if (!found.contains(key)) found.add(key);
		if (!cfg.whiteGiftSpots.contains(key) && cfg.whiteGiftSpots.size() < 30) cfg.whiteGiftSpots.add(key);
		SkyToolsConfig.save();
	}

	private static String key(BlockPos p) {
		return p.getX() + "," + p.getY() + "," + p.getZ();
	}

	/** Looks for White Gifts nearby, once a second: worn by armor stands, or placed as heads. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		if (!onIsland()) caveCells.clear();
		if (mc.player.tickCount % 20 != 0) return;
		SkyToolsConfig.Winter cfg = SkyToolsConfig.get().winter;
		int year = com.sbrat.feature.calendar.SkyblockTime.at(System.currentTimeMillis()).year();
		if (cfg.whiteGiftsYear != year) {
			if (newGiftYear(cfg.whiteGiftsYear, year)) {
				cfg.whiteGiftsFound.clear();
				giftsFound = -1;
			}
			cfg.whiteGiftsYear = year;
			SkyToolsConfig.save();
		}
		if (!onIsland() || !cfg.giftFinder) {
			gifts = java.util.List.of();
			firstSeen = java.util.Map.of();
			recentGifts.clear();
			opened.clear();
			return;
		}
		// Every White Gift in view (but not the ones frozen in the Glacial Cave's ice), and which of them are
		// gifts players placed for each other ("From:" / "To:" tags float over those).
		java.util.List<BlockPos> all = new java.util.ArrayList<>();
		java.util.Set<BlockPos> placed = new java.util.HashSet<>();
		AABB area = mc.player.getBoundingBox().inflate(96, 48, 96);
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, s -> wearsWhiteGift(s) && !isFrozenTreasure(s))) {
			BlockPos p = BlockPos.containing(headCentre(stand));
			all.add(p);
			if (isPlacedGift(stand)) placed.add(p);
		}
		int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (var be : chunk.getBlockEntities().values()) {
					if (be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull
							&& WHITE_GIFT.equals(com.sbrat.util.SkyblockItems.profileTexture(skull.getOwnerProfile()))) all.add(be.getBlockPos());
				}
			}
		}
		java.util.List<BlockPos> lone = new java.util.ArrayList<>(alone(all, PILE_GAP));
		lone.removeAll(placed);
		long now = System.currentTimeMillis();
		java.util.Map<BlockPos, Long> seen = new java.util.HashMap<>();
		for (BlockPos p : lone) {
			seen.put(p, firstSeen.getOrDefault(p, now));
			recentGifts.put(p, now);
		}
		firstSeen = seen;
		recentGifts.values().removeIf(t -> now - t > 10_000);
		java.util.List<BlockPos> out = new java.util.ArrayList<>(settled(firstSeen, now, SETTLE_MS));
		// Spots where Hypixel said you found a hidden gift: shown from anywhere, and again every new year.
		for (String key : cfg.whiteGiftSpots) {
			BlockPos p = parse(key);
			if (p != null && !out.contains(p)) out.add(p);
		}
		gifts = java.util.List.copyOf(out);
	}

	/** Gifts with no other gift within {@code gap} blocks (placed gifts pile up together). Public for the self-test. */
	public static java.util.List<BlockPos> alone(java.util.List<BlockPos> spots, int gap) {
		java.util.List<BlockPos> out = new java.util.ArrayList<>();
		for (BlockPos p : spots) {
			boolean near = false;
			for (BlockPos q : spots) {
				if (q != p && !q.equals(p) && Math.abs(q.getX() - p.getX()) <= gap && Math.abs(q.getY() - p.getY()) <= gap
						&& Math.abs(q.getZ() - p.getZ()) <= gap) {
					near = true;
					break;
				}
			}
			if (!near && !out.contains(p)) out.add(p);
		}
		return out;
	}

	/** The spots that have stayed put for at least {@code minMs}. Public for the self-test. */
	public static java.util.List<BlockPos> settled(java.util.Map<BlockPos, Long> firstSeen, long now, long minMs) {
		java.util.List<BlockPos> out = new java.util.ArrayList<>();
		for (var e : firstSeen.entrySet()) if (now - e.getValue() >= minMs) out.add(e.getKey());
		return out;
	}

	private static BlockPos parse(String key) {
		String[] parts = key.split(",");
		if (parts.length != 3) return null;
		try {
			return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** "From: [MVP+] Steve" / "To: Alex": the tags over a gift a player placed. Public for the self-test. */
	public static boolean isPlacedGiftTag(String name) {
		String t = name.trim();
		return t.startsWith("From:") || t.startsWith("To:");
	}

	/** A gift some player placed for another: its "From:" / "To:" tags float just above it. */
	private static boolean isPlacedGift(ArmorStand gift) {
		if (gift.hasCustomName() && isPlacedGiftTag(Text.strip(gift.getCustomName()))) return true;
		AABB around = gift.getBoundingBox().inflate(1.5, 3, 1.5);
		return !gift.level().getEntitiesOfClass(ArmorStand.class, around,
				s -> s != gift && s.hasCustomName() && isPlacedGiftTag(Text.strip(s.getCustomName()))).isEmpty();
	}

	private static boolean isIce(net.minecraft.world.level.Level level, BlockPos pos) {
		return ICE.contains(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath());
	}

	/** Where an armor stand's head (and what it wears) is drawn, for normal, small and marker stands. */
	private static net.minecraft.world.phys.Vec3 headCentre(ArmorStand stand) {
		double y = stand.isMarker() ? stand.getY() + (stand.isSmall() ? 0.89 : 1.78) : stand.getEyeY();
		return new net.minecraft.world.phys.Vec3(stand.getX(), y, stand.getZ());
	}

	private static boolean wearsWhiteGift(ArmorStand stand) {
		ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
		return !head.isEmpty() && (WHITE_GIFT.equals(com.sbrat.util.SkyblockItems.headTexture(head))
				|| Text.strip(head.getHoverName()).equals("White Gift"));
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (!onIsland() || mc.level == null || mc.player == null) return;
		SkyToolsConfig.Winter cfg = SkyToolsConfig.get().winter;
		if (cfg.frozenTreasure) {
			for (Treasure t : TREASURES.get()) Waypoints.drawBox(mc, t.name(), t.box(), t.color(), t.color());
		}
		if (cfg.giftFinder) {
			String label = "White Gift" + (giftsFound >= 0 ? " (" + giftsFound + "/20)" : "");
			for (BlockPos p : gifts) {
				if (opened.contains(p) || cfg.whiteGiftsFound.contains(key(p))) continue;
				Waypoints.draw(mc, label, p, GIFT);
			}
		}
	}

	private record Treasure(String name, AABB box, int color) {}

	/** The treasures in the ice around you, while you're in the Glacial Cave. */
	private static final com.sbrat.util.PerTick<java.util.List<Treasure>> TREASURES = new com.sbrat.util.PerTick<>(() -> treasures(Minecraft.getInstance()));

	private static java.util.List<Treasure> treasures(Minecraft mc) {
		java.util.List<Treasure> out = new java.util.ArrayList<>();
		if (inGlacialCave(mc)) {
			AABB area = mc.player.getBoundingBox().inflate(64, 32, 64);
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, JerryWorkshop::isFrozenTreasure)) {
				ItemStack item = treasureItem(stand);
				com.sbrat.data.ItemRepo.Info info = com.sbrat.data.ItemRepo.get(treasureId(item));
				String name = info != null ? Text.strip(info.name()) : Text.strip(item.getHoverName());
				if (name.isBlank() || name.equals("Player Head") || name.equals("Head")) name = "Frozen Treasure";
				int rarity = info != null && info.tier() != null ? com.sbrat.util.SkyblockItems.rarityColor(info.tier()) : -1;
				int color = rarity >= 0 ? rarity : TREASURE;
				BlockPos ice = isIce(mc.level, treasureBlock(stand)) ? treasureBlock(stand) : iceBlock(mc.level, headCentre(stand));
				out.add(new Treasure(name, new AABB(ice), color));
			}
		}
		return out;
	}

	/**
	 * An invisible armor stand showing an item frozen in ice: the item is in the block two above the stand's
	 * feet (or wherever its head is). Only that block counts, so a hidden gift merely sitting on or next to
	 * ice isn't taken for treasure.
	 */
	private static boolean isFrozenTreasure(ArmorStand stand) {
		if (treasureItem(stand).isEmpty() || !stand.isInvisible()) return false;
		var level = stand.level();
		return isIce(level, treasureBlock(stand)) || isIce(level, BlockPos.containing(headCentre(stand)));
	}

	/** The block a frozen treasure's item sits in: two above its stand's feet. */
	private static BlockPos treasureBlock(ArmorStand stand) {
		return stand.blockPosition().above(2);
	}

	/** What a frozen-treasure stand shows: usually on its head, sometimes in its hand. */
	private static ItemStack treasureItem(ArmorStand stand) {
		ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
		return head.isEmpty() ? stand.getItemBySlot(EquipmentSlot.MAINHAND) : head;
	}

	/** The ice block the treasure sits in: the one around the item, or the closest ice next to it. */
	private static BlockPos iceBlock(net.minecraft.world.level.Level level, net.minecraft.world.phys.Vec3 at) {
		BlockPos p = BlockPos.containing(at);
		if (isIce(level, p)) return p;
		BlockPos best = p;
		double bestD = Double.MAX_VALUE;
		for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
			double d = q.distToCenterSqr(at);
			if (d < bestD && isIce(level, q)) {
				bestD = d;
				best = q.immutable();
			}
		}
		return best;
	}

	private static java.util.Map<String, String> headIds = java.util.Map.of();
	private static int headIdsFrom = -1;

	/** The SkyBlock id of a treasure: from the item itself, or (for heads) from its texture. */
	private static String treasureId(ItemStack item) {
		String id = com.sbrat.util.SkyblockItems.skyblockId(item);
		if (!id.isEmpty()) return id;
		return headItemId(com.sbrat.util.SkyblockItems.headTexture(item));
	}

	/** The SkyBlock item whose head has this texture, or "". Public for the self-test. */
	public static String headItemId(String tex) {
		if (tex.isEmpty()) return "";
		if (headIdsFrom != com.sbrat.data.ItemRepo.count()) {
			java.util.Map<String, String> out = new java.util.HashMap<>();
			for (com.sbrat.data.ItemRepo.Info info : com.sbrat.data.ItemRepo.all()) {
				if (info.skin().isEmpty()) continue;
				String hash = com.sbrat.util.SkyblockItems.textureHash(info.skin());
				if (!hash.isEmpty()) out.putIfAbsent(hash, info.id());
			}
			headIds = java.util.Map.copyOf(out);
			headIdsFrom = com.sbrat.data.ItemRepo.count();
		}
		return headIds.getOrDefault(tex, "");
	}

	/** "White Gift", "Green Gift", "Red Gift", "Present"... Public for the self-test. */
	public static boolean isGiftName(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		return (l.endsWith(" gift") || l.equals("gift") || l.contains("present")) && !l.contains(":");
	}
}
