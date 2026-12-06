package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.data.ItemRepo;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Century Cakes placed on a private island. A green box means its buff isn't running, so eat it; red means
 * the buff is still on, with the time left. Each cake's buff lasts 48 hours (offline time counts too).
 * <p>
 * Cakes are recognised by their head texture (from the item list). If Hypixel shows a placed cake some
 * other way, the cake you just ate is learned from what you're looking at when the "Yum!" message arrives.
 */
public final class CenturyCakes {
	/** "Yum! You gain +3❈ Defense for 48 hours!" and "Big Yum! You refresh +3❈ Defense for 48 hours!" */
	public static final Pattern EATEN = Pattern.compile("Yum! You (?:gain|refresh) \\+[\\d.,]+\\S*\\s*(.+?) for (\\d+) hours?!");
	private static final int READY = 0x55FF55, ACTIVE = 0xFF5555;

	/** A word or two from each cake's name, and the stat it gives. */
	private static final String[][] CAKES = {
			{"crab", "Health"}, {"pet rock", "Defense"}, {"fruit", "Strength"}, {"apunch", "Strength"},
			{"potato", "Speed"}, {"barry", "Intelligence"}, {"sea emperor", "Sea Creature Chance"},
			{"next dungeon floor", "Magic Find"}, {"latest update", "Ferocity"}, {"streamer", "Pet Luck"},
			{"chocolate", "Farming Fortune"}, {"cloudy", "Foraging Fortune"}, {"hype", "Mining Fortune"},
			{"undead", "Vitality"}, {"not-a-lie", "True Defense"}, {"tfir", "Rift Time"},
			{"corpse", "Cold Resistance"}, {"seven seas", "Treasure Chance"}, {"starborn", "Hunting Fortune"},
			{"long-expired", "Sweep"}, {"hephaestus", "Tracking"},
	};

	private record Cake(AABB box, String stat) {}

	private static List<Cake> cakes = List.of();
	private static Map<String, String> textures = Map.of();
	private static int texturesFrom = -1;

	private CenturyCakes() {}

