package com.sbrat.feature.rift;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Rift's Mirrorverse puzzles:
 * <ul>
 *   <li><b>Parkour</b> — the safe blocks of the Lava Maze, the Upside-Down Parkour and the Tubulator are highlighted
 *       (positions from Skyblocker, LGPL-3.0 — see THIRD_PARTY_NOTICES.md);</li>
 *   <li><b>Dance Room</b> — a HUD with the move to do now and the next ones, a countdown, and a restart when you
 *       fail (the move list from the SkyHanni repo, MIT);</li>
 *   <li><b>Crafting Room</b> — the mobs are only shown in the mirror: each gets a box where it really is, with its
 *       name and health.</li>
 * </ul>
 */
public final class Mirrorverse {
	private static final AABB DANCE_ROOM = new AABB(-267, 32, -110, -260, 40, -102);
	private static final AABB CRAFT_ROOM = new AABB(-117, 51, -128, -108, 58, -106);
	private static final double MIRROR_Z = -116.5;
	private static final java.util.Set<String> CRAFT_MOBS = java.util.Set.of("zombie", "slime", "cave_spider");

	/** The Dance Room's moves, in order (SkyHanni repo, constants/DanceRoomInstructions.json, MIT). */
	static final List<String> DANCE = List.of(
			"move", "move", "move", "move", "move",
			"sneak", "stand", "sneak", "stand", "sneak", "stand", "sneak", "stand",
			"sneak jump", "jump", "sneak", "stand", "sneak jump", "jump", "sneak", "stand",
			"sneak jump", "jump", "sneak", "stand", "sneak jump", "jump", "sneak", "stand",
			"sneak jump", "jump", "sneak", "stand",
			"sneak jump punch", "jump punch", "sneak punch", "punch", "sneak jump punch", "jump punch", "sneak punch", "punch",
			"sneak jump punch", "jump punch", "sneak punch", "punch", "sneak jump punch", "jump punch", "sneak punch", "punch");

	private static List<BlockPos> safeBlocks;
	private static int danceStep;
	private static long danceStepAt;
	private static boolean inDance;
	private static final List<LivingEntity> craftMobs = new ArrayList<>();

	private Mirrorverse() {}

	static boolean inMirrorverse() {
		return Rift.inRift() && SkyblockState.location().contains("Mirrorverse");
	}

