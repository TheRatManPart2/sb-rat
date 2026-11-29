package com.sbrat.feature.events;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.events.FruitDiggingSolver.Fruit;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Carnival Fruit Digging helper: tracks the 7×7 sand patch, every clue the shovel gives and every fruit that
 * shows up, then highlights the best square to dig and which shovel mode to use (see {@link FruitDiggingSolver}).
 * It only shows; you dig.
 */
public final class FruitDigging extends HudWidget {
	public static final String START = "[NPC] Carnival Pirateman: Good luck, matey!";
	private static final Pattern END = Pattern.compile("^ {20,}Fruit Digging\\s*$");
	public static final Pattern TREASURE = Pattern.compile("^TREASURE! There is an? (.+) nearby\\.$");
	public static final Pattern NO_FRUIT = Pattern.compile("^(?:TREASURE|ANCHOR)! There are no fruits nearby!$");
	public static final Pattern MINES = Pattern.compile("^MINES! There (?:is|are) (\\d+) bombs? hidden nearby\\.$");
	public static final Pattern REVEAL = Pattern.compile("^([A-Za-z ]+?)(?: \\(\\+[\\d,]+\\))?$");
	/** The sand patch: x -112..-106, z 19..25, at y 72. */
	public static final int X0 = -112, Z0 = 19, Y = 72;
	/** Fruit head textures (from SkyHanni's public repo data). */
	private static final Map<String, Fruit> TEXTURES = Map.of(
			"a76a2811d1e176a07b6d0a657b910f134896ce30850f6e80c7c83732d85381ea", Fruit.BOMB,
			"407b275d28b927b1bf7f6dd9f45fbdad2af8571c54c8f027d1bff6956fbf3c16", Fruit.RUM,
			"f363a62126a35537f8189343a22660de75e810c6ac004a7d3da65f1c040a839", Fruit.MANGO,
			"17ea278d6225c447c5943d652798d0bbbd1418434ce8c54c54fdac79994ddd6c", Fruit.APPLE,
			"efe4ef83baf105e8dee6cf03dfe7407f1911b3b9952c891ae34139560f2931d6", Fruit.WATERMELON,
			"40824d18079042d5769f264f44394b95b9b99ce689688cc10c9eec3f882ccc08", Fruit.POMEGRANATE,
			"10ceb1455b471d016a9f06d25f6e468df9fcf223e2c1e4795b16e84fcca264ee", Fruit.COCONUT,
			"c92b099a62cd2fbf8ada09dec145c75d7fda4dc57b968bea3a8fa11e37aa48b2", Fruit.CHERRY,
			"ac268d36c2c6047ffeec00124096376b56dbb4d756a55329363a1b27fcd659cd", Fruit.DURIAN,
			"3cc761bcb0579763d9b8ab6b7b96fa77eb6d9605a804d838fec39e7b25f95591", Fruit.DRAGONFRUIT);
	private static final AABB AREA = new AABB(X0 - 1, Y - 2, Z0 - 1, X0 + 8, Y + 4, Z0 + 8);

	private static boolean playing;
	private static Fruit[] known = new Fruit[FruitDiggingSolver.CELLS];
	private static boolean[] sand = new boolean[FruitDiggingSolver.CELLS];
	private static boolean[] blownUp = new boolean[FruitDiggingSolver.CELLS];
	private static final List<FruitDiggingSolver.Clue> clues = new ArrayList<>();
	private static final Map<Integer, Integer> minesAt = new java.util.HashMap<>();
	private static final Set<Integer> seenItems = new HashSet<>();
	private static final Set<Integer> counted = new HashSet<>();
	private static int digs, lastDug = -1, applesDug, cherriesDug, cluedDig = -1;
	private static long lastDugAt, pendingAt;
	/** A clue that arrived before its dig showed up (applied to the next dig). */
	private static java.util.function.Function<int[], FruitDiggingSolver.Clue> pending;
	private static int[] lastDugAround = new int[0];
	private static boolean dirty;
	private static FruitDiggingSolver.Advice advice;
	private static ClientLevel lastLevel;

	private FruitDigging() {
		super("fruit_digging", "Fruit Digging", 4, 150);
	}

	public static void init() {
		HudManager.add(new FruitDigging());
		ChatBus.onChat((message, plain) -> onChat(plain));
		reset();
	}

	/** On the Hub with the helper turned on (the sand patch itself is found by its coordinates). */
	private static boolean on() {
		var c = SkyToolsConfig.get().misc;
		return c.fruitDigging && c.carnivalHelpers && SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("hub");
	}

	static void reset() {
		playing = false;
		known = new Fruit[FruitDiggingSolver.CELLS];
		sand = new boolean[FruitDiggingSolver.CELLS];
		java.util.Arrays.fill(sand, true);
		blownUp = new boolean[FruitDiggingSolver.CELLS];
		clues.clear();
		minesAt.clear();
		seenItems.clear();
		counted.clear();
		digs = 0;
		lastDug = -1;
		lastDugAt = 0;
		lastDugAround = new int[0];
		applesDug = cherriesDug = 0;
		cluedDig = -1;
		pending = null;
		pendingAt = 0;
		advice = null;
		dirty = false;
	}