	private static boolean here() {
		return SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("dynamic");
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().misc.centuryCakes) return;
			Matcher m = EATEN.matcher(plain);
			if (m.find()) onEaten(statKey(m.group(1)), Integer.parseInt(m.group(2)));
		});
	}

	/** "❈ Defense" -> "defense". Public for the self-test. */
	public static String statKey(String stat) {
		return stat.replaceAll("[^A-Za-z ]", "").trim().toLowerCase(Locale.ROOT);
	}

	/** The stat a cake gives, from its name ("Pet Rock Century Cake" -> "Defense"), or null. Public for the self-test. */
	public static String statForName(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		if (!l.contains("cake") && !l.contains("ekac")) return null;
		for (String[] c : CAKES) if (l.contains(c[0])) return c[1];
		return null;
	}

	private static void onEaten(String stat, int hours) {
		SkyToolsConfig.Misc cfg = SkyToolsConfig.get().misc;
		cfg.cakeBuffs.put(stat, System.currentTimeMillis() + hours * 3_600_000L);
		learn(stat);
		SkyToolsConfig.save();
	}

	/** Remembers the cake you're looking at, in case its texture wasn't known. */
	private static void learn(String stat) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !here()) return;
		SkyToolsConfig.Misc cfg = SkyToolsConfig.get().misc;
		HitResult hit = mc.hitResult;
		if (hit instanceof EntityHitResult e && e.getEntity() instanceof ArmorStand stand) {
			String tex = SkyblockItems.headTexture(stand.getItemBySlot(EquipmentSlot.HEAD));
			if (!tex.isEmpty()) {
				if (!stat.equals(knownTextures().get(tex))) cfg.cakeTextures.put(tex, stat);
				return;
			}
			cfg.cakeSpots.put(key(BlockPos.containing(headCenter(stand))), stat);
		} else if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
			if (mc.level.getBlockEntity(b.getBlockPos()) instanceof SkullBlockEntity skull) {
				String tex = SkyblockItems.profileTexture(skull.getOwnerProfile());
				if (!tex.isEmpty()) {
					if (!stat.equals(knownTextures().get(tex))) cfg.cakeTextures.put(tex, stat);
					return;
				}
			}
			cfg.cakeSpots.put(key(b.getBlockPos()), stat);
		}
	}

	/** Head texture -> stat, for every Century Cake in the item list. */
	private static Map<String, String> knownTextures() {
		if (texturesFrom != ItemRepo.count()) {
			Map<String, String> out = new HashMap<>();
			for (ItemRepo.Info info : ItemRepo.all()) {
				if (!info.id().startsWith("EPOCH_CAKE") || info.skin().isEmpty()) continue;
				String stat = statForName(info.name());
				String tex = SkyblockItems.textureHash(info.skin());
				if (stat != null && !tex.isEmpty()) out.put(tex, statKey(stat));
			}
			textures = Map.copyOf(out);
			texturesFrom = ItemRepo.count();
		}
		return textures;
	}

	private static String statFor(String texture) {
		if (texture.isEmpty()) return null;
		String learned = SkyToolsConfig.get().misc.cakeTextures.get(texture);
		return learned != null ? learned : knownTextures().get(texture);
	}

	/** Finds the cakes around you, once a second. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.player.tickCount % 20 != 0) return;
		if (!here() || !SkyToolsConfig.get().misc.centuryCakes) {
			cakes = List.of();
			return;
		}
		List<Cake> out = new ArrayList<>();
		AABB area = mc.player.getBoundingBox().inflate(64, 32, 64);
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, s -> !s.getItemBySlot(EquipmentSlot.HEAD).isEmpty())) {
			String stat = statFor(SkyblockItems.headTexture(stand.getItemBySlot(EquipmentSlot.HEAD)));
			if (stat != null) out.add(new Cake(AABB.ofSize(headCenter(stand), 0.65, 0.65, 0.65), stat));
		}
		int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (var be : chunk.getBlockEntities().values()) {
					if (!(be instanceof SkullBlockEntity skull)) continue;
					String stat = statFor(SkyblockItems.profileTexture(skull.getOwnerProfile()));
					if (stat != null) out.add(new Cake(new AABB(be.getBlockPos()).deflate(0.2), stat));
				}
			}
		}
		for (Map.Entry<String, String> spot : SkyToolsConfig.get().misc.cakeSpots.entrySet()) {
			BlockPos p = parse(spot.getKey());
			if (p == null || p.distToCenterSqr(mc.player.position()) > 96 * 96) continue;
			Vec3 c = Vec3.atCenterOf(p);
			if (out.stream().noneMatch(k -> k.box().getCenter().distanceToSqr(c) < 1.5)) {
				out.add(new Cake(AABB.ofSize(c, 0.8, 0.8, 0.8), spot.getValue()));
			}
		}
		cakes = List.copyOf(out);
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (cakes.isEmpty() || !here() || !SkyToolsConfig.get().misc.centuryCakes) return;
		Map<String, Long> buffs = SkyToolsConfig.get().misc.cakeBuffs;
		long now = System.currentTimeMillis();
		for (Cake cake : cakes) {
			long left = buffs.getOrDefault(cake.stat(), 0L) - now;
			String name = title(cake.stat());
			if (left > 0) Waypoints.drawBox(mc, name + " · " + timeLeft(left), cake.box(), ACTIVE, ACTIVE);
			else Waypoints.drawBox(mc, name, cake.box(), READY, READY);
		}
	}

	/** "31h", "42m". Public for the self-test. */
	public static String timeLeft(long ms) {
		long minutes = Math.max(1, ms / 60_000);
		return minutes >= 60 ? (minutes / 60) + "h" : minutes + "m";
	}

	private static String title(String stat) {
		StringBuilder b = new StringBuilder();
		for (String w : stat.split(" ")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return b.toString();
	}

	/** Where the head of an armor stand is drawn (markers and small stands included). */
	private static Vec3 headCenter(ArmorStand stand) {
		double y = stand.isMarker() ? stand.getY() + (stand.isSmall() ? 0.89 : 1.78) : stand.getEyeY();
		return new Vec3(stand.getX(), y, stand.getZ());
	}

	private static String key(BlockPos p) {
		return p.getX() + "," + p.getY() + "," + p.getZ();
	}

	private static BlockPos parse(String key) {
		String[] parts = key.split(",");
		if (parts.length != 3) return null;
		try {
			return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
