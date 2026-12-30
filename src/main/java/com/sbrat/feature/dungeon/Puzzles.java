package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.calendar.SkyblockTime;
import com.sbrat.feature.misc.FairySouls;
import com.sbrat.util.NameTags;
import com.sbrat.util.PerTick;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dungeon puzzle helpers: Three Weirdos, Trivia (Quiz), Blaze, Creeper Beams and Tic Tac Toe. They only
 * show the answer (a highlight, a colored chat line); you still do the puzzle yourself.
 */
public final class Puzzles {
	private Puzzles() {}

	private static SkyToolsConfig.Solvers cfg() {
		return SkyToolsConfig.get().solvers;
	}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyblockState.inDungeon()) return;
			weirdos(plain);
			trivia(plain);
		});
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyblockState.inDungeon()) return message;
			if (cfg().threeWeirdos && WEIRDO.matcher(plain).matches()) {
				return Component.literal("✔ ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD).append(message.copy().withStyle(ChatFormatting.GREEN));
			}
			if (cfg().trivia && !solutions.isEmpty()) {
				Matcher m = TRIVIA_OPTION.matcher(plain);
				if (m.matches()) {
					boolean right = solutions.contains(m.group(2).trim());
					return right
							? Component.literal("     " + m.group(1) + " " + m.group(2) + "  ✔").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
							: Component.literal("     " + m.group(1) + " " + m.group(2)).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.STRIKETHROUGH);
				}
			}
			return message;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (weirdoChest != null && hit.getBlockPos().equals(weirdoChest)) weirdoChest = null;
			return InteractionResult.PASS;
		});
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) {
			weirdoChest = null;
			solutions = List.of();
			creeperBase = null;
			beams.clear();
			return;
		}
		// A found reward chest goes once it's gone (opened, room done); it's only drawn while you're in its room.
		if (weirdoChest != null && mc.player.tickCount % 10 == 0 && mc.level.isLoaded(weirdoChest)
				&& !mc.level.getBlockState(weirdoChest).is(Blocks.CHEST)) weirdoChest = null;
		if (cfg().creeperBeams) tickCreeper(mc);
		if (cfg().ticTacToe && mc.player.tickCount % 5 == 0) tickTicTacToe(mc);
	}

	public static void render(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inDungeon()) return;
		if (cfg().threeWeirdos && weirdoChest != null && RoomFrame.sameRoom(weirdoChest, mc.player.blockPosition())) {
			Waypoints.solid(new AABB(weirdoChest), 0x55FF55, true);
			Waypoints.text(mc, "Reward chest", Vec3.atCenterOf(weirdoChest).add(0, 0.6, 0), 0x55FF55);
		}
		if (cfg().blaze) renderBlaze(mc);
		if (cfg().creeperBeams && creeperBase != null && RoomFrame.sameRoom(creeperBase, mc.player.blockPosition())) renderCreeper();
		if (cfg().ticTacToe && ticTacToeMove != null) {
			Waypoints.solid(new AABB(ticTacToeMove).deflate(0.3), 0x55FF55, true);
		}
	}

	// ---------------------------------------------------------------- Three Weirdos

	/** The lines only the NPC with the reward says (the puzzle always works out that way). */
	public static final Pattern WEIRDO = Pattern.compile("^\\[NPC] ([A-Z][a-z]+): (?:The reward is(?: not in my chest!|n't in any of our chests\\.)"
			+ "|My chest (?:doesn't have the reward\\. We are all telling the truth\\.|has the reward and I'm telling the truth!)"
			+ "|At least one of them is lying, and the reward is not in [A-Z][a-z]+'s chest!"
			+ "|Both of them are telling the truth\\. Also, [A-Z][a-z]+ has the reward in their chest!)$");
	private static BlockPos weirdoChest;

	private static void weirdos(String plain) {
		if (!cfg().threeWeirdos) return;
		Matcher m = WEIRDO.matcher(plain);
		if (!m.matches()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		String name = m.group(1);
		BlockPos me = mc.player.blockPosition();
		for (ArmorStand npc : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(30),
				e -> e.hasCustomName() && Text.strip(e.getCustomName()).trim().equals(name) && RoomFrame.sameRoom(e.blockPosition(), me))) {
			BlockPos at = npc.blockPosition();
			List<BlockPos> chests = new ArrayList<>();
			for (BlockPos p : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 1, 2))) {
				if (mc.level.getBlockState(p).is(Blocks.CHEST)) chests.add(p.immutable());
			}
			BlockPos chest = ownChest(at, chests);
			if (chest == null) continue;
			weirdoChest = chest;
			Notify.title(Component.literal(name).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
					Component.literal("has the reward").withStyle(ChatFormatting.GRAY), 30);
			return;
		}
	}

	/**
	 * The chest that belongs to a weirdo: the one right beside them. The three stand two blocks apart, so a
	 * neighbour's chest can be within reach too, but it's always further away than their own. Public for the self-test.
	 */
	public static BlockPos ownChest(BlockPos npc, List<BlockPos> chests) {
		BlockPos best = null;
		int bestD = Integer.MAX_VALUE;
		for (BlockPos c : chests) {
			int dx = c.getX() - npc.getX(), dz = c.getZ() - npc.getZ(), dy = c.getY() - npc.getY();
			int d = (dx * dx + dz * dz) * 4 + Math.abs(dy);
			if (d < bestD) {
				bestD = d;
				best = c;
			}
		}
		return best;
	}

	// ---------------------------------------------------------------- Trivia

	public static final Pattern TRIVIA_QUESTION = Pattern.compile("^ +([A-Za-z0-9,' ]+\\?)$");
	public static final Pattern TRIVIA_OPTION = Pattern.compile("^ +([ⓐⓑⓒ]) (.+)$");
	private static final Map<String, List<String>> ANSWERS = new HashMap<>();
	private static List<String> solutions = List.of();

	static {
		ANSWERS.put("What is the status of The Watcher?", List.of("Stalker"));
		ANSWERS.put("What is the status of Bonzo?", List.of("New Necromancer"));
		ANSWERS.put("What is the status of Scarf?", List.of("Apprentice Necromancer"));
		ANSWERS.put("What is the status of The Professor?", List.of("Professor"));
		ANSWERS.put("What is the status of Thorn?", List.of("Shaman Necromancer"));
		ANSWERS.put("What is the status of Livid?", List.of("Master Necromancer"));
		ANSWERS.put("What is the status of Sadan?", List.of("Necromancer Lord"));
		for (String w : new String[]{"Maxor", "Goldor", "Storm", "Necron", "Maxor, Storm, Goldor, and Necron"}) {
			ANSWERS.put("What is the status of " + w + "?", List.of("The Wither Lords"));
		}
		ANSWERS.put("Which brother is on the Spider's Den?", List.of("Rick"));
		ANSWERS.put("What is the name of Rick's brother?", List.of("Pat"));
		// "What is the name of the vendor in the Hub who sells stained glass?" comes in two lines.
		ANSWERS.put("glass?", List.of("Wool Weaver"));
		ANSWERS.put("What is the name of the vendor in the Hub who sells stained glass?", List.of("Wool Weaver"));
		ANSWERS.put("What is the name of the person that upgrades pets?", List.of("Kat"));
		ANSWERS.put("What is the name of the lady of the Nether?", List.of("Elle"));
		ANSWERS.put("Which villager in the Village gives you a Rogue Sword?", List.of("Jamie"));
		ANSWERS.put("How many unique minions are there?", List.of("61 Minions"));
		ANSWERS.put("Which of these enemies does not spawn in the Spider's Den?",
				List.of("Zombie Spider", "Cave Spider", "Wither Skeleton", "Dashing Spooder", "Broodfather", "Night Spider"));
		ANSWERS.put("Which of these monsters only spawns at night?", List.of("Zombie Villager", "Ghast"));
		ANSWERS.put("Which of these is not a dragon in The End?", List.of("Zoomer Dragon", "Weak Dragon", "Stonk Dragon", "Holy Dragon",
				"Boomer Dragon", "Booger Dragon", "Older Dragon", "Elder Dragon", "Stable Dragon", "Professor Dragon"));
	}

	private static final Map<String, String> SOUL_ISLANDS = Map.ofEntries(
			Map.entry("Spider's Den", "combat_1"), Map.entry("The End", "combat_3"), Map.entry("The Farming Islands", "farming_1"),
			Map.entry("Crimson Isle", "crimson_isle"), Map.entry("The Park", "foraging_1"), Map.entry("Jerry's Workshop", "winter"),
			Map.entry("Hub", "hub"), Map.entry("The Hub", "hub"), Map.entry("Deep Caverns", "mining_2"), Map.entry("Golemforge", "mining_1"), Map.entry("Gold Mine", "mining_1"),
			Map.entry("Dungeon Hub", "dungeon_hub"), Map.entry("Dwarven Mines", "mining_3"));

	/** The right answer(s) to a Trivia question, empty if unknown. Public for the self-test. */
	public static List<String> answersFor(String question) {
		String q = question.trim();
		if (q.equals("What SkyBlock year is it?")) return List.of("Year " + SkyblockTime.now().year());
		if (q.equals("How many total Fairy Souls are there?")) {
			int n = FairySouls.total();
			return n > 0 ? List.of(n + " Fairy Souls") : List.of();
		}
		Matcher m = Pattern.compile("^How many Fairy Souls are there in (.+)\\?$").matcher(q);
		if (m.matches()) {
			String island = SOUL_ISLANDS.get(m.group(1));
			int n = island == null ? 0 : FairySouls.all(island).size();
			return n > 0 ? List.of(n + " Fairy Souls") : List.of();
		}
		return ANSWERS.getOrDefault(q, List.of());
	}

	private static void trivia(String plain) {
		if (!cfg().trivia) return;
		if (plain.startsWith("[STATUE] Oruo the Omniscient: ")) {
			solutions = List.of();
			return;
		}
		Matcher q = TRIVIA_QUESTION.matcher(plain);
		if (q.matches()) {
			List<String> a = answersFor(q.group(1));
			if (!a.isEmpty()) solutions = a;
			return;
		}
		Matcher o = TRIVIA_OPTION.matcher(plain);
		if (o.matches() && solutions.contains(o.group(2).trim())) {
			Notify.title(Component.literal(o.group(1) + " " + o.group(2).trim()).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), null, 40);
		}
	}

	/** For the self-test: run a chat line through the Trivia logic. */
	public static List<String> feedTrivia(String plain) {
		trivia(plain);
		return solutions;
	}

	// ---------------------------------------------------------------- Blaze

	private static final Pattern BLAZE_HP = Pattern.compile("([\\d,]+)/([\\d,]+)❤");

	/** Max health from a blaze's name tag, or -1. Public for the self-test. */
	public static int blazeHealth(String name) {
		if (!name.contains("Blaze")) return -1;
		Matcher m = BLAZE_HP.matcher(name);
		if (!m.find()) return -1;
		try {
			return Integer.parseInt(m.group(2).replace(",", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** The next two blazes to kill, by their name tags. Empty when you're not in the room. */
	private static final PerTick<List<ArmorStand>> BLAZES = new PerTick<>(() -> nextBlazes(Minecraft.getInstance()));

	private static List<ArmorStand> nextBlazes(Minecraft mc) {
		List<ArmorStand> blazes = new ArrayList<>();
		Map<ArmorStand, Integer> hp = new HashMap<>();
		BlockPos me = mc.player.blockPosition();
		for (NameTags.Tag t : NameTags.in(mc, mc.player.getBoundingBox().inflate(32, 64, 32))) {
			int h = blazeHealth(t.text());
			if (h > 0 && RoomFrame.sameRoom(t.stand().blockPosition(), me)) {
				blazes.add(t.stand());
				hp.put(t.stand(), h);
			}
		}
		if (blazes.size() < 2) return List.of();
		blazes.sort(Comparator.comparingInt(hp::get));
		ArmorStand low = blazes.getFirst(), high = blazes.getLast();
		// The room has two layouts: kill from the highest health down, or the lowest up.
		if (high.getY() < 69) return List.of(high, blazes.get(blazes.size() - 2));
		return low.getY() > 69 ? List.of(low, blazes.get(1)) : List.of();
	}

	private static void renderBlaze(Minecraft mc) {
		List<ArmorStand> next = BLAZES.get();
		if (next.isEmpty()) return;
		AABB first = blazeBox(next.get(0));
		Waypoints.solid(first, 0x55FF55, true);
		Waypoints.text(mc, "1", first.getCenter().add(0, 1.2, 0), 0x55FF55);
		AABB second = blazeBox(next.get(1));
		Waypoints.outline(second, 0xFFFFFF, true);
		Waypoints.line(first.getCenter(), second.getCenter(), 0xFFFFFF, 2f);
	}

	private static AABB blazeBox(ArmorStand nameTag) {
		return Waypoints.lerpedBox(nameTag).inflate(0.3, 0.9, 0.3).move(0, -1.1, 0);
	}

	// ---------------------------------------------------------------- Creeper Beams

	private static final int CREEPER_BASE_Y = 74;
	private static final int[] BEAM_COLORS = {0xFF5555, 0x55FFFF, 0xFFFF55, 0xFF55FF, 0xFFAA00};
	private static BlockPos creeperBase;
	private static final List<BlockPos[]> beams = new ArrayList<>();

	private static boolean lantern(Minecraft mc, BlockPos p) {
		var b = mc.level.getBlockState(p);
		return b.is(Blocks.SEA_LANTERN) || b.is(Blocks.PRISMARINE);
	}

	private static void tickCreeper(Minecraft mc) {
		BlockPos me = mc.player.blockPosition();
		if (creeperBase != null) {
			// Gone as soon as you walk out of the room (it's worked out again if you come back).
			if (!RoomFrame.sameRoom(creeperBase, me) || !lantern(mc, creeperBase)) {
				creeperBase = null;
				beams.clear();
			}
			return;
		}
		if (mc.player.tickCount % 10 != 0) return;
		for (Creeper c : mc.level.getEntitiesOfClass(Creeper.class, mc.player.getBoundingBox().inflate(30),
				e -> RoomFrame.sameRoom(e.blockPosition(), me))) {
			BlockPos base = BlockPos.containing(c.getX(), CREEPER_BASE_Y, c.getZ());
			if (!lantern(mc, base)) continue;
			// The lantern the creeper stands on counts too: one beam runs straight down through the middle into it.
			List<BlockPos> targets = new ArrayList<>();
			for (BlockPos p : BlockPos.betweenClosed(base.offset(-15, -6, -15), base.offset(16, 12, 16))) {
				if (lantern(mc, p)) targets.add(p.immutable());
			}
			beams.clear();
			beams.addAll(solveBeams(new Vec3(base.getX() + 0.5, CREEPER_BASE_Y + 1.75, base.getZ() + 0.5), targets));
			creeperBase = base;
			return;
		}
	}

	/**
	 * Pairs of lanterns whose beam goes through the creeper, best first, no lantern used twice, at most the
	 * four the room needs. Public for the self-test.
	 */
	public static List<BlockPos[]> solveBeams(Vec3 creeper, List<BlockPos> targets) {
		record Pair(BlockPos a, BlockPos b, double dist) {}
		List<Pair> pairs = new ArrayList<>();
		for (int i = 0; i < targets.size(); i++) {
			for (int j = i + 1; j < targets.size(); j++) {
				Vec3 a = Vec3.atCenterOf(targets.get(i)), b = Vec3.atCenterOf(targets.get(j));
				pairs.add(new Pair(targets.get(i), targets.get(j), distanceToSegmentLine(creeper, a, b)));
			}
		}
		pairs.sort(Comparator.comparingDouble(Pair::dist));
		List<BlockPos[]> out = new ArrayList<>();
		List<BlockPos> used = new ArrayList<>();
		for (Pair p : pairs) {
			if (out.size() >= 4) break;
			if (p.dist() > 1.5) break;
			if (used.contains(p.a()) || used.contains(p.b())) continue;
			out.add(new BlockPos[]{p.a(), p.b()});
			used.add(p.a());
			used.add(p.b());
		}
		return out;
	}

	private static double distanceToSegmentLine(Vec3 p, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double len2 = ab.lengthSqr();
		if (len2 == 0) return p.distanceTo(a);
		double t = p.subtract(a).dot(ab) / len2;
		return p.distanceTo(a.add(ab.scale(t)));
	}

	private static void renderCreeper() {
		Minecraft mc = Minecraft.getInstance();
		for (int i = 0; i < beams.size(); i++) {
			BlockPos[] b = beams.get(i);
			boolean done = mc.level.getBlockState(b[0]).is(Blocks.PRISMARINE) && mc.level.getBlockState(b[1]).is(Blocks.PRISMARINE);
			int color = done ? 0x55AA55 : BEAM_COLORS[i % BEAM_COLORS.length];
			Waypoints.outline(new AABB(b[0]), color, true);
			Waypoints.outline(new AABB(b[1]), color, true);
			Waypoints.line(Vec3.atCenterOf(b[0]), Vec3.atCenterOf(b[1]), color, done ? 1f : 3f);
		}
	}

	// ---------------------------------------------------------------- Tic Tac Toe

	private static BlockPos ticTacToeMove;

	private static void tickTicTacToe(Minecraft mc) {
		ticTacToeMove = null;
		BlockPos me = mc.player.blockPosition();
		List<ItemFrame> frames = mc.level.getEntitiesOfClass(ItemFrame.class, mc.player.getBoundingBox().inflate(21),
				f -> f.getItem().has(DataComponents.MAP_ID) && RoomFrame.sameRoom(f.blockPosition(), me));
		if (frames.isEmpty() || frames.size() >= 9 || frames.size() % 2 == 0) return; // only on your turn
		Direction facing = frames.getFirst().getDirection();
		boolean alongZ = facing.getAxis() == Direction.Axis.X; // wall faces east/west -> columns run along z
		int plane = alongZ ? frames.getFirst().blockPosition().getX() : frames.getFirst().blockPosition().getZ();
		TreeSet<Integer> rows = new TreeSet<>(Comparator.reverseOrder());
		TreeSet<Integer> cols = new TreeSet<>();
		Map<Long, Character> marks = new HashMap<>();
		int mid = 0;
		for (ItemFrame f : frames) {
			BlockPos p = f.blockPosition();
			if ((alongZ ? p.getX() : p.getZ()) != plane) return;
			rows.add(p.getY());
			int c = alongZ ? p.getZ() : p.getX();
			cols.add(c);
			mid += c;
			char mark = mapMark(mc, f.getItem());
			if (mark != 0) marks.put(BlockPos.asLong(p.getX(), p.getY(), p.getZ()), mark);
		}
		mid /= frames.size();
		// Empty squares hold buttons: they complete the grid.
		int y0 = rows.last();
		for (int y = y0 - 1; y <= y0 + 3; y++) {
			for (int c = mid - 3; c <= mid + 3; c++) {
				BlockPos p = alongZ ? new BlockPos(plane, y, c) : new BlockPos(c, y, plane);
				if (BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath().endsWith("_button")) {
					rows.add(y);
					cols.add(c);
				}
			}
		}
		if (rows.size() != 3 || cols.size() != 3) return;
		List<Integer> rl = new ArrayList<>(rows), cl = new ArrayList<>(cols);
		char[][] board = new char[3][3];
		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 3; c++) {
				int x = alongZ ? plane : cl.get(c), z = alongZ ? cl.get(c) : plane;
				Character m = marks.get(BlockPos.asLong(x, rl.get(r), z));
				board[r][c] = m == null ? 0 : m;
			}
		}
		int[] move = bestMove(board);
		if (move == null) return;
		int x = alongZ ? plane : cl.get(move[1]), z = alongZ ? cl.get(move[1]) : plane;
		ticTacToeMove = new BlockPos(x, rl.get(move[0]), z);
	}

	/** 'X' (the puzzle's mark) or 'O' (yours) from the middle pixel of a framed map, 0 if unknown. */
	private static char mapMark(Minecraft mc, ItemStack stack) {
		MapId id = stack.get(DataComponents.MAP_ID);
		if (id == null) return 0;
		MapItemSavedData data = MapItem.getSavedData(id, mc.level);
		if (data == null || data.colors == null || data.colors.length < 16384) return 0;
		int color = data.colors[64 * 128 + 64] & 0xFF;
		return color == 114 ? 'X' : color == 33 ? 'O' : 0;
	}

	/** Your best move as O ({row, col}), or null if the board is full or won. Public for the self-test. */
	public static int[] bestMove(char[][] board) {
		if (winner(board) != 0) return null;
		int[] best = null;
		int bestScore = Integer.MIN_VALUE;
		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 3; c++) {
				if (board[r][c] != 0) continue;
				board[r][c] = 'O';
				int s = minimax(board, false, 1);
				board[r][c] = 0;
				if (s > bestScore) {
					bestScore = s;
					best = new int[]{r, c};
				}
			}
		}
		return best;
	}

	private static int minimax(char[][] b, boolean myTurn, int depth) {
		char w = winner(b);
		if (w == 'O') return 10 - depth;
		if (w == 'X') return depth - 10;
		boolean full = true;
		int best = myTurn ? Integer.MIN_VALUE : Integer.MAX_VALUE;
		for (int r = 0; r < 3; r++) {
			for (int c = 0; c < 3; c++) {
				if (b[r][c] != 0) continue;
				full = false;
				b[r][c] = myTurn ? 'O' : 'X';
				int s = minimax(b, !myTurn, depth + 1);
				b[r][c] = 0;
				best = myTurn ? Math.max(best, s) : Math.min(best, s);
			}
		}
		return full ? 0 : best;
	}

	private static char winner(char[][] b) {
		for (int i = 0; i < 3; i++) {
			if (b[i][0] != 0 && b[i][0] == b[i][1] && b[i][1] == b[i][2]) return b[i][0];
			if (b[0][i] != 0 && b[0][i] == b[1][i] && b[1][i] == b[2][i]) return b[0][i];
		}
		if (b[1][1] != 0 && ((b[0][0] == b[1][1] && b[1][1] == b[2][2]) || (b[0][2] == b[1][1] && b[1][1] == b[2][0]))) return b[1][1];
		return 0;
	}
}
