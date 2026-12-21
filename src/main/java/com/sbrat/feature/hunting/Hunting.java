package com.sbrat.feature.hunting;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.data.Prices;
import com.sbrat.util.Locraw;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Hunting: huntable creatures glow in their own color (through walls), a HUD lists the ones near you with
 * their distance and shard price, a line points at the nearest, and the lasso tells you when to reel.
 * Tools › Hunting guide prints the guide. You still catch everything yourself.
 */
public final class Hunting extends HudWidget {
	/** A creature you can hunt: where it lives, how to spot it, its glow color and its shard on the bazaar. */
	public enum Target {
		HIDEONLEAF("Hideonleaf", "foraging_2", "Moonglade Marsh", "a green shulker hiding in the leaves", 0xFFFF55, "SHARD_HIDEONLEAF",
				e -> shulker(e, DyeColor.GREEN)),
		SHELLWISE("Shellwise", "foraging_2", "Moonglade Marsh", "a turtle", 0xFFAA00, "SHARD_SHELLWISE", e -> type(e, "turtle")),
		CORALOT("Coralot", "foraging_2", "Moonglade Marsh", "an axolotl in the water", 0x5599FF, "SHARD_CORALOT", e -> type(e, "axolotl")),
		HIDEONSUN("Hideonsun", "foraging_3", "Torrhus Canyon", "a yellow, orange or brown shulker in the sand", 0x55FFFF, "SHARD_HIDEONSUN",
				e -> shulker(e, DyeColor.YELLOW) || shulker(e, DyeColor.ORANGE) || shulker(e, DyeColor.BROWN)),
		BLUE_JAY("Blue Jay", "foraging_3", "Torrhus Canyon", "a blue parrot", 0x55FF55, "SHARD_BLUE_JAY",
				e -> e instanceof Parrot p && p.getVariant() == Parrot.Variant.BLUE),
		HIDEONFLOOR("Hideonfloor", "safari", "Safari (forest)", "a green shulker on the forest floor", 0xFF55FF, "SHARD_HIDEONFLOOR",
				e -> shulker(e, DyeColor.GREEN)),
		BLOODBAT("Bloodbat", "safari", "Safari (haunted)", "a bat", 0xFF5555, "SHARD_BLOODBAT", e -> type(e, "bat")),
		SPARKLING("Sparkling critter", "safari", "Safari", "any creature tagged SPARKLING", 0xFFD700, "", e -> false);

		public final String name, island, where, looks, shard;
		public final int color;
		final Predicate<Entity> matches;

		Target(String name, String island, String where, String looks, int color, String shard, Predicate<Entity> matches) {
			this.name = name;
			this.island = island;
			this.where = where;
			this.looks = looks;
			this.color = color;
			this.shard = shard;
			this.matches = matches;
		}
	}

	static boolean shulker(Entity e, DyeColor c) {
		return e instanceof Shulker s && s.getColor() == c;
	}

