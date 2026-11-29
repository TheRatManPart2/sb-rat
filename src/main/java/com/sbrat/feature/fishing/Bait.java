package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fishing bait (Hypixel shows it in the last hotbar slot while you hold a rod): a warning when it changes or runs
 * out, an optional "no bait" warning when you cast, and the bait on the fishing HUD. Also Thunder sparks on the
 * Crimson Isle, which are easy to lose in the lava.
 */
public final class Bait {
	public static final Pattern REMAINING = Pattern.compile("^Bait Remaining: ([\\d,]+)$");
	/** Skin hash of a Thunder spark. */
	public static final String THUNDER_SPARK = "7b3328d3e9d710420322555b17239307f12270adf81bf63afc50faa04b5c06e1";

	private static String bait;      // null = not holding a rod, "" = no bait
	private static int amount;
	private static boolean hookOut;
	private static final List<ArmorStand> sparks = new ArrayList<>();

	private Bait() {}

	/** "Carrot Bait" and how many are left, read from the bait slot; {"", 0} when it isn't bait. Public for the self-test. */
	public static Object[] read(String name, List<String> lore) {
		for (String line : lore) {
			Matcher m = REMAINING.matcher(line.trim());
			if (m.matches()) return new Object[]{name.trim(), (int) Numbers.parse(m.group(1))};
		}
		return new Object[]{"", 0};
	}

	public static String current() {
		return bait == null ? "" : bait;
	}

	public static int amount() {
		return amount;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) return;
		sparks(mc);
		boolean rod = mc.player.getMainHandItem().is(Items.FISHING_ROD);
		if (!rod) {
			bait = null;
			hookOut = false;
			return;
		}
		if (mc.gui.screen() == null) {
			ItemStack slot = mc.player.getInventory().getItem(8);
			Object[] r = read(SkyblockItems.name(slot), SkyblockItems.lore(slot));
			String now = (String) r[0];
			if (bait != null && !bait.equals(now) && SkyToolsConfig.get().fishing.baitChangeWarning) {
				Notify.title(Component.literal(now.isEmpty() ? "Out of bait!" : "Bait changed").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
						Component.literal((bait.isEmpty() ? "None" : bait) + " → " + (now.isEmpty() ? "None" : now)).withStyle(ChatFormatting.GRAY), 40);
				Notify.ping();
			}
			bait = now;
			amount = (int) r[1];
		}
		boolean out = mc.player.fishing != null;
		if (out && !hookOut && current().isEmpty() && SkyToolsConfig.get().fishing.noBaitWarning) {
			Notify.title(Component.literal("No bait!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.empty(), 30);
			Notify.ping();
		}
		hookOut = out;
	}

	/** A line for the fishing HUD, or null. */
	public static Component hudLine() {
		if (bait == null) return null;
		return Component.literal("Bait: ").withStyle(ChatFormatting.GRAY).append(bait.isEmpty()
				? Component.literal("none").withStyle(ChatFormatting.RED)
				: Component.literal(bait + " ×" + amount).withStyle(amount < 10 ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
	}

	// ---------------------------------------------------------------- Thunder sparks

	private static void sparks(Minecraft mc) {
		if (mc.player.tickCount % 10 != 0) return;
		sparks.clear();
		if (!SkyToolsConfig.get().fishing.thunderSparks || !Locraw.mode().equalsIgnoreCase("crimson_isle")) return;
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(48), ArmorStand::isAlive)) {
			ItemStack head = s.getItemBySlot(EquipmentSlot.HEAD);
			if (head.is(Items.PLAYER_HEAD) && THUNDER_SPARK.equals(SkyblockItems.headTexture(head))) sparks.add(s);
		}
	}

	public static void render(Minecraft mc) {
		if (sparks.isEmpty() || mc.player == null) return;
		for (ArmorStand s : sparks) {
			if (!s.isAlive()) continue;
			AABB box = Waypoints.lerpedBox(s);
			Vec3 head = new Vec3(box.getCenter().x, box.maxY - 0.3, box.getCenter().z); // the spark is the head the stand wears
			Waypoints.solid(new AABB(head.x - 0.35, head.y - 0.35, head.z - 0.35, head.x + 0.35, head.y + 0.35, head.z + 0.35), 0x55FFFF, true);
			if (head.distanceTo(mc.player.position()) < 12) Waypoints.text(mc, "Thunder Spark", head.add(0, 0.8, 0), 0x55FFFF);
		}
	}
}