	/** The square at a world position, or -1 outside the patch. Public for the self-test. */
	public static int cellAt(int x, int z) {
		int col = x - X0, row = z - Z0;
		return col < 0 || col >= FruitDiggingSolver.SIZE || row < 0 || row >= FruitDiggingSolver.SIZE ? -1 : row * FruitDiggingSolver.SIZE + col;
	}

	public static BlockPos blockOf(int cell) {
		return new BlockPos(X0 + cell % FruitDiggingSolver.SIZE, Y, Z0 + cell / FruitDiggingSolver.SIZE);
	}

	/** Called (from the block update hook) before the server's change is applied. */
	public static void onBlockUpdate(BlockPos pos, BlockState old, BlockState now) {
		if (!playing || pos.getY() != Y) return;
		int cell = cellAt(pos.getX(), pos.getZ());
		if (cell < 0 || !old.is(Blocks.SAND) || now.is(Blocks.SAND)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.isSameThread()) changed(cell, now);
		else mc.execute(() -> changed(cell, now));
	}

	private static void changed(int cell, BlockState now) {
		if (!playing || !sand[cell]) return;
		sand[cell] = false;
		if (now.is(Blocks.SANDSTONE)) {
			digs++;
			lastDug = cell;
			lastDugAt = System.currentTimeMillis();
			// a clue is about the squares that were still sand when this one was dug
			List<Integer> around = new ArrayList<>();
			for (int n : FruitDiggingSolver.neighbours(cell)) if (sand[n]) around.add(n);
			lastDugAround = around.stream().mapToInt(Integer::intValue).toArray();
			countDug(cell);
			if (pending != null && System.currentTimeMillis() - pendingAt < 1_500L) addClue(pending);
			pending = null;
		} else if (now.is(Blocks.SANDSTONE_STAIRS)) {
			blownUp[cell] = true;
		}
		dirty = true;
	}

	private static void countDug(int cell) {
		Fruit f = known[cell];
		if (f == null || sand[cell] || blownUp[cell] || !counted.add(cell)) return;
		if (f == Fruit.APPLE) applesDug++;
		if (f == Fruit.CHERRY) cherriesDug++;
	}

	private static boolean fresh() {
		return lastDug >= 0 && System.currentTimeMillis() - lastDugAt < 3_000L;
	}

	/** One clue per dig: it belongs to the dig just made, or (if that one already has its clue) to the next. */
	private static void clue(java.util.function.Function<int[], FruitDiggingSolver.Clue> make) {
		if (fresh() && cluedDig != digs) addClue(make);
		else {
			pending = make;
			pendingAt = System.currentTimeMillis();
		}
	}

	private static void addClue(java.util.function.Function<int[], FruitDiggingSolver.Clue> make) {
		FruitDiggingSolver.Clue c = make.apply(lastDugAround);
		clues.add(c);
		cluedDig = digs;
		if (c instanceof FruitDiggingSolver.Bombs b) minesAt.put(lastDug, b.count());
		dirty = true;
	}

