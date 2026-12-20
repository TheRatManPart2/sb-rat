package com.sbrat.feature.combat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.List;
import java.util.Locale;

/**
 * Glows mobs by the name over their head: Zealots, Special Zealots, Arachne's Keepers, Corleone and any
 * names you add. Also warns when your quiver is running low.
 */
public final class MobHighlights {
	public static final List<String> DEFAULTS = List.of("Special Zealot", "Zealot", "Arachne's Keeper", "Corleone",
			"Voidling Extremist", "Millennia-Aged Blaze", "Star Sentry", "Minos Inquisitor");

	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();

	private MobHighlights() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> quiver(plain.trim()));
	}

	/** The glow color for a name on the list (special ones have their own color). Public for the self-test. */
	public static int colorFor(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.contains("special zealot")) return 0xFF55FF;
		if (n.contains("zealot")) return 0xAA00AA;
		if (n.contains("keeper")) return 0xFF5555;
		if (n.contains("corleone")) return 0xFFAA00;
		if (n.contains("inquisitor")) return 0xFFD700;
		return 0xFFFF55;
	}

	/** Which listed name a name tag shows, or null. Public for the self-test. */
	public static String match(String tag, List<String> names) {
		String t = tag.toLowerCase(Locale.ROOT);
		for (String n : names) {
			if (n != null && !n.isBlank() && t.contains(n.toLowerCase(Locale.ROOT).trim())) return n;
		}
		return null;
	}

	/** The mobs your unfinished commissions ask for ("Goblin Slayer" -> "Goblin"). Public for the self-test. */
	public static List<String> commissionMobs(List<com.sbrat.feature.mining.Commissions.Commission> list) {
		List<String> out = new java.util.ArrayList<>();
		for (var c : list) {
			if (c.done()) continue;
			String n = c.name();
			if (!n.endsWith(" Slayer") && !n.endsWith(" Puncher")) continue;
			n = n.substring(0, n.lastIndexOf(' ')).replace(" Member", "").replace("Goblin Raid", "Goblin");
			if (!n.equals("Mines") && !n.isBlank()) out.add(n);
		}
		return out;
	}

	private static final java.util.regex.Pattern DAMAGE = java.util.regex.Pattern.compile("^[✧✯❤⚔♞☄⚡✷✦❁♣☠✿⚚\\s\\d,.'+kKmMbB-]+$");

	/** A floating damage number like "✧12,345✧" or "1,234" (digits and symbols only). Public for the self-test. */
	public static boolean isDamageSplash(String name) {
		String n = name.trim();
		return !n.isEmpty() && n.chars().anyMatch(Character::isDigit) && DAMAGE.matcher(n).matches();
	}

	/** Dojo Discipline: the zombie whose tag ("Wood", "Iron"…) matches the sword you hold, in that sword's color; -1 otherwise. Public for the self-test. */
	public static int disciplineColor(String tag, String heldId) {
		String t = tag.trim();
		return switch (heldId) {
			case "WOOD_SWORD" -> t.endsWith(" Wood") ? 0xA52A2A : -1;
			case "IRON_SWORD" -> t.endsWith(" Iron") ? 0xC0C0C0 : -1;
			case "GOLD_SWORD" -> t.endsWith(" Gold") ? 0xFFD700 : -1;
			case "DIAMOND_SWORD" -> t.endsWith(" Diamond") ? 0x00FFFF : -1;
			default -> -1;
		};
	}

	public static int glowColor(Entity e) {
		Int2IntOpenHashMap g = glow;
		return g.isEmpty() ? -1 : g.getOrDefault(e.getId(), -1);
	}

	public static void tick(Minecraft mc) {
		SkyToolsConfig.Misc c = SkyToolsConfig.get().misc;
		boolean on = c.mobHighlights || SkyToolsConfig.get().crimson.disciplineDojo;
		if (mc.player == null || mc.level == null || !on || !SkyblockState.inSkyblock() || mc.player.tickCount % 5 != 0) {
			if ((mc.player == null || !on || !SkyblockState.inSkyblock()) && !glow.isEmpty()) glow = new Int2IntOpenHashMap();
			return;
		}
		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		for (ArmorStand tag : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(c.espRange()), ArmorStand::hasCustomName)) {
			String text = Text.strip(tag.getCustomName());
			int dojo = disciplineColor(text, com.sbrat.util.SkyblockItems.skyblockId(mc.player.getMainHandItem()));
			if (dojo != -1 && SkyToolsConfig.get().crimson.disciplineDojo && com.sbrat.util.Locraw.mode().equalsIgnoreCase("crimson_isle")) {
				for (Entity e : mc.level.getEntities(tag, tag.getBoundingBox().inflate(1, 3, 1), e -> !(e instanceof ArmorStand) && e != mc.player && e.isAlive())) next.put(e.getId(), dojo);
				continue;
			}
			if (!c.mobHighlights) continue;
			String name = match(text, c.mobHighlightNames);
			boolean commission = false;
			if (name == null && SkyToolsConfig.get().mining.commissionMobGlow) {
				name = match(text, commissionMobs(com.sbrat.feature.mining.Commissions.current()));
				commission = name != null;
			}
			if (name == null) continue;
			Entity body = null;
			double best = 9;
			for (Entity e : mc.level.getEntities(tag, tag.getBoundingBox().inflate(1, 3, 1), e -> !(e instanceof ArmorStand) && e != mc.player && e.isAlive())) {
				double d = e.distanceToSqr(tag.getX(), tag.getY() - 1.5, tag.getZ());
				if (d < best) {
					best = d;
					body = e;
				}
			}
			if (body != null) next.put(body.getId(), commission ? 0x55FFFF : colorFor(name));
		}
		if (SkyToolsConfig.get().mining.corpseGlow && com.sbrat.util.Locraw.mode().equalsIgnoreCase("mineshaft")) {
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(64),
					s -> !s.hasCustomName() && !s.isInvisible() && !s.showBasePlate())) {
				int color = corpseColor(com.sbrat.util.SkyblockItems.skyblockId(stand.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)));
				if (color != -1) next.put(stand.getId(), color);
			}
		}
		glow = next;
	}

	/** Glacite Mineshaft corpses by the helmet they wear (-1 = not a corpse). Public for the self-test. */
	public static int corpseColor(String helmetId) {
		return switch (helmetId) {
			case "LAPIS_ARMOR_HELMET" -> 0x5555FF;
			case "ARMOR_OF_YOG_HELMET" -> 0xFFAA00;   // Umber
			case "MINERAL_HELMET" -> 0xAAAAAA;        // Tungsten
			case "VANGUARD_HELMET" -> 0x55FFFF;
			default -> -1;
		};
	}

	// ---------------------------------------------------------------- quiver

	/** Quiver warnings: "You only have 50 Arrows left…", "…10…", "You don't have any more Arrows…". */
	public static String quiverWarning(String plain) {
		String l = plain.toLowerCase(Locale.ROOT);
		if (!l.contains("quiver") && !l.contains("arrows")) return null;
		if (l.startsWith("you only have 50")) return "50 arrows left";
		if (l.startsWith("you only have 10")) return "10 arrows left";
		if (l.startsWith("you don't have any more")) return "Quiver empty!";
		return null;
	}

	private static void quiver(String plain) {
		if (!SkyToolsConfig.get().misc.quiverWarning || plain.contains(": ")) return;
		String w = quiverWarning(plain);
		if (w == null) return;
		Notify.title(Component.literal("Quiver").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.literal(w).withStyle(w.startsWith("Quiver") ? ChatFormatting.RED : ChatFormatting.YELLOW), 40);
		Notify.ping();
	}
}
