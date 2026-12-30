package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.combat.MobHighlights;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Glacite Mineshaft corpses: once you've seen a corpse it gets a waypoint with its type ("Lapis Corpse") and a chat
 * line with a [Share] button that posts its coordinates in party chat. Looting a corpse ("LAPIS CORPSE LOOT!") ticks
 * off the nearest one of that type. Corpses others share in chat already show through chat waypoints.
 */
public final class MineshaftCorpses {
	public static final Pattern LOOT = Pattern.compile("^\\s*([A-Z]+) CORPSE LOOT!\\s*$");

	private static final class Corpse {
		final BlockPos pos;
		final String type;
		boolean looted;

		Corpse(BlockPos pos, String type) {
			this.pos = pos;
			this.type = type;
		}
	}

	private static final List<Corpse> corpses = new ArrayList<>();
	private static Object level;

	private MineshaftCorpses() {}

	static boolean on() {
		return SkyToolsConfig.get().mining.corpseWaypoints && Locraw.mode().equalsIgnoreCase("mineshaft");
	}

	/** "Lapis", "Umber", "Tungsten" or "Vanguard" for a corpse's helmet, or "" if it isn't one. Public for the self-test. */
	public static String typeOf(String helmetId) {
		return switch (helmetId) {
			case "LAPIS_ARMOR_HELMET" -> "Lapis";
			case "ARMOR_OF_YOG_HELMET" -> "Umber";
			case "MINERAL_HELMET" -> "Tungsten";
			case "VANGUARD_HELMET" -> "Vanguard";
			default -> "";
		};
	}

	/** The coordinates format other mods read ("x: 1, y: 2, z: 3"). Public for the self-test. */
	public static String shareText(BlockPos pos, String type) {
		return "x: " + pos.getX() + ", y: " + pos.getY() + ", z: " + pos.getZ() + " | (" + type + " Corpse)";
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!on() || plain.contains(": ")) return;
			Matcher m = LOOT.matcher(plain);
			if (!m.matches()) return;
			String type = m.group(1).charAt(0) + m.group(1).substring(1).toLowerCase(Locale.ROOT);
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			Corpse nearest = null;
			double best = Double.MAX_VALUE;
			for (Corpse c : corpses) {
				if (c.looted || !c.type.equals(type)) continue;
				double d = mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(c.pos));
				if (d < best) {
					best = d;
					nearest = c;
				}
			}
			if (nearest != null) nearest.looted = true;
		});
	}

	public static void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			corpses.clear();
		}
		if (mc.player == null || mc.level == null || !on() || mc.player.tickCount % 5 != 0) return;
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(48),
				s -> !s.hasCustomName() && !s.isInvisible() && !s.showBasePlate())) {
			String type = typeOf(SkyblockItems.skyblockId(stand.getItemBySlot(EquipmentSlot.HEAD)));
			if (type.isEmpty() || !mc.player.hasLineOfSight(stand)) continue;
			BlockPos pos = stand.blockPosition().above();
			if (corpses.stream().anyMatch(c -> c.pos.equals(pos))) continue;
			corpses.add(new Corpse(pos, type));
			String share = shareText(pos, type);
			Notify.chat(Component.literal("Found a ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(type + " Corpse").withColor(MobHighlights.corpseColor(SkyblockItems.skyblockId(stand.getItemBySlot(EquipmentSlot.HEAD)))))
					.append(Component.literal(" at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + " ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal("[Share]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
							.withClickEvent(new ClickEvent.RunCommand("/pc " + share))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("Post it in party chat"))))));
		}
	}

	public static void render(Minecraft mc) {
		if (!on() || mc.player == null) return;
		for (Corpse c : corpses) {
			if (c.looted) continue;
			int color = switch (c.type) {
				case "Lapis" -> 0x5555FF;
				case "Umber" -> 0xFFAA00;
				case "Tungsten" -> 0xAAAAAA;
				default -> 0x55FFFF;
			};
			Waypoints.draw(mc, c.type + " Corpse", c.pos, color);
		}
	}
}