	static void onChat(String plain) {
		String p = plain.trim();
		if (p.equals(START)) {
			reset();
			playing = on();
			dirty = playing;
			return;
		}
		if (!playing) return;
		if (END.matcher(plain).matches()) {
			reset();
			return;
		}
		Matcher m = MINES.matcher(p);
		if (m.matches()) {
			int bombs = Integer.parseInt(m.group(1));
			clue(around -> new FruitDiggingSolver.Bombs(around, bombs));
			return;
		}
		m = TREASURE.matcher(p);
		if (m.matches()) {
			Fruit f = Fruit.byName(m.group(1));
			if (f != null && f.edible) clue(around -> new FruitDiggingSolver.Best(around, f));
			return;
		}
		if (NO_FRUIT.matcher(p).matches()) clue(FruitDiggingSolver.NoFruit::new);
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			reset();
		}
		if (!playing || mc.level == null) return;
		if (!on()) {
			reset();
			return;
		}
		if (mc.player != null && mc.player.tickCount % 4 == 0) watchEntities(mc.level);
		if (dirty) {
			dirty = false;
			advice = FruitDiggingSolver.advise(board(), digs * 7919L + clues.size());
		}
	}

	/** Names over dug or shown squares ("Mango (+300)"), and the heads an Anchor drops. */
	private static void watchEntities(ClientLevel level) {
		for (ArmorStand stand : level.getEntitiesOfClass(ArmorStand.class, AREA)) {
			if (!stand.hasCustomName()) continue;
			Matcher m = REVEAL.matcher(Text.strip(stand.getCustomName()).trim());
			if (!m.matches()) continue;
			Fruit f = Fruit.byName(m.group(1));
			int cell = cellAt(stand.getBlockX(), stand.getBlockZ());
			if (f == null || cell < 0 || known[cell] == f) continue;
			known[cell] = f;
			countDug(cell);
			dirty = true;
		}
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, AREA)) {
			if (!seenItems.add(item.getId())) continue;
			Fruit f = TEXTURES.get(SkyblockItems.headTexture(item.getItem()));
			int cell = cellAt(item.getBlockX(), item.getBlockZ());
			if (f == null || cell < 0) continue;
			if (known[cell] == null) known[cell] = f;
			// an Anchor marks the worst fruit next to the square just dug
			if (fresh() && f.edible && cluedDig != digs && contains(lastDugAround, cell)) addClue(around -> new FruitDiggingSolver.Worst(around, f));
			dirty = true;
		}
	}

	private static boolean contains(int[] a, int v) {
		for (int x : a) if (x == v) return true;
		return false;
	}

	private static FruitDiggingSolver.Board board() {
		Fruit last = lastDug >= 0 ? known[lastDug] : null;
		double mult = last == Fruit.POMEGRANATE ? 1.5 : last == Fruit.DURIAN ? 0.5 : 1;
		return new FruitDiggingSolver.Board(known.clone(), sand.clone(), blownUp.clone(), List.copyOf(clues),
				applesDug, cherriesDug, mult, last == Fruit.COCONUT, FruitDiggingSolver.MAX_DIGS - digs);
	}

	public static void render(Minecraft mc) {
		if (!playing || mc.player == null || !on()) return;
		FruitDiggingSolver.Advice a = advice;
		for (int cell = 0; cell < FruitDiggingSolver.CELLS; cell++) {
			BlockPos pos = blockOf(cell);
			Vec3 top = Vec3.atCenterOf(pos).add(0, 0.6, 0);
			Integer mines = minesAt.get(cell);
			if (mines != null) Waypoints.text(mc, mines + (mines == 1 ? " bomb" : " bombs"), top, 0xFFFFFF);
			if (!sand[cell]) continue;
			Fruit f = known[cell];
			if (f != null) {
				Waypoints.text(mc, f.label, top, f == Fruit.BOMB || f == Fruit.RUM ? 0xFF5555 : 0xFFD24D);
			} else if (a != null && a.bomb()[cell] > 0.97) {
				Waypoints.outline(new AABB(pos), 0xFF5555, false);
			}
		}
		if (a != null && sand[a.cell()]) {
			BlockPos pos = blockOf(a.cell());
			Waypoints.solid(new AABB(pos).inflate(0.01), 0x55FF55, true);
			Waypoints.text(mc, "Dig (" + a.shovel() + ") " + Math.round(a.bombChance() * 100) + "% bomb", Vec3.atCenterOf(pos).add(0, 0.9, 0), 0x55FF55);
		}
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().misc.fruitDigging;
	}

	@Override
	public boolean visible() {
		return playing && on();
	}

	@Override
	public List<Component> lines() {
		return build(advice, digs, known);
	}

	@Override
	public List<Component> exampleLines() {
		return build(new FruitDiggingSolver.Advice(24, "Anchor", 0.08, 300, new double[FruitDiggingSolver.CELLS], 700, false), 3, new Fruit[FruitDiggingSolver.CELLS]);
	}

	static List<Component> build(FruitDiggingSolver.Advice a, int digs, Fruit[] found) {
		List<Component> out = new ArrayList<>();
		out.add(title("Fruit Digging  " + digs + "/" + FruitDiggingSolver.MAX_DIGS, ChatFormatting.GOLD));
		if (a == null) {
			out.add(Component.literal(digs >= FruitDiggingSolver.MAX_DIGS ? "No digs left" : "Working it out...").withStyle(ChatFormatting.GRAY));
		} else {
			out.add(Component.literal("Dig " + FruitDiggingSolver.label(a.cell())).withStyle(ChatFormatting.GREEN)
					.append(Component.literal(" with " + a.shovel()).withStyle(ChatFormatting.WHITE))
					.append(Component.literal("  " + Math.round(a.bombChance() * 100) + "% bomb").withStyle(a.bombChance() > 0.3 ? ChatFormatting.RED : ChatFormatting.GRAY)));
			if (a.clash()) out.add(Component.literal("Clues don't add up (missed one?)").withStyle(ChatFormatting.RED));
		}
		Map<Fruit, Integer> left = new EnumMap<>(Fruit.class);
		for (Fruit f : Fruit.values()) if (f.edible) left.put(f, f.count);
		for (Fruit f : found) if (f != null && f.edible) left.merge(f, -1, Integer::sum);
		StringBuilder sb = new StringBuilder();
		for (Fruit f : new Fruit[]{Fruit.DRAGONFRUIT, Fruit.DURIAN, Fruit.MANGO, Fruit.CHERRY}) {
			int n = Math.max(0, left.get(f));
			if (n == 0) continue;
			if (!sb.isEmpty()) sb.append("  ");
			sb.append(f.label).append(' ').append(n);
		}
		if (!sb.isEmpty()) out.add(Component.literal("Left: " + sb).withStyle(ChatFormatting.GRAY));
		return out;
	}
}
