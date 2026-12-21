package com.sbrat.feature.farming;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Trevor the Trapper (Mushroom Desert): press Y (or turn on auto-accept) to take his quest, a waypoint to the one area your
 * animal is in, and the animal glows in its rarity's color. You still accept, chase and kill it yourself.
 */
public final class Trapper {
	public static final Pattern QUEST = Pattern.compile("^\\[NPC] Trevor: You can find your (\\w+) animal near the (.+?)\\.?$");
	public static final Pattern ANIMAL = Pattern.compile("(Trackable|Untrackable|Undetected|Endangered|Elusive) (Cow|Horse|Sheep|Pig|Rabbit|Chicken)");
	private static final String PROMPT = "Click an option: [YES] - [NO]";
	private static final String DONE = "Return to the Trapper soon to get a new animal to hunt!";
	private static final String OUT_OF_TIME = "You ran out of time and the animal disappeared!";
	/** Where each area is (the middle of it). */
	public static final Map<String, BlockPos> AREAS = Map.of(
			"Oasis", new BlockPos(126, 77, -456), "Mushroom Gorge", new BlockPos(300, 80, -509),
			"Overgrown Mushroom Cave", new BlockPos(242, 60, -389), "Desert Settlement", new BlockPos(184, 86, -384),
			"Glowing Mushroom Cave", new BlockPos(199, 50, -512), "Desert Mountain", new BlockPos(255, 148, -518));

	private static final int GREEN = 0x55FF55;
	private static String acceptCommand;
	private static long promptAt;
	/** Auto-accept: send the YES at this time (a short pause after the prompt), or 0. */
	private static long autoAt;
	/** Auto-back: warp back to Trevor at this time (a short pause after the animal is caught), or 0. */
	private static long warpAt;
	private static String area = "", rarity = "";
	private static volatile Int2IntOpenHashMap glow = new Int2IntOpenHashMap();
	// for the Hunting HUD
	private static long questAt;
	private static int caught;
	private static Animal animal;
	private static String animalRarity = "";

