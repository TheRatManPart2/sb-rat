package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.data.ItemRepo;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Century Cakes placed on a private island. Each cake gets one box over the 1×2 blocks it stands in: green
 * means its buff isn't running, so eat it; red means the buff is still on, with the time left. Each buff
 * lasts 48 hours (offline time counts too).
 * <p>
 * Hypixel builds a cake from a few invisible armor stands wearing (or holding) the cake's head. Cakes are
 * recognised by that head's texture, from the item list. Only heads that are worn count for the position:
 * a held head is drawn off to the side of its stand, so that stand isn't where the cake is.
 */
public final class CenturyCakes {
	/** "Yum! You gain +3❈ Defense for 48 hours!" and "Big Yum! You refresh +3❈ Defense for 48 hours!" */
	public static final Pattern EATEN = Pattern.compile(
			"(?i)Yum! You (?:gain(?:ed)?|refresh(?:ed)?) \\+?([\\d.,]+)\\S*\\s*(.+?) for (\\d+) hours?");
	private static final int READY = 0x55FF55, ACTIVE = 0xFF5555;

	/** A word or two from each cake's name, and the stat it gives. */
	private static final String[][] CAKES = {
			{"crab", "Health"}, {"pet rock", "Defense"}, {"fruit", "Strength"}, {"apunch", "Strength"},
			{"potato", "Speed"}, {"barry", "Intelligence"}, {"sea emperor", "Sea Creature Chance"},
			{"next dungeon floor", "Magic Find"}, {"latest update", "Ferocity"}, {"streamer", "Pet Growth"},
			{"chocolate", "Farming Fortune"}, {"cloudy", "Foraging Fortune"}, {"hype", "Mining Fortune"},
			{"undead", "Vitality"}, {"not-a-lie", "True Defense"}, {"tfir", "Rift Time"},
			{"corpse", "Cold Resistance"}, {"seven seas", "Treasure Chance"}, {"starborn", "Hunting Fortune"},
			{"long-expired", "Sweep"}, {"hephaestus", "Tracking"},
	};

	/** One piece of a cake: its head texture and where the head is drawn. */
	public record Part(String texture, Vec3 at) {}

	/** A whole cake: its texture and the 1×2 block column it stands in. */
	public record Column(String texture, AABB box) {}

	private record Cake(AABB box, String stat, int row) {}

