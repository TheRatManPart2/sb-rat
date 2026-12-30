package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Floor 7 devices (Simon Says, Lights On, Arrow Align, Sharpshooter), the Floor 5 Livid finder and blood room alerts.
 * Positions are fixed in the boss rooms. Everything is a highlight or a number; you do the device.
 */
public final class Devices {
	private Devices() {}

	private static boolean f7() {
		String f = SkyblockState.dungeonFloor();
		return f.equals("F7") || f.equals("M7");
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			LIVID_REVEAL.onChat(plain);
			if (SkyblockState.inDungeon() && isDeath(plain)) {
				deaths++;
				if (SkyToolsConfig.get().dungeons.deathCounter) Notify.chat(Component.literal("Team deaths: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(String.valueOf(deaths)).withStyle(deaths >= 3 ? ChatFormatting.RED : ChatFormatting.YELLOW))
						.append(Component.literal("  (about -" + (deaths * 2) + " score)").withStyle(ChatFormatting.DARK_GRAY)));
			}
			if (!SkyblockState.inDungeon() || !SkyToolsConfig.get().dungeons.bloodAlerts) return;
			if (plain.equals("[BOSS] The Watcher: That will be enough for now.")) {
				Notify.title(Component.literal("Blood spawned").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
						Component.literal("kill the blood mobs").withStyle(ChatFormatting.GRAY), 40);
				Notify.ping();
			} else if (plain.equals("[BOSS] The Watcher: You have proven yourself. You may pass.")) {
				Notify.title(Component.literal("Blood done!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), null, 40);
				Notify.ping();
				DungeonScore.tellParty(net.minecraft.client.Minecraft.getInstance(), SkyToolsConfig.get().dungeons.bloodPartyMessage, "Blood done");
			}
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			simonClick(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
			simonClick(pos);
			return InteractionResult.PASS;
		});
	}

	private static int deaths;

	private static void newRun() {
		deaths = 0;
		simonReset();
		arrowSolution = null;
		sharpReset();
	}

	/** Team deaths this run. */
	public static int deaths() {
		return deaths;
	}

	/** A teammate's death line: " ☠ Bob was killed by Zombie and became a ghost." / " ☠ You died…". Public for the self-test. */
	public static boolean isDeath(String plain) {
		String p = plain.trim();
		return p.startsWith("☠ ") && (p.contains(" became a ghost") || p.contains(" died") || p.contains(" was killed") || p.contains(" fell"));
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lividLevel) {
			lividLevel = mc.level;
			LIVID_REVEAL.reset();
			lividColor = "";
			livid = null;
			newRun(); // a requeue goes from one run straight to the next
		}
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) {
			newRun();
			return;
		}
		if (SkyToolsConfig.get().solvers.devices && f7()) {
			tickSimon(mc);
			tickSharpshooter(mc);
		}
		if (SkyToolsConfig.get().dungeons.lividFinder) tickLivid(mc);
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) return;
		if (SkyToolsConfig.get().solvers.devices && f7()) {
			renderSimon(mc);
			renderLightsOn(mc);
			renderArrows(mc);
			renderSharpshooter(mc);
		}
		if (SkyToolsConfig.get().dungeons.lividFinder && livid != null && livid.isAlive()) {
			Waypoints.drawEntity(mc, "Real Livid", livid, 0x55FF55);
		}
	}

	// ---------------------------------------------------------------- Simon Says

	private static final BlockPos SIMON_START = new BlockPos(110, 121, 91);
	private static final List<BlockPos> simonPattern = new ArrayList<>();
	private static final Set<BlockPos> simonClicked = new HashSet<>();
	private static final Map<BlockPos, Boolean> simonLit = new HashMap<>();

	private static boolean simonButton(BlockPos p) {
		return p.getX() == 110 && p.getY() >= 120 && p.getY() <= 123 && p.getZ() >= 92 && p.getZ() <= 95;
	}

	private static void simonReset() {
		simonPattern.clear();
		simonClicked.clear();
		simonLit.clear();
	}

	private static void simonClick(BlockPos pos) {
		if (!SkyblockState.inDungeon()) return;
		if (pos.equals(SIMON_START)) simonReset();
		else if (simonButton(pos)) simonClicked.add(pos.immutable());
	}

	private static void tickSimon(Minecraft mc) {
		if (mc.player.position().distanceTo(Vec3.atCenterOf(SIMON_START)) > 25) return;
		boolean anyButton = false;
		for (int y = 120; y <= 123; y++) {
			for (int z = 92; z <= 95; z++) {
				BlockPos board = new BlockPos(111, y, z);
				boolean lit = mc.level.getBlockState(board).is(Blocks.SEA_LANTERN);
				Boolean was = simonLit.put(board, lit);
				// A square going dark again is one step of the pattern.
				if (was != null && was && !lit && mc.level.getBlockState(board).is(Blocks.OBSIDIAN)) simonPattern.add(board);
				if (mc.level.getBlockState(board.west()).is(Blocks.STONE_BUTTON)) anyButton = true;
			}
		}
		// While the pattern plays the buttons are gone: start a fresh round.
		if (!anyButton && !simonClicked.isEmpty()) {
			simonClicked.clear();
			simonPattern.clear();
		}
	}

	private static void renderSimon(Minecraft mc) {
		int shown = 0;
		for (BlockPos p : simonPattern) {
			BlockPos button = p.west();
			if (simonClicked.contains(button) || !mc.level.getBlockState(button).is(Blocks.STONE_BUTTON)) continue;
			AABB box = new AABB(button.getX() + 0.8, button.getY() + 0.35, button.getZ() + 0.3, button.getX() + 1.0, button.getY() + 0.65, button.getZ() + 0.7);
			Waypoints.solid(box.inflate(0.02), shown == 0 ? 0x55FF55 : 0xFFFF55, true);
			if (++shown == 2) return;
		}
	}

	// ---------------------------------------------------------------- Lights On

	private static final BlockPos[] LEVERS = {
			new BlockPos(62, 136, 142), new BlockPos(58, 136, 142), new BlockPos(60, 135, 142),
			new BlockPos(60, 134, 142), new BlockPos(62, 133, 142), new BlockPos(58, 133, 142)};

	private static void renderLightsOn(Minecraft mc) {
		if (mc.player.position().distanceTo(Vec3.atCenterOf(LEVERS[2])) > 20) return;
		for (BlockPos lever : LEVERS) {
			BlockState s = mc.level.getBlockState(lever);
			if (s.is(Blocks.LEVER) && s.hasProperty(BlockStateProperties.POWERED) && !s.getValue(BlockStateProperties.POWERED)) {
				Waypoints.solid(new AABB(lever).deflate(0.25), 0xFF5555, true);
			}
		}
	}

	// ---------------------------------------------------------------- Sharpshooter

	/**
	 * Sharpshooter (Goldor section 4): stand on the plate and shoot the 3×3 targets. The one to shoot is an emerald
	 * block; once hit it turns back to blue terracotta. Hit targets get a red box so you don't waste arrows on
	 * them, the one to shoot now a green one. Positions from Skyblocker (LGPL-3.0, see THIRD_PARTY_NOTICES.md).
	 */
	private static final BlockPos SHARP_PLATE = new BlockPos(63, 127, 35);
	static final BlockPos[] SHARP_TARGETS = {
			new BlockPos(68, 130, 50), new BlockPos(66, 130, 50), new BlockPos(64, 130, 50),
			new BlockPos(68, 128, 50), new BlockPos(66, 128, 50), new BlockPos(64, 128, 50),
			new BlockPos(68, 126, 50), new BlockPos(66, 126, 50), new BlockPos(64, 126, 50)};
	private static final String[] sharpLast = new String[SHARP_TARGETS.length];
	private static final Set<BlockPos> sharpHit = new HashSet<>();
	private static boolean sharpOn;

	private static void sharpReset() {
		sharpHit.clear();
		java.util.Arrays.fill(sharpLast, null);
		sharpOn = false;
	}

	private static String blockPath(BlockState s) {
		return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
	}

	/** Whether a target block changing from {@code before} to {@code after} means it was just hit. Public for the self-test. */
	public static boolean sharpWasHit(String before, String after) {
		return "emerald_block".equals(before) && "blue_terracotta".equals(after);
	}

	private static void tickSharpshooter(Minecraft mc) {
		if (mc.player.position().distanceTo(Vec3.atCenterOf(SHARP_PLATE)) > 30) {
			if (sharpOn || !sharpHit.isEmpty()) sharpReset();
			return;
		}
		BlockState plate = mc.level.getBlockState(SHARP_PLATE);
		boolean pressed = plate.hasProperty(BlockStateProperties.POWER) && plate.getValue(BlockStateProperties.POWER) > 0;
		// Stepping off the plate resets the device; stepping on starts a fresh round.
		if (pressed != sharpOn) {
			sharpHit.clear();
			sharpOn = pressed;
		}
		for (int i = 0; i < SHARP_TARGETS.length; i++) {
			String now = blockPath(mc.level.getBlockState(SHARP_TARGETS[i]));
			if (sharpOn && sharpWasHit(sharpLast[i], now)) sharpHit.add(SHARP_TARGETS[i]);
			sharpLast[i] = now;
		}
	}

	private static void renderSharpshooter(Minecraft mc) {
		if (!sharpOn) return;
		for (int i = 0; i < SHARP_TARGETS.length; i++) {
			BlockPos p = SHARP_TARGETS[i];
			if ("emerald_block".equals(sharpLast[i])) Waypoints.solid(new AABB(p).inflate(0.02), 0x55FF55, true);
			else if (sharpHit.contains(p)) Waypoints.solid(new AABB(p).inflate(0.02), 0xFF5555, true);
		}
	}

	// ---------------------------------------------------------------- Arrow Align

	/** The 5×5 frame grid, top-left frame at (-2, 124, 79): rows go down, columns go -z. */
	private static final BlockPos ARROW_TOP_LEFT = new BlockPos(-2, 124, 79);
	/** Every Arrow Align layout: S start, E end, X empty, U/D/L/R the way the arrow must point. */
	static final String[] ARROW_LAYOUTS = {
			"RRDXX" + "UXDXX" + "SXDXE" + "XXDXU" + "XXRRU",
			"RRELL" + "UXXXU" + "ULXRU" + "XUXUX" + "XSXSX",
			"DLLXX" + "DXUXX" + "EXSXE" + "XXDXU" + "XXRRU",
			"SXXXS" + "DXXXD" + "DXEXD" + "DXUXD" + "RRULL",
			"RRRRD" + "UXXXD" + "UXEXD" + "UXUXD" + "SXULL",
			"RRDXE" + "UXDXU" + "UXDXU" + "UXDXU" + "SXRRU",
			"SRRRE" + "XXXXX" + "SRRRE" + "XXXXX" + "SRRRE",
			"XRRDX" + "XUXDX" + "XUXDX" + "XUXDX" + "SUXRE",
			"SRDXX" + "XXRRE" + "SRUXX" + "XXRRE" + "SRUXX"};
	private static String arrowSolution;

	/** Item frame rotation (0-7) an arrow must have to point that way. */
	static int rotationFor(char dir) {
		return switch (dir) {
			case 'U' -> 7;
			case 'R' -> 1;
			case 'D' -> 3;
			case 'L' -> 5;
			default -> -1;
		};
	}

	static int arrowIndex(BlockPos p) {
		return (ARROW_TOP_LEFT.getY() - p.getY()) * 5 + ARROW_TOP_LEFT.getZ() - p.getZ();
	}

	/** Which layout fits the frames: index -> 'S' (lime wool), 'E' (red wool) or 'A' (arrow). Public for the self-test. */
	public static String matchArrowLayout(Map<Integer, Character> frames) {
		for (String layout : ARROW_LAYOUTS) {
			boolean ok = true;
			for (Map.Entry<Integer, Character> f : frames.entrySet()) {
				int i = f.getKey();
				if (i < 0 || i >= 25) { ok = false; break; }
				char want = layout.charAt(i);
				char have = f.getValue();
				if (want == 'X' || (want == 'S' && have != 'S') || (want == 'E' && have != 'E')
						|| (want != 'S' && want != 'E' && have != 'A')) { ok = false; break; }
			}
			if (ok) return layout;
		}
		return null;
	}

	private static final com.sbrat.util.PerTick<List<ItemFrame>> ARROW_FRAMES = new com.sbrat.util.PerTick<>(() ->
			Minecraft.getInstance().level.getEntitiesOfClass(ItemFrame.class, new AABB(-3, 120, 75, -1, 125, 80), f -> !f.getItem().isEmpty()));

	private static void renderArrows(Minecraft mc) {
		Vec3 center = new Vec3(-2.5, 122, 77);
		if (mc.player.position().distanceTo(center) > 12) {
			arrowSolution = null;
			return;
		}
		List<ItemFrame> frames = ARROW_FRAMES.get();
		if (frames.isEmpty()) return;
		if (arrowSolution == null) {
			Map<Integer, Character> kinds = new HashMap<>();
			for (ItemFrame f : frames) {
				String path = BuiltInRegistries.ITEM.getKey(f.getItem().getItem()).getPath();
				kinds.put(arrowIndex(f.blockPosition()), path.equals("lime_wool") ? 'S' : path.equals("red_wool") ? 'E' : 'A');
			}
			arrowSolution = matchArrowLayout(kinds);
			if (arrowSolution == null) return;
		}
		for (ItemFrame f : frames) {
			int i = arrowIndex(f.blockPosition());
			if (i < 0 || i >= 25) continue;
			int want = rotationFor(arrowSolution.charAt(i));
			if (want < 0) continue;
			int clicks = Math.floorMod(want - f.getRotation(), 8);
			if (clicks == 0) continue;
			int color = clicks <= 2 ? 0x55FF55 : clicks <= 4 ? 0xFFFF55 : 0xFF5555;
			Waypoints.text(mc, String.valueOf(clicks), f.position().add(0.3, -0.2, 0), color);
		}
	}

	// ---------------------------------------------------------------- Livid (F5 / M5)

	private static final BlockPos LIVID_WOOL = new BlockPos(5, 110, 42);
	private static final Map<String, String> WOOL_TO_LIVID = Map.of(
			"red_wool", "Hockey Livid", "yellow_wool", "Arcade Livid", "lime_wool", "Smile Livid",
			"green_wool", "Frog Livid", "blue_wool", "Scream Livid", "magenta_wool", "Crossed Livid",
			"purple_wool", "Purple Livid", "gray_wool", "Doctor Livid", "white_wool", "Vendetta Livid");
	private static String lividColor = "";
	private static Player livid;
	private static final LividReveal LIVID_REVEAL = new LividReveal();
	private static ClientLevel lividLevel;

	/** The real Livid's name for the wool color above the arena, or "". Public for the self-test. */
	public static String lividFor(String woolPath) {
		return WOOL_TO_LIVID.getOrDefault(woolPath, "");
	}

	private static void tickLivid(Minecraft mc) {
		String f = SkyblockState.dungeonFloor();
		if (!f.equals("F5") && !f.equals("M5")) return;
		if (mc.player.position().distanceTo(Vec3.atCenterOf(LIVID_WOOL)) > 90) return;
		String wool = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(LIVID_WOOL).getBlock()).getPath();
		String name = lividFor(wool);
		if (name.isEmpty()) return;
		if (!LIVID_REVEAL.tick(wool, mc.player.hasEffect(MobEffects.BLINDNESS))) return;
		if (!wool.equals(lividColor)) {
			lividColor = wool;
			livid = null;
			Notify.title(Component.literal(name).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
					Component.literal("is the real Livid").withStyle(ChatFormatting.GRAY), 40);
		}
		if (livid == null || !livid.isAlive()) {
			livid = null;
			for (Player p : mc.level.players()) {
				if (p.getName().getString().equals(name)) {
					livid = p;
					break;
				}
			}
		}
	}
}
