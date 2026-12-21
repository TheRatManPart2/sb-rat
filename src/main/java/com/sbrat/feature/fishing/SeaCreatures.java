package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rare sea creatures that are alive near you: they glow in their rarity's color, the fishing HUD lists each with
 * its health and distance, there's a title when your creatures near the cap, and (if you want) your party gets told
 * where a rare one spawned.
 */
public final class SeaCreatures {
	private static final Pattern HP = Pattern.compile("([\\d.,]+[kKmMbB]?)(?:/[\\d.,]+[kKmMbB]?)?❤");

	/** A rare creature nearby: its name, rarity, health text ("75M") and distance in blocks. */
	public record Nearby(String name, int rarity, String hp, int distance) {}

	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();
	private static volatile List<Nearby> nearby = List.of();
	private static int alive;
	private static boolean capWarned;
	private static long announcedAt;

	private SeaCreatures() {}

	public static int glowColor(Entity e) {
		Int2IntOpenHashMap g = glow;
		return g.isEmpty() ? -1 : g.getOrDefault(e.getId(), -1);
	}

	public static List<Nearby> nearby() { return nearby; }

	public static int alive() { return alive; }

	public static void tick(Minecraft mc) {
		SkyToolsConfig.Fishing c = SkyToolsConfig.get().fishing;
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) {
			if (!glow.isEmpty()) glow = new Int2IntOpenHashMap();
			nearby = List.of();
			alive = 0;
			return;
		}
		if (mc.player.tickCount % 10 != 0) return;
		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		List<Nearby> list = new ArrayList<>();
		int count = 0;
		for (ArmorStand tag : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(40), ArmorStand::hasCustomName)) {
			String text = Text.strip(tag.getCustomName());
			if (!text.contains("❤")) continue;
			Fishing.Creature cr = creatureInTag(text);
			if (cr == null) continue;
			if (tag.distanceTo(mc.player) <= 30) count++;
			if (cr.rarity() < c.alertRarity) continue;
			list.add(new Nearby(cr.name(), cr.rarity(), hpIn(text), (int) tag.distanceTo(mc.player)));
			if (!c.rareGlow) continue;
			Entity body = null;
			double best = 9;
			for (Entity e : mc.level.getEntities(tag, tag.getBoundingBox().inflate(1.5, 4, 1.5), e -> !(e instanceof ArmorStand) && e != mc.player && e.isAlive())) {
				double d = e.distanceToSqr(tag.getX(), tag.getY() - 1.5, tag.getZ());
				if (d < best) {
					best = d;
					body = e;
				}
			}
			if (body != null) next.put(body.getId(), Fishing.rarityRgb(cr.rarity()));
		}
		list.sort((a, b) -> Integer.compare(a.distance(), b.distance()));
		glow = next;
		nearby = List.copyOf(list);
		alive = count;
		if (c.capWarning && count >= c.capWarnAt) {
			if (!capWarned) {
				capWarned = true;
				Notify.title(Component.literal("Sea creature cap!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
						Component.literal(count + " alive nearby, kill some to keep fishing them up").withStyle(ChatFormatting.GRAY), 40);
				Notify.ping();
			}
		} else if (count < c.capWarnAt - 2) {
			capWarned = false;
		}
	}

	/** Tells your party where a rare creature spawned, if that setting is on (at most once every 5 seconds). */
	static void announce(Fishing.Creature cr) {
		Minecraft mc = Minecraft.getInstance();
		if (!SkyToolsConfig.get().fishing.partyAnnounce || mc.player == null || mc.getConnection() == null
				|| !com.sbrat.feature.party.Party.inParty()) return;
		long now = System.currentTimeMillis();
		if (now - announcedAt < 5000) return;
		announcedAt = now;
		mc.getConnection().sendCommand("pc " + partyLine(cr.name(), mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ()));
	}

	/** "Lord Jawbus spawned at x: 12, y: 30, z: -40" (the coordinates other mods turn into a waypoint). Public for the self-test. */
	public static String partyLine(String name, int x, int y, int z) {
		return name + " spawned at x: " + x + ", y: " + y + ", z: " + z;
	}

	/** The sea creature a name tag belongs to, picking the longest name that fits ("Large Mithril Grubber" over "Mithril Grubber"). Public for the self-test. */
	public static Fishing.Creature creatureInTag(String tag) {
		Fishing.Creature best = null;
		for (Fishing.Creature cr : Fishing.CREATURES) {
			if (tag.contains(cr.name()) && (best == null || cr.name().length() > best.name().length())) best = cr;
		}
		return best;
	}

	/** "75M" from "[Lv600] Lord Jawbus 75M/100M❤", or "" if there's no health. Public for the self-test. */
	public static String hpIn(String tag) {
		Matcher m = HP.matcher(tag);
		return m.find() ? m.group(1) : "";
	}
}