	private static List<Cake> cakes = List.of();
	private static Map<String, String> textures = Map.of();
	private static int texturesFrom = -1;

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
		SkyToolsConfig.get().misc.cakeBuffs.put(stat, System.currentTimeMillis() + hours * 3_600_000L);
		SkyToolsConfig.save();
	}

	/**
	 * The player head an entity shows as part of a cake, or EMPTY. Armor stands and mobs only count when they
	 * wear it: a head held in a hand is drawn away from the stand.
	 */
	private static ItemStack wornHead(Entity e) {
		if (e instanceof Display.ItemDisplay d) return d.getItemStack();
		if (e instanceof ItemFrame f) return f.getItem();
		if (e instanceof LivingEntity l) {
			ItemStack s = l.getItemBySlot(EquipmentSlot.HEAD);
			if (s.is(Items.PLAYER_HEAD)) return s;
		}
		return ItemStack.EMPTY;
	}

	/** Where an entity's worn head is drawn: an armor stand's head (half as high on a small one), a mob's eyes. */
	private static Vec3 headCentre(Entity e) {
		if (e instanceof ArmorStand stand) return new Vec3(stand.getX(), stand.getY() + (stand.isSmall() ? 0.875 : 1.75), stand.getZ());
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
		return texture.isEmpty() ? null : knownTextures().get(texture);
	}

	/**
	 * Puts a cake's pieces together: one cake per texture per block column, boxed from its lowest piece's block
	 * up, two blocks tall. Public for the self-test.
	 */
	public static List<Column> columns(List<Part> parts) {
		Map<String, int[]> found = new LinkedHashMap<>();
		Map<String, String> textureOf = new HashMap<>();
		for (Part p : parts) {
			int x = (int) Math.floor(p.at().x), y = (int) Math.floor(p.at().y), z = (int) Math.floor(p.at().z);
			String key = p.texture() + "|" + x + "|" + z;
			int[] c = found.get(key);
			if (c == null) {
				found.put(key, new int[]{x, y, z});
				textureOf.put(key, p.texture());
			} else {
				c[1] = Math.min(c[1], y);
			}
		}
		List<Column> out = new ArrayList<>(found.size());
		for (Map.Entry<String, int[]> e : found.entrySet()) {
			int[] c = e.getValue();
			out.add(new Column(textureOf.get(e.getKey()), new AABB(c[0], c[1], c[2], c[0] + 1, c[1] + 2, c[2] + 1)));
		}
		return out;
	}

	/** Finds the cakes around you, once a second. */
	public static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.player.tickCount % 20 != 0) return;
		if (!here() || !SkyToolsConfig.get().misc.centuryCakes) {
			cakes = List.of();
			return;
		}
		List<Part> parts = new ArrayList<>();
		AABB area = mc.player.getBoundingBox().inflate(64, 32, 64);
		for (Entity e : mc.level.getEntities((Entity) null, area, e -> !(e instanceof net.minecraft.world.entity.player.Player))) {
			String tex = SkyblockItems.headTexture(wornHead(e));
			if (statFor(tex) != null) parts.add(new Part(tex, headCentre(e)));
		}
		int cx = mc.player.getBlockX() >> 4, cz = mc.player.getBlockZ() >> 4;
		for (int dx = -5; dx <= 5; dx++) {
			for (int dz = -5; dz <= 5; dz++) {
				var chunk = mc.level.getChunkSource().getChunk(cx + dx, cz + dz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
				if (chunk == null) continue;
				for (var be : chunk.getBlockEntities().values()) {
					if (!(be instanceof SkullBlockEntity skull)) continue;
					String tex = SkyblockItems.profileTexture(skull.getOwnerProfile());
					if (statFor(tex) != null) parts.add(new Part(tex, Vec3.atCenterOf(be.getBlockPos())));
				}
			}
		}
		List<Cake> out = new ArrayList<>();
		for (Column c : columns(parts)) {
			// Cakes usually stand in a row: alternate label heights so neighbours' labels don't overlap.
			int row = Math.floorMod((int) c.box().minX + (int) c.box().minZ, 2);
			out.add(new Cake(c.box(), statFor(c.texture()), row));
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
			if (left > 0) Waypoints.drawBoxNoDistance(mc, name + " " + timeLeft(left), cake.box(), ACTIVE, ACTIVE, cake.row());
			else Waypoints.drawBoxNoDistance(mc, name, cake.box(), READY, READY, cake.row());
		}
	}

	/** Writes the cake heads near you to the log, for /sbr debug. Returns how many. */
	public static int dumpParts(Minecraft mc) {
		if (mc.level == null || mc.player == null) return 0;
		int n = 0;
		for (Entity e : mc.level.getEntities((Entity) null, mc.player.getBoundingBox().inflate(8), e -> e != mc.player)) {
			String tex = SkyblockItems.headTexture(wornHead(e));
			if (tex.isEmpty()) continue;
			Vec3 at = headCentre(e);
			com.sbrat.SkyTools.LOGGER.info("[cake dump] {} pos={} head={} tex={} stat={}", e.getClass().getSimpleName(),
					String.format(Locale.ROOT, "%.2f,%.2f,%.2f", e.getX(), e.getY(), e.getZ()),
					String.format(Locale.ROOT, "%.2f,%.2f,%.2f", at.x, at.y, at.z),
					tex.substring(0, Math.min(12, tex.length())), statFor(tex));
			n++;
		}
		return n;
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
}
