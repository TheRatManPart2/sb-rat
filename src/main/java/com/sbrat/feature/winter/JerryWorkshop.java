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
import net.minecraft.world.entity.item.ItemEntity;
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
 */
public final class JerryWorkshop {
	private static final int TREASURE = 0x55FFFF;
	private static final int GIFT = 0xFFFFFF;
	/** The White Gift's head texture (from the NotEnoughUpdates item data). */
	public static final String WHITE_GIFT = "10f5398510b1a05afc5b201ead8bfc583e57d7202f5193b0b761fcbd0ae2";
	/** "... (5/20)" in the chat line you get for opening a hidden White Gift. */
	public static final java.util.regex.Pattern GIFT_COUNT = java.util.regex.Pattern.compile("\\((\\d+)/20\\)");
	private static java.util.List<BlockPos> gifts = java.util.List.of();
	/** Gifts seen in the last scan: one is only remembered once it's still there a second later. */
	private static java.util.Set<BlockPos> lastScan = java.util.Set.of();
	private static boolean cleanedSaved;
	private static int giftsFound = -1;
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

	/** In the Glacial Cave, where the frozen treasures are (the sidebar's location line). */
	private static boolean inGlacialCave() {
		return onIsland() && SkyblockState.location().equalsIgnoreCase("Glacial Cave");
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
		// Right-clicking a White Gift opens it: hide it straight away.
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) giftClicked(new net.minecraft.world.phys.Vec3(entity.getX(), entity.getEyeY(), entity.getZ()));
			return net.minecraft.world.InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) giftClicked(net.minecraft.world.phys.Vec3.atCenterOf(hit.getBlockPos()));
			return net.minecraft.world.InteractionResult.PASS;
		});
	}

	/** You right-clicked something: if it's a White Gift (or right by one), it's opened, so stop showing it. */
	private static void giftClicked(net.minecraft.world.phys.Vec3 at) {
		if (!onIsland() || !SkyToolsConfig.get().winter.giftFinder) return;
		BlockPos gift = nearestGift(at, 2.5);
		if (gift == null) return;
		var found = SkyToolsConfig.get().winter.whiteGiftsFound;
		String key = gift.getX() + "," + gift.getY() + "," + gift.getZ();
		if (!found.contains(key)) {
			found.add(key);
			SkyToolsConfig.save();
		}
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
		if (!plain.toLowerCase(Locale.ROOT).contains("gift")) return -1;
		java.util.regex.Matcher m = GIFT_COUNT.matcher(plain);
		return m.find() ? Integer.parseInt(m.group(1)) : -1;
	}

	/** You opened a White Gift: count it, and hide the gift right next to you from now on. */
	private static void onGiftChat(String plain) {
		int n = giftsFound(plain);
		if (n < 0) return;
		var found = SkyToolsConfig.get().winter.whiteGiftsFound;
		if (n <= 1 && found.size() > 1) found.clear(); // a new SkyBlock year: they're all back
		giftsFound = n;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		BlockPos nearest = nearestGift(mc.player.position(), 8);
		if (nearest != null) found.add(nearest.getX() + "," + nearest.getY() + "," + nearest.getZ());
		SkyToolsConfig.save();
	}

	/** Looks for White Gifts nearby, once a second: worn by armor stands, or placed as heads. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.player.tickCount % 20 != 0) return;
		SkyToolsConfig.Winter cfg = SkyToolsConfig.get().winter;
		int year = com.sbrat.feature.calendar.SkyblockTime.at(System.currentTimeMillis()).year();
		if (cfg.whiteGiftsYear != year) {
			if (newGiftYear(cfg.whiteGiftsYear, year)) {
				cfg.whiteGiftsFound.clear();
				cfg.whiteGiftsSeen.clear();
				giftsFound = -1;
			}
			cfg.whiteGiftsYear = year;
			SkyToolsConfig.save();
		}
		if (!onIsland() || !cfg.giftFinder) {
			gifts = java.util.List.of();
			return;
		}
		if (!cleanedSaved) {
			// Older versions also remembered gifts players placed for each other, a cluster of spots side by side.
			cleanedSaved = true;
			boolean seenChanged = cfg.whiteGiftsSeen.retainAll(dropClusters(cfg.whiteGiftsSeen));
			boolean foundChanged = cfg.whiteGiftsFound.retainAll(dropClusters(cfg.whiteGiftsFound));
			if (seenChanged || foundChanged) SkyToolsConfig.save();
		}
		java.util.List<BlockPos> out = new java.util.ArrayList<>();
		AABB area = mc.player.getBoundingBox().inflate(96, 48, 96);
		// Not hidden gifts: White Gifts frozen in the Glacial Cave's ice (frozen treasure), and gifts players
		// place for each other (they have "From:" and "To:" tags floating over them).
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area,
				s -> wearsWhiteGift(s) && !isFrozenTreasure(s) && !isPlacedGift(s))) {
			out.add(BlockPos.containing(headCentre(stand)));
		}
		int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
		for (int dx = -6; dx <= 6; dx++) {
			for (int dz = -6; dz <= 6; dz++) {
				var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (var be : chunk.getBlockEntities().values()) {
					if (be instanceof net.minecraft.world.level.block.entity.SkullBlockEntity skull
							&& WHITE_GIFT.equals(com.sbrat.util.SkyblockItems.profileTexture(skull.getOwnerProfile()))) out.add(be.getBlockPos());
				}
			}
		}
		// Far-away gifts aren't sent to you, so keep showing the ones you've already come across this year.
		boolean changed = false;
		java.util.Set<BlockPos> previous = lastScan;
		lastScan = java.util.Set.copyOf(out);
		for (BlockPos p : out) {
			String key = p.getX() + "," + p.getY() + "," + p.getZ();
			if (previous.contains(p) && !cfg.whiteGiftsSeen.contains(key) && cfg.whiteGiftsSeen.size() < 60) {
				cfg.whiteGiftsSeen.add(key);
				changed = true;
			}
		}
		if (changed) SkyToolsConfig.save();
		for (String key : cfg.whiteGiftsSeen) {
			BlockPos p = parse(key);
			if (p != null && !out.contains(p)) out.add(p);
		}
		gifts = java.util.List.copyOf(out);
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

	/**
	 * Saved gift spots without the ones that sit within 2 blocks of another: the 20 hidden gifts are far apart,
	 * so a cluster is gifts players placed for each other. Public for the self-test.
	 */
	public static java.util.List<String> dropClusters(java.util.List<String> keys) {
		java.util.List<BlockPos> spots = new java.util.ArrayList<>();
		for (String k : keys) spots.add(parse(k));
		java.util.List<String> out = new java.util.ArrayList<>();
		for (int i = 0; i < keys.size(); i++) {
			BlockPos p = spots.get(i);
			if (p == null) continue;
			boolean clustered = false;
			for (int j = 0; j < spots.size() && !clustered; j++) {
				BlockPos q = spots.get(j);
				clustered = j != i && q != null && !q.equals(p) && Math.abs(q.getX() - p.getX()) <= 2
						&& Math.abs(q.getY() - p.getY()) <= 2 && Math.abs(q.getZ() - p.getZ()) <= 2;
			}
			if (!clustered) out.add(keys.get(i));
		}
		return out;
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
		AABB area = mc.player.getBoundingBox().inflate(64, 32, 64);

		if (cfg.frozenTreasure && inGlacialCave()) {
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, JerryWorkshop::isFrozenTreasure)) {
				ItemStack item = treasureItem(stand);
				com.sbrat.data.ItemRepo.Info info = com.sbrat.data.ItemRepo.get(treasureId(item));
				String name = info != null ? Text.strip(info.name()) : Text.strip(item.getHoverName());
				if (name.isBlank() || name.equals("Player Head") || name.equals("Head")) name = "Frozen Treasure";
				int rarity = info != null && info.tier() != null ? com.sbrat.util.SkyblockItems.rarityColor(info.tier()) : -1;
				int color = rarity >= 0 ? rarity : TREASURE;
				BlockPos ice = isIce(mc.level, treasureBlock(stand)) ? treasureBlock(stand) : iceBlock(mc.level, headCentre(stand));
				Waypoints.drawBox(mc, name, new AABB(ice), color, color);
			}
		}
		if (cfg.giftFinder) {
			String label = "White Gift" + (giftsFound >= 0 ? " (" + giftsFound + "/20)" : "");
			for (BlockPos p : gifts) {
				if (cfg.whiteGiftsFound.contains(p.getX() + "," + p.getY() + "," + p.getZ())) continue;
				Waypoints.draw(mc, label, p, GIFT);
			}
		}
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