	private Trapper() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> onChat(message, plain.trim()));
	}

	private static boolean here() {
		return SkyToolsConfig.get().farming.trapper && SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("farming_1");
	}

	static void onChat(Component message, String plain) {
		if (!here()) return;
		if (plain.contains(PROMPT)) {
			String cmd = yesCommand(message);
			if (cmd == null) return;
			acceptCommand = cmd;
			promptAt = System.currentTimeMillis();
			if (SkyToolsConfig.get().farming.trapperAutoAccept) {
				autoAt = promptAt + 400L;
				return;
			}
			Notify.chat(Component.literal("Press ").withStyle(ChatFormatting.GRAY)
					.append(Keybinds.trapperAccept.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(" to accept Trevor's quest.").withStyle(ChatFormatting.GRAY)));
			return;
		}
		Matcher m = QUEST.matcher(plain);
		if (m.matches()) {
			rarity = m.group(1);
			area = Text.strip(m.group(2)).trim();
			questAt = System.currentTimeMillis();
			acceptCommand = null;
			autoAt = 0;
			return;
		}
		if (plain.equals(DONE) || plain.equals(OUT_OF_TIME)) {
			if (plain.equals(DONE) && !area.isEmpty()) {
				caught++;
				if (SkyToolsConfig.get().farming.trapperAutoBack) warpAt = System.currentTimeMillis() + 1_000L;
			}
			area = "";
			animal = null;
		}
	}

	/** The command behind the [YES] in Trevor's prompt, or null. Public for the self-test. */
	public static String yesCommand(Component message) {
		for (Component part : message.toFlatList()) {
			if (part.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run) {
				// Only Hypixel's "/chatprompt <id> YES" is ever sent, never any other command a message carries.
				String c = run.command().trim();
				if (c.startsWith("/")) c = c.substring(1);
				if (c.matches("chatprompt [A-Za-z0-9-]{1,64} YES")) return c;
			}
		}
		return null;
	}

	public static void tick(Minecraft mc) {
		boolean accept = false;
		while (Keybinds.trapperAccept.consumeClick()) accept = true;
		long now = System.currentTimeMillis();
		if (autoAt != 0 && now >= autoAt) {
			autoAt = 0;
			accept = SkyToolsConfig.get().farming.trapperAutoAccept;
		}
		if (warpAt != 0 && now >= warpAt) {
			warpAt = 0;
			if (SkyToolsConfig.get().farming.trapperAutoBack && mc.getConnection() != null && here()) mc.getConnection().sendCommand("warp trapper");
		}
		if (accept && acceptCommand != null && now - promptAt < 20_000L && mc.getConnection() != null && here()) {
			mc.getConnection().sendCommand(acceptCommand);
			acceptCommand = null;
			autoAt = 0;
		}
		if (mc.player == null || mc.level == null || mc.player.tickCount % 4 != 0) return;
		if (!here()) {
			if (!glow.isEmpty()) glow = new Int2IntOpenHashMap();
			area = "";
			animal = null;
			return;
		}
		boolean glowOn = SkyToolsConfig.get().farming.trapperGlow;
		Int2IntOpenHashMap next = new Int2IntOpenHashMap();
		Animal closest = null;
		String closestRarity = "";
		double closestDist = Double.MAX_VALUE;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
			Matcher m = ANIMAL.matcher(Text.strip(stand.getCustomName()));
			if (!m.find()) continue;
			Animal best = animalUnder(mc, stand, m.group(2));
			if (best == null) continue;
			if (glowOn) next.put(best.getId(), rarityColor(m.group(1)));
			double d = best.distanceToSqr(mc.player);
			if (d < closestDist) {
				closestDist = d;
				closest = best;
				closestRarity = m.group(1);
			}
		}
		// Keep the animal we had if its name tag drops out for a moment (it flickers while the animal runs).
		Animal had = animal;
		if (closest == null && had != null && had.isAlive() && !had.isRemoved() && had.distanceTo(mc.player) < 128) {
			if (glowOn) next.put(had.getId(), rarityColor(animalRarity));
		} else {
			animal = closest;
			animalRarity = closestRarity;
		}
		glow = next;
	}

	/**
	 * The animal a "Trackable Cow"-style name tag belongs to: the right kind of animal right under the tag
	 * (the tag floats just above its head), so a random cow next to yours isn't picked.
	 */
	private static Animal animalUnder(Minecraft mc, ArmorStand tag, String kind) {
		Animal best = null;
		double bestScore = Double.MAX_VALUE;
		for (Animal a : mc.level.getEntitiesOfClass(Animal.class, tag.getBoundingBox().inflate(1.5, 4, 1.5), x -> x.isAlive())) {
			double dx = a.getX() - tag.getX(), dz = a.getZ() - tag.getZ();
			double dy = Math.abs(a.getBoundingBox().maxY - tag.getY());
			double score = dx * dx + dz * dz + dy * 0.25;
			if (!Text.strip(a.getType().getDescription()).equalsIgnoreCase(kind)) score += 100;
			if (score < bestScore) {
				bestScore = score;
				best = a;
			}
		}
		return best;
	}

	/** Trapper animal rarities in their usual colors. Public for the self-test. */
	public static int rarityColor(String rarity) {
		return switch (rarity.toUpperCase(java.util.Locale.ROOT)) {
			case "UNTRACKABLE" -> 0x55FF55;
			case "UNDETECTED" -> 0x5555FF;
			case "ENDANGERED" -> 0xAA00AA;
			case "ELUSIVE" -> 0xFF55FF;
			default -> 0xFFFFFF;
		};
	}

	/** Hide the blindness fog here (the trapper's animals blind you)? */
	public static boolean hideBlindness() {
		return SkyToolsConfig.get().farming.trapperNoBlindness && SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("farming_1");
	}

	public static int glowColor(Entity e) {
		Int2IntOpenHashMap g = glow;
		return g.isEmpty() ? -1 : g.getOrDefault(e.getId(), -1);
	}

	/** Show the Trapper part of the Hunting HUD? (Mushroom Desert with the Trapper helper on.) */
	public static boolean hudVisible() {
		return here();
	}

	/** The Trapper rows for the Hunting HUD. */
	public static java.util.List<Component> hudLines(Minecraft mc) {
		java.util.List<Component> out = new java.util.ArrayList<>();
		long now = System.currentTimeMillis();
		if (acceptCommand != null && now - promptAt < 20_000L) {
			out.add(SkyToolsConfig.get().farming.trapperAutoAccept
					? Component.literal("Trapper: accepting quest...").withStyle(ChatFormatting.YELLOW)
					: Component.literal("Trapper: press ").withStyle(ChatFormatting.GRAY)
							.append(Keybinds.trapperAccept.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW))
							.append(Component.literal(" to accept").withStyle(ChatFormatting.GRAY)));
		} else if (area.isEmpty()) {
			out.add(Component.literal("Trapper: no quest, talk to Trevor").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			int color = rarityColor(rarity);
			String r = rarity.isEmpty() ? "" : rarity.charAt(0) + rarity.substring(1).toLowerCase(java.util.Locale.ROOT);
			out.add(Component.literal("Trapper: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(r).withStyle(s -> s.withColor(color)))
					.append(Component.literal("  " + com.sbrat.util.Numbers.duration(now - questAt)).withStyle(ChatFormatting.DARK_GRAY)));
			BlockPos pos = AREAS.get(area);
			MutableComponent where = Component.literal(" Area: ").withStyle(ChatFormatting.GRAY).append(Component.literal(area).withStyle(ChatFormatting.WHITE));
			if (pos != null && mc.player != null) where.append(Component.literal("  " + (int) Math.sqrt(mc.player.blockPosition().distSqr(pos)) + "m").withStyle(ChatFormatting.GRAY));
			out.add(where);
			Animal a = animal;
			if (a != null && a.isAlive() && mc.player != null) {
				String name = animalRarity + " " + Text.strip(a.getType().getDescription());
				out.add(Component.literal(" Animal: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(name).withStyle(s -> s.withColor(rarityColor(animalRarity))))
						.append(Component.literal("  " + (int) a.distanceTo(mc.player) + "m").withStyle(ChatFormatting.GRAY)));
			} else {
				out.add(Component.literal(" Animal: not in sight yet").withStyle(ChatFormatting.DARK_GRAY));
			}
		}
		if (caught > 0) out.add(Component.literal(" Caught this session: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(String.valueOf(caught)).withStyle(ChatFormatting.WHITE)));
		return out;
	}

	public static void render(Minecraft mc) {
		if (area.isEmpty() || !here()) return;
		// One green waypoint, like the mining area markers: on your animal once it's in sight, else at its area.
		Animal a = animal;
		if (a != null && a.isAlive() && mc.player != null) {
			// ESP: a box through walls, its name and distance above it, and a line from your crosshair to it.
			net.minecraft.world.phys.AABB box = Waypoints.lerpedBox(a).inflate(0.1);
			int color = rarityColor(animalRarity);
			Waypoints.solid(box, GREEN, true);
			Waypoints.outline(box.inflate(0.05), color == 0xFFFFFF ? GREEN : color, true);
			String name = animalRarity + " " + Text.strip(a.getType().getDescription()) + " (" + (int) a.distanceTo(mc.player) + "m)";
			Waypoints.text(mc, name, new Vec3(box.getCenter().x, box.maxY + 0.3, box.getCenter().z), GREEN);
			if (SkyToolsConfig.get().farming.trapperTracer) {
				Vec3 from = mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5));
				Waypoints.line(from, box.getCenter(), GREEN, 2f);
			}
			return;
		}
		BlockPos pos = AREAS.get(area);
		if (pos == null) return;
		Waypoints.drawMarker(mc, "Trapper: " + area, Vec3.atCenterOf(pos), GREEN);
		Waypoints.beam(pos, GREEN);
	}
}