	public static void init() {
		HudManager.add(new DanceHud());
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return;
			if (plain.startsWith("EEK! THE LAVA OOFED YOU")) danceStep = 0;
		});
	}

	public static List<BlockPos> safeBlocks() {
		if (safeBlocks == null) {
			List<BlockPos> out = new ArrayList<>();
			try (InputStream in = Mirrorverse.class.getResourceAsStream("/assets/sbrat/data/mirrorverse_safe_blocks.json")) {
				if (in != null) {
					JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
					for (JsonElement section : root.getAsJsonArray("sections")) {
						for (JsonElement e : section.getAsJsonObject().getAsJsonArray("waypoints")) {
							JsonObject o = e.getAsJsonObject();
							out.add(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
						}
					}
				}
			} catch (Exception ex) {
				SkyTools.LOGGER.error("Could not read Mirrorverse safe blocks", ex);
			}
			safeBlocks = List.copyOf(out);
		}
		return safeBlocks;
	}

	// ---------------------------------------------------------------- Dance Room

	/** The success "ding" (note block bass at one of two pitches). Public for the self-test. */
	public static boolean danceSuccess(String sound, float pitch, float volume) {
		return sound.equals("block.note_block.bass") && volume == 1f
				&& (Math.abs(pitch - 0.6984127f) < 0.001f || Math.abs(pitch - 0.52380955f) < 0.001f);
	}

	/** The fail sound (a burp, or a high level-up). Public for the self-test. */
	public static boolean danceFail(String sound, float pitch, float volume) {
		return sound.equals("entity.player.burp") && Math.abs(volume - 0.8f) < 0.001f
				|| sound.equals("entity.player.levelup") && Math.abs(pitch - 1.8412699f) < 0.001f && volume == 1f;
	}

	/** A sound from the server (on the game thread). */
	public static void onSound(String sound, float pitch, float volume) {
		if (!inDance || !SkyToolsConfig.get().rift.danceRoom) return;
		if (danceSuccess(sound, pitch, volume)) {
			danceStep++;
			danceStepAt = System.currentTimeMillis();
		} else if (danceFail(sound, pitch, volume)) {
			danceStep = 0;
			danceStepAt = 0;
		}
	}

	/** The moves to show: now, next and two after (upper case), from step {@code step}. Public for the self-test. */
	public static List<String> danceLines(int step) {
		List<String> out = new ArrayList<>();
		for (int i = step; i < Math.min(DANCE.size(), step + 4); i++) out.add(DANCE.get(i).toUpperCase(Locale.ROOT));
		return out;
	}

	static final class DanceHud extends HudWidget {
		DanceHud() { super("dance_room", "Dance Room", 4, 120); }

		@Override public boolean enabled() { return SkyToolsConfig.get().rift.danceRoom; }

		@Override public boolean visible() { return inDance; }

		@Override public List<Component> lines() { return build(danceStep, danceStepAt); }

		@Override public List<Component> exampleLines() { return build(13, 0); }

		static List<Component> build(int step, long stepAt) {
			List<Component> out = new ArrayList<>();
			out.add(title("Dance Room " + Math.min(step, DANCE.size()) + "/" + DANCE.size(), ChatFormatting.LIGHT_PURPLE));
			List<String> lines = danceLines(step);
			if (lines.isEmpty()) {
				out.add(Component.literal("Done!").withStyle(ChatFormatting.GREEN));
				return out;
			}
			long left = stepAt == 0 ? 0 : 1000 - (System.currentTimeMillis() - stepAt);
			for (int i = 0; i < lines.size(); i++) {
				ChatFormatting color = i == 0 ? ChatFormatting.GREEN : i == 1 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;
				String text = (i == 0 ? "Now: " : i == 1 ? "Next: " : "      ") + lines.get(i);
				if (i == 0 && left > 0) text += String.format(Locale.ROOT, "  %.1fs", left / 1000.0);
				out.add(Component.literal(text).withStyle(color));
			}
			return out;
		}
	}

	// ---------------------------------------------------------------- Crafting Room

	/** Where a mob behind the mirror really stands (reflected across z = -116.5). Public for the self-test. */
	public static Vec3 mirror(Vec3 p) {
		return new Vec3(p.x, p.y, 2 * MIRROR_Z - p.z);
	}

	public static void tick(Minecraft mc) {
		craftMobs.clear();
		if (mc.player == null || mc.level == null || !inMirrorverse()) {
			inDance = false;
			danceStep = 0;
			return;
		}
		boolean wasInDance = inDance;
		inDance = DANCE_ROOM.contains(mc.player.position());
		if (!inDance && wasInDance) danceStep = 0;
		if (SkyToolsConfig.get().rift.craftingRoom && CRAFT_ROOM.contains(mc.player.position())) {
			for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, CRAFT_ROOM,
					e -> CRAFT_MOBS.contains(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()) && e.isAlive() && e.getZ() <= MIRROR_Z)) {
				craftMobs.add(e);
			}
		}
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || !inMirrorverse()) return;
		if (SkyToolsConfig.get().rift.mirrorverseParkour) {
			Vec3 me = mc.player.position();
			for (BlockPos p : safeBlocks()) {
				if (Vec3.atCenterOf(p).distanceToSqr(me) < 40 * 40) Waypoints.solid(new AABB(p).inflate(0.01), 0x55FF55, false);
			}
		}
		for (LivingEntity e : craftMobs) {
			AABB box = Waypoints.lerpedBox(e);
			double z1 = 2 * MIRROR_Z - box.maxZ, z2 = 2 * MIRROR_Z - box.minZ;
			AABB mirrored = new AABB(box.minX, box.minY, z1, box.maxX, box.maxY, z2);
			String label = e.getName().getString() + " " + Math.round(e.getHealth()) + "♥";
			Waypoints.drawBoxNoDistance(mc, label, mirrored, 0xFF5555, 0xFFFFFF, 0);
		}
	}
}
