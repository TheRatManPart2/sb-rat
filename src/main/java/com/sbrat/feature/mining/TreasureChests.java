package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Crystal Hollows treasure chests you dig up glow green, with a line from your crosshair to each one and how
 * long it has left: a dug chest disappears a minute after it shows up. Only your own count: the "You uncovered
 * a treasure chest!" line has to go with a chest appearing within {@link #NEAR} blocks of you at the same moment
 * (other players' chests aren't yours to open). The HUD box shows the same countdown.
 */
public final class TreasureChests extends HudWidget {
	public static final long LIFETIME_MS = 60_000;
	public static final double NEAR = 10;
	private static final long MATCH_MS = 2_000;
	private static final String UNCOVERED = "You uncovered a treasure chest!";

	/** Your chests -> when each appeared. */
	private static final Map<BlockPos, Long> chests = new LinkedHashMap<>();
	/** Chests that just appeared near you, waiting for the chat line. */
	private static final Map<BlockPos, Long> appeared = new HashMap<>();
	/** Chat lines that came before their chest block. */
	private static final ArrayDeque<Long> uncovered = new ArrayDeque<>();

	public TreasureChests() {
		super("treasure_chests", "Treasure chests", 4, 160);
	}

	public static void init() {
		HudManager.add(new TreasureChests());
		ChatBus.onChat((message, plain) -> {
			if (plain.trim().equals(UNCOVERED) && active()) uncovered(System.currentTimeMillis());
		});
	}

	static boolean active() {
		return SkyToolsConfig.get().mining.treasureChests && Locraw.mode().equalsIgnoreCase("crystal_hollows");
	}

	/** From the block-update hook: a chest appearing near you, or one of yours going away. */
	public static void onBlockUpdate(ClientLevel level, BlockPos pos, BlockState now) {
		if (!now.is(Blocks.CHEST)) {
			if (!chests.isEmpty() || !appeared.isEmpty()) {
				chests.remove(pos);
				appeared.remove(pos);
			}
			return;
		}
		if (level.getBlockState(pos).is(Blocks.CHEST) || !active()) return; // already a chest
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || pos.distToCenterSqr(mc.player.position()) > NEAR * NEAR) return;
		chestAppeared(pos.immutable(), System.currentTimeMillis());
	}

	/** A chest block showed up near you. Public for the self-test. */
	public static void chestAppeared(BlockPos pos, long now) {
		prune(now);
		if (!uncovered.isEmpty()) {
			uncovered.poll();
			chests.put(pos, now);
		} else {
			appeared.put(pos, now);
		}
	}

	/** "You uncovered a treasure chest!" Public for the self-test. */
	public static void uncovered(long now) {
		prune(now);
		BlockPos newest = null;
		long newestAt = Long.MIN_VALUE;
		for (Map.Entry<BlockPos, Long> e : appeared.entrySet()) {
			if (e.getValue() > newestAt) {
				newestAt = e.getValue();
				newest = e.getKey();
			}
		}
		if (newest != null) {
			appeared.remove(newest);
			chests.put(newest, newestAt);
		} else {
			uncovered.add(now);
		}
	}

	private static void prune(long now) {
		appeared.values().removeIf(t -> now - t > MATCH_MS);
		while (!uncovered.isEmpty() && now - uncovered.peek() > MATCH_MS) uncovered.poll();
		chests.values().removeIf(t -> now - t >= LIFETIME_MS);
	}

	/** Seconds a chest that appeared at {@code since} has left. Public for the self-test. */
	public static int secondsLeft(long since, long now) {
		return (int) Math.max(0, (LIFETIME_MS - (now - since) + 999) / 1000);
	}

	/** Your chests and when each appeared (for the self-test). */
	public static Map<BlockPos, Long> tracked() {
		return chests;
	}

	public static void reset() {
		chests.clear();
		appeared.clear();
		uncovered.clear();
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !active()) {
			reset();
			return;
		}
		if (mc.player.tickCount % 10 != 0) return;
		prune(System.currentTimeMillis());
		// Opened and looted, or gone some way the update hook missed.
		chests.keySet().removeIf(p -> mc.level.isLoaded(p) && !mc.level.getBlockState(p).is(Blocks.CHEST));
	}

	public static void render(Minecraft mc) {
		if (chests.isEmpty() || mc.player == null) return;
		long now = System.currentTimeMillis();
		Vec3 from = mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5));
		for (Map.Entry<BlockPos, Long> e : chests.entrySet()) {
			BlockPos p = e.getKey();
			int left = secondsLeft(e.getValue(), now);
			Waypoints.solid(new AABB(p), 0x55FF55, true);
			Waypoints.line(from, Vec3.atCenterOf(p), 0x55FF55, 2f);
			Waypoints.text(mc, left + "s", Vec3.atCenterOf(p).add(0, 0.9, 0), color(left));
		}
	}

	private static int color(int secondsLeft) {
		return secondsLeft > 30 ? 0x55FF55 : secondsLeft > 10 ? 0xFFFF55 : 0xFF5555;
	}

	private static ChatFormatting chatColor(int secondsLeft) {
		return secondsLeft > 30 ? ChatFormatting.GREEN : secondsLeft > 10 ? ChatFormatting.YELLOW : ChatFormatting.RED;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().mining.treasureChestHud;
	}

	@Override
	public List<Component> lines() {
		if (chests.isEmpty() || !active()) return List.of();
		Minecraft mc = mc();
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>();
		out.add(title("Treasure chests", ChatFormatting.GOLD));
		for (Map.Entry<BlockPos, Long> e : chests.entrySet()) {
			int left = secondsLeft(e.getValue(), now);
			int away = mc.player == null ? 0 : (int) Math.round(Math.sqrt(e.getKey().distToCenterSqr(mc.player.position())));
			out.add(Component.literal(left + "s").withStyle(chatColor(left))
					.append(Component.literal("  " + away + " blocks away").withStyle(ChatFormatting.GRAY)));
		}
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(title("Treasure chests", ChatFormatting.GOLD),
				Component.literal("42s").withStyle(ChatFormatting.GREEN).append(Component.literal("  3 blocks away").withStyle(ChatFormatting.GRAY)));
	}
}
