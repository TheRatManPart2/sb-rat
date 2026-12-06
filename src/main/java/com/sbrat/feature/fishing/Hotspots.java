package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Fishing hotspots: each one nearby gets a glowing circle on the water and its buff ("+15☯ Sea Creature Chance"). */
public final class Hotspots {
	public enum Type {
		SEA_CREATURE("Sea Creature Chance", 0x00AAAA, "\\+\\d+. Sea Creature Chance"),
		FISHING_SPEED("Fishing Speed", 0x55FFFF, "\\+\\d+. Fishing Speed"),
		DOUBLE_HOOK("Double Hook Chance", 0x5555FF, "\\+\\d+. Double Hook Chance"),
		TREASURE("Treasure Chance", 0xFFAA00, "\\+\\d+. Treasure Chance"),
		TROPHY("Trophy Chance", 0xFFAA00, "\\+\\d+. Trophy Chance"),
		SHARD("Shard Chance", 0xFFFF55, "Chance of .+ Shard");

		public final String label;
		public final int color;
		final Pattern pattern;

		Type(String label, int color, String regex) {
			this.label = label;
			this.color = color;
			this.pattern = Pattern.compile(regex);
		}
	}

	public record Hotspot(Vec3 pos, Type type, String text) {}

	private static List<Hotspot> nearby = List.of();

	private Hotspots() {}

	/** Which hotspot buff a name tag shows, or null. Public for the self-test. */
	public static Type typeOf(String tag) {
		String t = tag.trim();
		for (Type type : Type.values()) if (type.pattern.matcher(t).matches()) return type;
		return null;
	}

	public static List<Hotspot> nearby() {
		return nearby;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.tickCount % 20 != 0) return;
		if (!SkyToolsConfig.get().fishing.hotspots || !SkyblockState.inSkyblock()) {
			nearby = List.of();
			return;
		}
		List<Hotspot> out = new ArrayList<>();
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(96), ArmorStand::hasCustomName)) {
			String text = Text.strip(s.getCustomName()).trim();
			Type type = typeOf(text);
			if (type == null) continue;
			// The ring sits on the liquid surface just under the tag.
			Vec3 at = s.position();
			BlockPos p = BlockPos.containing(at);
			for (int i = 0; i < 4; i++, p = p.below()) {
				if (!mc.level.getFluidState(p).isEmpty()) {
					at = new Vec3(at.x, p.getY() + 1.0, at.z);
					break;
				}
			}
			out.add(new Hotspot(at, type, text));
		}
		nearby = out;
	}

	public static void render(Minecraft mc) {
		if (nearby.isEmpty() || mc.player == null) return;
		for (Hotspot h : nearby) {
			// one thin ring on the water with a soft glow inside it
			int c = h.type().color & 0xFFFFFF;
			net.minecraft.gizmos.Gizmos.circle(h.pos().add(0, 0.05, 0), 3.0f,
					net.minecraft.gizmos.GizmoStyle.strokeAndFill(0xFF000000 | c, 1.5f, 0x33000000 | c)).setAlwaysOnTop();
			Waypoints.text(mc, h.text(), h.pos().add(0, 1.2, 0), h.type().color);
		}
	}
}
