package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.data.ItemRepo;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * Cakes are recognised by their head texture (from the item list), whether Hypixel shows them on an armor
 * stand, an item display, an item frame or as a placed head. If one isn't, the cake you just ate (what you
 * right-clicked, or are looking at, when the "Yum!" message arrives) is remembered from then on.
 */
public final class CenturyCakes {
	/** "Yum! You gain +3❈ Defense for 48 hours!" and "Big Yum! You refresh +3❈ Defense for 48 hours!" */
	public static final Pattern EATEN = Pattern.compile(
			"(?i)Yum! You (?:gain(?:ed)?|refresh(?:ed)?) \\+?([\\d.,]+)\\S*\\s*(.+?) for (\\d+) hours?");
	private static final int READY = 0x55FF55, ACTIVE = 0xFF5555;
	private static final long CLICK_WINDOW_MS = 3000;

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
	private static Vec3 lastClick;
	private static long lastClickAt;

	private CenturyCakes() {}

	/** On a private island (yours or someone else's). Falls back to the sidebar if /locraw hasn't answered. */
	private static boolean here() {
		if (!SkyblockState.inSkyblock()) return false;
		if (Locraw.mode().equalsIgnoreCase("dynamic")) return true;
		String area = SkyblockState.area().toLowerCase(Locale.ROOT);
		return area.equals("private island") || area.equals("your island") || area.endsWith("'s island")
				|| Locraw.mode().isEmpty() && area.isEmpty();
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().misc.centuryCakes) return;
			Matcher m = EATEN.matcher(plain);
			if (m.find() && !plain.contains(": ")) onEaten(statKey(m.group(2)), Integer.parseInt(m.group(3)));
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) clicked(hit != null ? hit.getLocation() : centre(entity));
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) clicked(Vec3.atCenterOf(hit.getBlockPos()));
			return InteractionResult.PASS;
		});
	}

	private static void clicked(Vec3 at) {
		lastClick = at;
		lastClickAt = System.currentTimeMillis();
	}

	/** "❈ Defense" -> "defense". Public for the self-test. */
	public static String statKey(String stat) {
		return stat.replaceAll("[^A-Za-z ]", "").trim().replaceAll(" +", " ").toLowerCase(Locale.ROOT);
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

	/** Remembers the cake you just ate (what you clicked, or are looking at), in case it wasn't recognised. */
	private static void learn(String stat) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !here()) return;
		Vec3 at = System.currentTimeMillis() - lastClickAt < CLICK_WINDOW_MS ? lastClick : null;
		if (at == null) {
			HitResult hit = mc.hitResult;
			if (hit instanceof EntityHitResult e) at = centre(e.getEntity());
			else if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) at = Vec3.atCenterOf(b.getBlockPos());
		}
		if (at == null || at.distanceToSqr(mc.player.position()) > 8 * 8) return;
		SkyToolsConfig.Misc cfg = SkyToolsConfig.get().misc;
		String tex = nearestTexture(mc, at);
		if (!tex.isEmpty()) {
			if (!stat.equals(knownTextures().get(tex))) cfg.cakeTextures.put(tex, stat);
		} else {
			cfg.cakeSpots.put(key(BlockPos.containing(at)), stat);
		}
	}

	/** The head texture shown closest to a spot (within 1.75 blocks), or "". */
	private static String nearestTexture(Minecraft mc, Vec3 at) {
		String best = "";
		double bestD = 1.75 * 1.75;
		for (Entity e : mc.level.getEntities((Entity) null, AABB.ofSize(at, 5, 5, 5), e -> true)) {
			String tex = SkyblockItems.headTexture(shownItem(e));
			double d = centre(e).distanceToSqr(at);
			if (!tex.isEmpty() && d < bestD) {
				best = tex;
				bestD = d;
			}
		}
		BlockPos p = BlockPos.containing(at);
		for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) {
			if (mc.level.getBlockEntity(q) instanceof SkullBlockEntity skull) {
				String tex = SkyblockItems.profileTexture(skull.getOwnerProfile());
				double d = Vec3.atCenterOf(q).distanceToSqr(at);
				if (!tex.isEmpty() && d < bestD) {
					best = tex;
					bestD = d;
				}
			}
		}
		return best;
	}

	/** A player head an entity wears, holds, displays or frames, or EMPTY. */
	private static ItemStack shownItem(Entity e) {
		if (e instanceof Display.ItemDisplay d) return d.getItemStack();
		if (e instanceof ItemFrame f) return f.getItem();
		if (e instanceof LivingEntity l) {
			for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND}) {
				ItemStack s = l.getItemBySlot(slot);
				if (s.is(Items.PLAYER_HEAD)) return s;
			}
		}
		return ItemStack.EMPTY;
	}

	/** Where an entity's head item is drawn: an armor stand's head, a mob's eyes, a display or frame's middle. */
	private static Vec3 centre(Entity e) {
		if (e instanceof ArmorStand stand) {
			double y = stand.isMarker() ? stand.getY() + (stand.isSmall() ? 0.89 : 1.78) : stand.getEyeY();
			return new Vec3(stand.getX(), y, stand.getZ());
		}
		if (e instanceof LivingEntity l) return l.getEyePosition();
		return e.getBoundingBox().getCenter();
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
		for (Entity e : mc.level.getEntities((Entity) null, area, e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
			String stat = statFor(SkyblockItems.headTexture(shownItem(e)));
			if (stat != null) add(out, new Cake(AABB.ofSize(centre(e), 0.65, 0.65, 0.65), stat));
		}
		int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (var be : chunk.getBlockEntities().values()) {
					if (!(be instanceof SkullBlockEntity skull)) continue;
					String stat = statFor(SkyblockItems.profileTexture(skull.getOwnerProfile()));
					if (stat != null) add(out, new Cake(new AABB(be.getBlockPos()).deflate(0.2), stat));
				}
			}
		}
		for (Map.Entry<String, String> spot : SkyToolsConfig.get().misc.cakeSpots.entrySet()) {
			BlockPos p = parse(spot.getKey());
			if (p == null || p.distToCenterSqr(mc.player.position()) > 96 * 96) continue;
			add(out, new Cake(AABB.ofSize(Vec3.atCenterOf(p), 0.8, 0.8, 0.8), spot.getValue()));
		}
		cakes = List.copyOf(out);
	}

	/** Adds a cake unless one is already boxed right there (a cake can be several entities). */
	private static void add(List<Cake> out, Cake cake) {
		Vec3 c = cake.box().getCenter();
		if (out.stream().noneMatch(k -> k.box().getCenter().distanceToSqr(c) < 1.0)) out.add(cake);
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
