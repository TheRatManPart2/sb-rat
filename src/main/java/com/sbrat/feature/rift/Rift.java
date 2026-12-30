package com.sbrat.feature.rift;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The Rift: Enigma Soul finder (positions from Skyblocker's list, LGPL-3.0 — see THIRD_PARTY_NOTICES.md; found
 * souls tick off like fairy souls) and Stillgore Château effigies you still need to break (from the scoreboard).
 */
public final class Rift {
	/** The six Blood Effigies in Stillgore Château, in scoreboard order. */
	static final BlockPos[] EFFIGIES = {new BlockPos(150, 79, 95), new BlockPos(193, 93, 119), new BlockPos(235, 110, 147),
			new BlockPos(293, 96, 134), new BlockPos(262, 99, 94), new BlockPos(240, 129, 118)};
	private static List<BlockPos> souls;
	private static final List<BlockPos> unbroken = new ArrayList<>();

	private Rift() {}

	static boolean inRift() {
		return SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("rift");
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ") || !inRift()) return;
			if (plain.equals("You have already found that Enigma Soul!") || plain.equals("SOUL! You unlocked an Enigma Soul!")) markNearestFound();
		});
	}

	public static List<BlockPos> souls() {
		if (souls == null) {
			List<BlockPos> out = new ArrayList<>();
			try (InputStream in = Rift.class.getResourceAsStream("/assets/sbrat/data/enigma_souls.json")) {
				if (in != null) {
					JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
					for (JsonElement e : root.getAsJsonArray("waypoints")) {
						JsonObject o = e.getAsJsonObject();
						out.add(new BlockPos(o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
					}
				}
			} catch (Exception ex) {
				SkyTools.LOGGER.error("Could not read Enigma Soul positions", ex);
			}
			souls = List.copyOf(out);
		}
		return souls;
	}

	private static String key(BlockPos p) {
		return p.getX() + "," + p.getY() + "," + p.getZ();
	}

	private static void markNearestFound() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Vec3 me = mc.player.position();
		Optional<BlockPos> nearest = souls().stream().min(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(me)));
		nearest.filter(p -> Vec3.atCenterOf(p).distanceTo(me) < 10).ifPresent(p -> {
			List<String> found = SkyToolsConfig.get().rift.foundEnigma;
			if (!found.contains(key(p))) {
				found.add(key(p));
				SkyToolsConfig.save();
			}
		});
	}

	/** Which effigies (0-5) the scoreboard shows gray (still standing). Public for the self-test. */
	public static List<Integer> unbrokenFrom(Component line) {
		List<Integer> out = new ArrayList<>();
		StringBuilder seen = new StringBuilder();
		int[] index = {0};
		line.visit((Style style, String text) -> {
			for (int i = 0; i < text.length(); i++) {
				char ch = text.charAt(i);
				if (seen.indexOf("Effigies") >= 0 && seen.indexOf(":") >= 0 && !Character.isWhitespace(ch) && index[0] < 6) {
					TextColor c = style.getColor();
					if (c != null && c.equals(TextColor.fromLegacyFormat(ChatFormatting.GRAY))) out.add(index[0]);
					index[0]++;
				} else {
					seen.append(ch);
				}
			}
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 20 != 0) return;
		unbroken.clear();
		if (!inRift() || !SkyToolsConfig.get().rift.effigies) return;
		for (Component line : SkyblockState.sidebarStyled()) {
			if (!line.getString().contains("Effigies")) continue;
			for (int i : unbrokenFrom(line)) unbroken.add(EFFIGIES[i]);
		}
	}

	/** Enigma Souls you haven't found, nearest first. */
	private static final com.sbrat.util.PerTick<List<BlockPos>> SOULS_LEFT = new com.sbrat.util.PerTick<>(() -> {
		List<String> found = SkyToolsConfig.get().rift.foundEnigma;
		Vec3 me = Minecraft.getInstance().player.position();
		List<BlockPos> left = new ArrayList<>();
		for (BlockPos p : souls()) if (!found.contains(key(p))) left.add(p);
		left.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(me)));
		return left;
	});

	public static void render(Minecraft mc) {
		if (mc.player == null || !inRift()) return;
		for (BlockPos e : unbroken) {
			Waypoints.solid(new AABB(e), 0xFF5555, true);
			Waypoints.text(mc, "Effigy", Vec3.atCenterOf(e).add(0, 1, 0), 0xFF5555);
		}
		if (!SkyToolsConfig.get().rift.enigmaSouls) return;
		List<BlockPos> left = SOULS_LEFT.get();
		for (int i = 0; i < left.size(); i++) {
			if (i < 3) Waypoints.draw(mc, "Enigma Soul", left.get(i), 0xD070FF);
			else Waypoints.drawDot(Vec3.atCenterOf(left.get(i)), 0xD070FF);
		}
	}

	/** For the self-test. */
	public static int soulCount() {
		return souls().size();
	}
}
