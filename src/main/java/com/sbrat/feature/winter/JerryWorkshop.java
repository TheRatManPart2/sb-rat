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
 *   <li><b>Gift finder</b> — gifts lying around (dropped or placed) are outlined.</li>
 * </ul>
 */
public final class JerryWorkshop {
	private static final int TREASURE = 0x55FFFF;
	private static final int GIFT = 0xFF5577;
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

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().winter.seaCreatureAlert) return;
			String creature = creatureFor(plain);
			if (creature == null) return;
			Notify.title(Component.literal(creature + "!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
					Component.literal("Rare sea creature spawned").withStyle(ChatFormatting.GRAY), 60);
			Notify.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.0f);
		});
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

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		if (!onIsland() || mc.level == null || mc.player == null) return;
		SkyToolsConfig.Winter cfg = SkyToolsConfig.get().winter;
		AABB area = mc.player.getBoundingBox().inflate(64, 32, 64);

		if (cfg.frozenTreasure) {
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area, JerryWorkshop::isFrozenTreasure)) {
				ItemStack item = stand.getItemBySlot(EquipmentSlot.HEAD);
				String name = Text.strip(item.getHoverName());
				BlockPos at = BlockPos.containing(stand.getX(), stand.getY() + 1.5, stand.getZ());
				Waypoints.drawBox(mc, name.isBlank() ? "Frozen Treasure" : name, new AABB(at), TREASURE, TREASURE);
			}
		}
		if (cfg.giftFinder) {
			for (ItemEntity drop : mc.level.getEntitiesOfClass(ItemEntity.class, area, e -> isGiftName(Text.strip(e.getItem().getHoverName())))) {
				Waypoints.drawMarker(mc, Text.strip(drop.getItem().getHoverName()), drop.position().add(0, 0.3, 0), GIFT);
			}
			for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, area,
					a -> a.hasCustomName() && isGiftName(Text.strip(a.getCustomName())))) {
				Waypoints.drawMarker(mc, Text.strip(stand.getCustomName()), stand.position().add(0, 0.5, 0), GIFT);
			}
		}
	}

	/** An invisible armor stand wearing an item, sitting in ice: a frozen treasure. */
	private static boolean isFrozenTreasure(ArmorStand stand) {
		ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
		if (head.isEmpty() || !stand.isInvisible()) return false;
		var level = stand.level();
		for (double dy : new double[]{0, 1, 1.5, 2}) {
			BlockPos p = BlockPos.containing(stand.getX(), stand.getY() + dy, stand.getZ());
			if (ICE.contains(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath())) return true;
		}
		return false;
	}

	/** "White Gift", "Green Gift", "Red Gift", "Present"... Public for the self-test. */
	public static boolean isGiftName(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		return (l.endsWith(" gift") || l.equals("gift") || l.contains("present")) && !l.contains(":");
	}
}