	static boolean type(Entity e, String path) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(path);
	}

	private static final Set<String> ISLANDS = Set.of("foraging_2", "foraging_3", "safari");

	/** Entity id -> glow color, rebuilt a few times a second. Read by the glow mixins. */
	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();
	private static final Map<Target, List<Entity>> nearby = new EnumMap<>(Target.class);
	private static Entity nearest;
	// lasso
	private static Entity lassoed;
	private static int lassoPercent = -1;
	private static boolean reelAlerted;

	public Hunting() {
		super("hunting", "Hunting", 4, 175);
	}

	public static final java.util.regex.Pattern CAPTURE = java.util.regex.Pattern.compile("^CAPTURE! You caught an? .+? and gained (?:an? |(\\d+)x )(.+?) Shard!$");
	private static final Map<String, Integer> shards = new java.util.LinkedHashMap<>();

	public static void init() {
		HudManager.add(new Hunting());
		com.sbrat.core.ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	/** Counts a captured shard. Public for the self-test. */
	public static void onChat(String plain) {
		java.util.regex.Matcher m = CAPTURE.matcher(plain);
		if (m.matches()) shards.merge(m.group(2), m.group(1) == null ? 1 : Integer.parseInt(m.group(1)), Integer::sum);
	}

	public static int shards(String name) {
		return shards.getOrDefault(name, 0);
	}

	public static void clearShards() {
		shards.clear();
	}

	public static boolean onHuntingIsland() {
		return SkyblockState.inSkyblock() && ISLANDS.contains(Locraw.mode().toLowerCase(Locale.ROOT));
	}

	/** Glow color for an entity, or -1. Called by the glow mixins every frame, so it's just a lookup. */
	public static int glowColor(Entity e) {
		Int2IntOpenHashMap g = glow;
		return g.isEmpty() ? -1 : g.getOrDefault(e.getId(), -1);
	}

	public static void tick(Minecraft mc) {
		SkyToolsConfig.Hunting cfg = SkyToolsConfig.get().hunting;
		if (mc.player == null || mc.level == null || !onHuntingIsland()) {
			if (!glow.isEmpty()) glow = new Int2IntOpenHashMap();
			nearby.clear();
			nearest = null;
			lassoed = null;
			lassoPercent = -1;
			return;
		}
		tickLasso(mc);
		if (mc.player.tickCount % 5 != 0) return;
		String island = Locraw.mode().toLowerCase(Locale.ROOT);
		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		nearby.clear();
		nearest = null;
		double best = Double.MAX_VALUE;
		List<Entity> sparkling = cfg.sparkling ? sparklingCritters(mc) : List.of();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || e instanceof ArmorStand || !e.isAlive()) continue;
			Target t = targetFor(e, island);
			if (t == null && sparkling.contains(e)) t = Target.SPARKLING;
			if (t == null) continue;
			nearby.computeIfAbsent(t, k -> new ArrayList<>()).add(e);
			if (cfg.glow) next.put(e.getId(), t.color);
			double d = e.distanceToSqr(mc.player);
			if (d < best) {
				best = d;
				nearest = e;
			}
		}
		glow = next;
	}

	/** Which hunting target an entity is on this island, or null. Public for the self-test. */
	public static Target targetFor(Entity e, String island) {
		for (Target t : Target.values()) {
			if (t.island.equals(island) && t.matches.test(e)) return t;
		}
		return null;
	}

	private static List<Entity> sparklingCritters(Minecraft mc) {
		List<Entity> out = new ArrayList<>();
		for (ArmorStand tag : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(48), ArmorStand::hasCustomName)) {
			if (!Text.strip(tag.getCustomName()).contains("SPARKLING")) continue;
			Entity under = null;
			double bestD = 9;
			for (Entity e : mc.level.getEntities(tag, tag.getBoundingBox().inflate(1.5, 3, 1.5), e -> !(e instanceof ArmorStand) && e != mc.player)) {
				double d = e.distanceToSqr(tag);
				if (d < bestD) {
					bestD = d;
					under = e;
				}
			}
			if (under != null) out.add(under);
		}
		return out;
	}

	// ---------------------------------------------------------------- lasso

	private static void tickLasso(Minecraft mc) {
		if (lassoed == null || !lassoed.isAlive() || !(lassoed instanceof Leashable l) || l.getLeashHolder() != mc.player) {
			lassoed = null;
			lassoPercent = -1;
			reelAlerted = false;
			if (mc.player.tickCount % 5 == 0) {
				for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(24), e -> e instanceof Leashable)) {
					if (((Leashable) e).getLeashHolder() == mc.player) {
						lassoed = e;
						break;
					}
				}
			}
			if (lassoed == null) return;
		}
		int reel = switch (SkyblockItems.skyblockId(mc.player.getMainHandItem())) {
			case "ABYSMAL_LASSO" -> 2;
			case "VINERIP_LASSO", "ENTANGLER_LASSO" -> 3;
			case "EVERSTRETCH_LASSO" -> 4;
			default -> 0;
		};
		for (ArmorStand s : mc.level.getEntitiesOfClass(ArmorStand.class, lassoed.getBoundingBox().inflate(4), ArmorStand::hasCustomName)) {
			Component name = s.getCustomName();
			int p = lassoProgress(name.getString(), name.getSiblings().size(), name.getSiblings().isEmpty() ? "" : name.getSiblings().getFirst().getString(), reel);
			if (p < 0) continue;
			lassoPercent = p;
			if (p == 0 && !reelAlerted && SkyToolsConfig.get().hunting.lassoAlert) {
				reelAlerted = true;
				Notify.title(Component.literal("REEL NOW!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), null, 15);
				Notify.ping();
			} else if (p > 0) {
				reelAlerted = false;
			}
		}
	}

	/**
	 * The lasso's countdown tag is 20 spaces whose first part shrinks as it gets closer; 0 = reel now.
	 * Returns 0-100, or -1 if this isn't the countdown tag. Public for the self-test.
	 */
	public static int lassoProgress(String whole, int parts, String firstPart, int reel) {
		if (!whole.equals(" ".repeat(20)) || parts != 2) return -1;
		return Math.max(0, (int) ((firstPart.length() - reel) / (20f - reel) * 100));
	}

	// ---------------------------------------------------------------- guide

	public static void render(Minecraft mc) {
		Entity n = nearest;
		if (n == null || mc.player == null || !SkyToolsConfig.get().hunting.guideLine || !onHuntingIsland() || !n.isAlive()) return;
		Vec3 from = mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5));
		Waypoints.line(from, Waypoints.lerpedBox(n).getCenter(), 0x55FFFF, 1.5f);
	}

	/** Shard price (bazaar insta-sell), NaN if unknown. */
	static double shardPrice(Target t) {
		if (t.shard.isEmpty()) return Double.NaN;
		var bz = Prices.bazaar(t.shard);
		return bz != null && bz.instaSell() > 0 ? bz.instaSell() : Double.NaN;
	}

	/** Tools › Hunting guide: what you can hunt, where, what it looks like, and what its shard is worth. */
	public static void guide() {
		Notify.chat(Component.literal("Hunting guide").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("  (glowing in their own color on these islands)").withStyle(ChatFormatting.DARK_GRAY)));
		String island = Locraw.mode().toLowerCase(Locale.ROOT);
		for (Target t : Target.values()) {
			double price = shardPrice(t);
			MutableComponent line = Component.literal(" ● ").withStyle(s -> s.withColor(t.color))
					.append(Component.literal(t.name).withStyle(t.island.equals(island) ? ChatFormatting.WHITE : ChatFormatting.GRAY))
					.append(Component.literal(" — " + t.where + ": " + t.looks).withStyle(ChatFormatting.DARK_GRAY));
			if (!Double.isNaN(price)) line.append(Component.literal("  shard " + Numbers.coins(price)).withStyle(ChatFormatting.GOLD));
			Notify.chat(line);
		}
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hunting.hud;
	}

	@Override
	public boolean visible() {
		return onHuntingIsland() || com.sbrat.feature.farming.Trapper.hudVisible();
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = mc();
		List<Component> out = new ArrayList<>();
		out.add(title("Hunting", ChatFormatting.GOLD));
		if (!onHuntingIsland() && com.sbrat.feature.farming.Trapper.hudVisible()) {
			out.addAll(com.sbrat.feature.farming.Trapper.hudLines(mc));
			return out;
		}
		if (lassoPercent >= 0) {
			out.add(lassoPercent == 0
					? Component.literal("Lasso: REEL NOW!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
					: Component.literal("Lasso: wait " + lassoPercent + "%").withStyle(ChatFormatting.YELLOW));
		}
		for (Map.Entry<Target, List<Entity>> e : nearby.entrySet()) {
			double d = Double.MAX_VALUE;
			for (Entity en : e.getValue()) if (mc.player != null) d = Math.min(d, Math.sqrt(en.distanceToSqr(mc.player)));
			out.add(row(e.getKey(), e.getValue().size(), d));
		}
		if (out.size() == 1) out.add(Component.literal("Nothing huntable nearby").withStyle(ChatFormatting.DARK_GRAY));
		if (!shards.isEmpty()) {
			int total = 0;
			double value = 0;
			for (Map.Entry<String, Integer> e : shards.entrySet()) {
				total += e.getValue();
				var bz = Prices.bazaar("SHARD_" + e.getKey().toUpperCase(Locale.ROOT).replace(' ', '_'));
				if (bz != null && bz.instaSell() > 0) value += bz.instaSell() * e.getValue();
			}
			out.add(Component.literal("Shards: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(total)).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(value > 0 ? "  worth " + Numbers.coins(value) : "").withStyle(ChatFormatting.GOLD)));
		}
		return out;
	}

	private static Component row(Target t, int count, double dist) {
		double price = shardPrice(t);
		MutableComponent c = Component.literal("● ").withStyle(s -> s.withColor(t.color))
				.append(Component.literal(t.name + (count > 1 ? " ×" + count : "")).withStyle(ChatFormatting.WHITE))
				.append(Component.literal(dist < Double.MAX_VALUE ? "  " + (int) dist + "m" : "").withStyle(ChatFormatting.GRAY));
		if (!Double.isNaN(price)) c.append(Component.literal("  " + Numbers.coins(price)).withStyle(ChatFormatting.GOLD));
		return c;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(title("Hunting", ChatFormatting.GOLD),
				Component.literal("Lasso: REEL NOW!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
				row(Target.SHELLWISE, 2, 14), row(Target.CORALOT, 1, 31));
	}
}
