package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Teleport preview: holding a teleport item (Aspect of the End or Void, a Wither Impact blade, anything whose
 * ability says "Teleport N blocks ahead"), a thin line runs out to where you'd land and that block is shown
 * see-through. It stops short of walls like the teleport does. Sneaking with an etherwarp item shows the
 * etherwarp target instead.
 */
public final class TeleportPreview {
	public static final Pattern LORE = Pattern.compile("Teleports? (\\d+) blocks? ahead");

	private TeleportPreview() {}

	/** How far this item teleports you (0 = not a teleport item). Public for the self-test. */
	public static int distance(String id, CompoundTag data, List<String> lore) {
		int tuners = Math.max(0, data.getIntOr("tuned_transmission", 0));
		switch (id) {
			case "ASPECT_OF_THE_END": return 8 + tuners;
			case "ASPECT_OF_THE_VOID": return 12 + tuners;
			default: break;
		}
		for (String line : lore) {
			if (line.contains("Wither Impact")) return 10;
			Matcher m = LORE.matcher(line);
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return 0;
	}

	/**
	 * Where you'd end up teleporting {@code distance} blocks along {@code look} from {@code start}: the last
	 * spot along the way your hitbox fits. Public for the self-test (through {@code fits}).
	 */
	public static Vec3 landing(Vec3 start, Vec3 look, int distance, java.util.function.Predicate<Vec3> fits) {
		Vec3 last = start;
		for (int i = 1; i <= distance * 4; i++) {
			Vec3 next = start.add(look.scale(i * 0.25));
			if (!fits.test(next)) break;
			last = next;
		}
		return last;
	}

	/** Called every frame from {@link com.sbrat.core.WorldOverlays}. */
	public static void render(Minecraft mc) {
		LocalPlayer p = mc.player;
		var cfg = SkyToolsConfig.get();
		if (!cfg.items.teleportPreview || p == null || mc.level == null || !SkyblockState.inSkyblock() || mc.gui.screen() != null) return;
		ItemStack held = p.getMainHandItem();
		if (held.isEmpty()) return;
		String id = SkyblockItems.skyblockId(held);
		CompoundTag data = SkyblockItems.customData(held);
		if (p.isShiftKeyDown() && EtherwarpHighlight.isEtherwarpItem(id, data)) return; // the etherwarp target shows instead
		int distance = distance(id, data, SkyblockItems.lore(held));
		if (distance <= 0) return;

		float pt = Waypoints.partialTick();
		Vec3 look = p.getViewVector(pt);
		// collide from where you really are this tick (not a point mid-step up a slab), lifted by the step height
		// if you're partway into a slab or stair right now
		Vec3 here = p.position();
		AABB box = p.getBoundingBox();
		Vec3 start = here;
		for (double lift = 0; lift <= 0.6; lift += 0.125) {
			Vec3 at = here.add(0, lift, 0);
			if (mc.level.noCollision(p, box.move(0, lift, 0))) {
				start = at;
				break;
			}
		}
		Vec3 from = start;
		Vec3 end = landing(from, look, distance, at -> mc.level.noCollision(p, box.move(at.subtract(here))));
		if (end.distanceToSqr(from) < 0.25) return; // blocked right away

		int color = cfg.look.teleportMatchItem ? SkyblockItems.rarityColor(SkyblockItems.rarity(held)) : cfg.look.teleport;
		Vec3 eye = p.getEyePosition(pt);
		Gizmos.line(eye.add(look.scale(0.6)).add(0, -0.15, 0), end.add(0, 0.5, 0), 0xCC000000 | color, 1.0f).setAlwaysOnTop();
		// the block you'd stand in, at the height you'd stand at (so on a slab it sits on top, not over it)
		BlockPos foot = BlockPos.containing(end);
		AABB spot = new AABB(foot.getX(), end.y, foot.getZ(), foot.getX() + 1, end.y + 1, foot.getZ() + 1);
		Gizmos.cuboid(spot, GizmoStyle.strokeAndFill(0xFF000000 | color, 1.5f, 0x40000000 | color)).setAlwaysOnTop();
	}
}
