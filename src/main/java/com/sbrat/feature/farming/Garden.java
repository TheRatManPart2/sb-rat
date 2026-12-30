package com.sbrat.feature.farming;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.util.Locraw;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Garden helpers: a farming HUD (blocks per second, crops per minute from your tool's counter, pests,
 * visitors), pest outlines and alerts, and what a visitor's request costs vs. what you get for it.
 */
public final class Garden extends HudWidget {
	private static final Pattern COUNTER = Pattern.compile("^(?:Counter|Cultivating): ([\\d,]+)");
	private static final Pattern PESTS = Pattern.compile("ൠ x(\\d+)");
	public static final Pattern PEST_SPAWN = Pattern.compile("(?i)\\b(?:(\\d+) )?Pests? ha(?:s|ve) (?:appeared|spawned) in Plot - ?(\\S+?)!");
	private static final Pattern VISITORS = Pattern.compile("Visitors: \\((\\d+)\\)");

	private static final ArrayDeque<Long> breaks = new ArrayDeque<>();
	private static final ArrayDeque<long[]> counter = new ArrayDeque<>(); // {time, count}
	private static int pests;
	private static String visitors = "";
	private static int lastVisitors = -1;
	private static String nextVisitor = "";
	private static long jacobRemindedFor;
	private static final java.util.Map<String, Long> milestoneLeft = new java.util.HashMap<>();
	private static String heldCrop = "";

	public Garden() {
		super("farming", "Farming", 4, 156);
	}

	public static boolean inGarden() {
		return Locraw.mode().equalsIgnoreCase("garden") || SkyblockState.area().toLowerCase(Locale.ROOT).contains("garden");
	}

	public static void init() {
		HudManager.add(new Garden());
		Visitors.init();
		JacobContests.init();
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
			if (inGarden()) breaks.addLast(System.currentTimeMillis());
		});
		ChatBus.onChat((message, plain) -> {
			if (!inGarden() || !SkyToolsConfig.get().farming.pestAlert || plain.contains(": ")) return;
			Matcher m = PEST_SPAWN.matcher(plain);
			if (m.find()) {
				String n = m.group(1) == null ? "A pest" : m.group(1) + " pests";
				Notify.title(Component.literal("ൠ Pests!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
						Component.literal(n + " in plot " + m.group(2)).withStyle(ChatFormatting.GRAY), 40);
				Notify.ping();
			}
		});
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().farming.visitorProfit || !SkyblockState.inSkyblock()) return;
			if (!SkyblockItems.name(stack).trim().equals("Accept Offer")) return;
			lines.addAll(visitorLines(SkyblockItems.lore(stack)));
		});
	}

	/** The crop of the farming tool you're holding ("" if none). */
	public static String heldCrop() {
		return heldCrop;
	}

	public static void tick(Minecraft mc) {
		if (mc.player != null && SkyblockState.inSkyblock()) JacobContests.tick(mc);
		long now = System.currentTimeMillis();
		while (!breaks.isEmpty() && now - breaks.peekFirst() > 5000) breaks.removeFirst();
		if (mc.player == null || !inGarden()) return;
		if (mc.player.tickCount % 10 == 0) {
			long count = counterOf(mc.player.getMainHandItem());
			String crop = cropOfTool(SkyblockItems.skyblockId(mc.player.getMainHandItem()));
			if (!crop.equals(heldCrop)) counter.clear(); // switched tools
			heldCrop = crop;
			if (count > 0) {
				if (!counter.isEmpty() && counter.peekLast()[1] > count) counter.clear(); // switched tools
				long gained = counter.isEmpty() ? 0 : count - counter.peekLast()[1];
				if (gained > 0 && gained < 5000) milestoneLeft.computeIfPresent(heldCrop, (k, v) -> Math.max(0, v - gained));
				if (counter.isEmpty() || counter.peekLast()[1] != count) counter.addLast(new long[]{now, count});
			}
			while (!counter.isEmpty() && now - counter.peekFirst()[0] > 60_000) counter.removeFirst();
			pests = 0;
			for (String line : SkyblockState.sidebar()) {
				Matcher m = PESTS.matcher(line);
				if (m.find()) pests = Math.max(pests, Integer.parseInt(m.group(1)));
			}
			visitors = "";
			for (String line : SkyblockState.tabLines()) {
				Matcher m = VISITORS.matcher(line);
				if (m.find()) visitors = m.group(1);
				String t = line.trim();
				if (t.startsWith("Next Visitor: ")) nextVisitor = t.substring(14).trim();
			}
			int v = visitors.isEmpty() ? -1 : Integer.parseInt(visitors);
			if (v > lastVisitors && lastVisitors >= 0 && SkyToolsConfig.get().farming.visitorAlert) {
				Notify.title(Component.literal("New visitor!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
						Component.literal(v + " waiting").withStyle(ChatFormatting.GRAY), 30);
				Notify.ping();
			}
			lastVisitors = v;
			Visitors.tick(mc);
			jacobReminder(now);
		}
	}

	/** Jacob's Farming Contests run every hour from :15 to :35 (real time). Minutes left in the current one, or -1. Public for the self-test. */
	public static int jacobMinutesLeft(long millis) {
		int min = (int) ((millis / 60_000L) % 60);
		return min >= 15 && min < 35 ? 35 - min : -1;
	}

	/** Minutes until the next contest starts. Public for the self-test. */
	public static int jacobMinutesUntil(long millis) {
		int min = (int) ((millis / 60_000L) % 60);
		return Math.floorMod(15 - min, 60);
	}

	private static void jacobReminder(long now) {
		if (!SkyToolsConfig.get().farming.jacobReminder || jacobMinutesUntil(now) != 2) return;
		long hour = now / 3_600_000L;
		if (jacobRemindedFor == hour) return;
		jacobRemindedFor = hour;
		List<String> crops = JacobContests.cropsAt(com.sbrat.feature.calendar.CalendarEvents.nextAtMinute(now, 15));
		Notify.chat(Component.literal("Jacob's Farming Contest starts in 2 minutes" + (crops.isEmpty() ? "." : ": " + String.join(", ", crops)))
				.withStyle(ChatFormatting.YELLOW));
		// one hoe farms both sunflowers and moonflowers
		String match = heldCrop.equals("Sunflower") && !crops.contains("Sunflower") ? "Moonflower" : heldCrop;
		if (!match.isEmpty() && crops.contains(match)) {
			Notify.title(Component.literal(match + " contest!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
					Component.literal("Jacob's contest starts in 2 minutes").withStyle(ChatFormatting.GRAY), 50);
		}
		Notify.ping();
	}

	/** Remembers how many crops a milestone still needs (from the Crop Milestones menu). */
	public static void recordMilestone(String crop, long left) {
		milestoneLeft.put(crop, left);
	}

	/** The crop a farming tool harvests ("Nether Wart" for a Newton hoe), or "". Public for the self-test. */
	public static String cropOfTool(String id) {
		if (id.startsWith("THEORETICAL_HOE_")) id = id.substring(16);
		if (id.startsWith("WHEAT")) return "Wheat";
		if (id.startsWith("CARROT")) return "Carrot";
		if (id.startsWith("POTATO")) return "Potato";
		if (id.startsWith("WARTS")) return "Nether Wart";
		if (id.startsWith("CANE")) return "Sugar Cane";
		if (id.startsWith("SUNFLOWER_")) return "Sunflower";
		if (id.startsWith("WILD_ROSE_")) return "Wild Rose";
		// upgraded ones end in _2, _3
		if (id.startsWith("MELON_DICER")) return "Melon";
		if (id.startsWith("PUMPKIN_DICER")) return "Pumpkin";
		if (id.startsWith("CACTUS_KNIFE")) return "Cactus";
		if (id.startsWith("COCO_CHOPPER")) return "Cocoa Beans";
		if (id.startsWith("FUNGI_CUTTER")) return "Mushroom";
		return "";
	}

	/** "1h 12m" for minutes, used by the milestone ETA. Public for the self-test. */
	public static String eta(double minutes) {
		long m = Math.max(1, Math.round(minutes));
		return m >= 60 ? m / 60 + "h " + m % 60 + "m" : m + "m";
	}

	/** A farming tool's crop counter from its lore, or 0. */
	static long counterOf(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		for (String line : SkyblockItems.lore(stack)) {
			Matcher m = COUNTER.matcher(line.trim());
			if (m.find()) return (long) Numbers.parse(m.group(1));
		}
		return 0;
	}

	/** The name tags of the pests around you. */
	private static final com.sbrat.util.PerTick<List<ArmorStand>> PEST_TAGS = new com.sbrat.util.PerTick<>(() -> {
		Minecraft mc = Minecraft.getInstance();
		List<ArmorStand> out = new ArrayList<>();
		for (com.sbrat.util.NameTags.Tag t : com.sbrat.util.NameTags.in(mc, mc.player.getBoundingBox().inflate(96))) {
			if (t.text().contains("ൠ")) out.add(t.stand());
		}
		return out;
	});

	public static void render(Minecraft mc) {
		if (!SkyToolsConfig.get().farming.pestHighlight || mc.player == null || mc.level == null || !inGarden()) return;
		for (ArmorStand s : PEST_TAGS.get()) {
			if (s.isRemoved()) continue;
			var box = Waypoints.lerpedBox(s);
			Waypoints.solid(new net.minecraft.world.phys.AABB(box.getCenter().x - 0.4, box.minY - 1.2, box.getCenter().z - 0.4,
					box.getCenter().x + 0.4, box.minY - 0.4, box.getCenter().z + 0.4), SkyToolsConfig.get().look.pests, true);
			Waypoints.line(mc.player.getEyePosition(Waypoints.partialTick()).add(mc.player.getLookAngle().scale(0.5)),
					box.getCenter(), SkyToolsConfig.get().look.pests, 1.5f);
		}
	}

	/** Tooltip lines for a visitor's Accept Offer button: cost, copper, reward value and profit. Public for the self-test. */
	public static List<Component> visitorLines(List<String> lore) {
		return Visitors.lines(Visitors.parse(lore, Visitors::buyPrice, Visitors::sellPrice, System.currentTimeMillis()));
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().farming.hud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && inGarden();
	}

	@Override
	public List<Component> lines() {
		double bps = breaks.size() / 5.0;
		double perMin = 0;
		if (counter.size() >= 2) {
			long[] a = counter.peekFirst(), b = counter.peekLast();
			if (b[0] > a[0]) perMin = (b[1] - a[1]) * 60_000.0 / (b[0] - a[0]);
		}
		return build(bps, perMin, pests, visitors);
	}

	@Override
	public List<Component> exampleLines() {
		return build(19.8, 1180, 2, "3");
	}

	static List<Component> build(double bps, double perMin, int pests, String visitors) {
		List<Component> out = new ArrayList<>();
		out.add(title("Farming", ChatFormatting.GREEN));
		out.add(Component.literal("BPS: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(String.format(Locale.ROOT, "%.1f", bps)).withStyle(bps >= 19 ? ChatFormatting.GREEN : bps >= 15 ? ChatFormatting.YELLOW : ChatFormatting.RED)));
		if (perMin > 0) out.add(Component.literal("Crops/min: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.full(Math.round(perMin))).withStyle(ChatFormatting.WHITE)));
		Long cropLeft = milestoneLeft.get(heldCrop);
		if (cropLeft != null && perMin > 0) out.add(Component.literal(heldCrop + " milestone: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(cropLeft == 0 ? "done" : eta(cropLeft / perMin)).withStyle(ChatFormatting.AQUA)));
		out.add(Component.literal("Pests: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(String.valueOf(pests)).withStyle(pests > 0 ? ChatFormatting.RED : ChatFormatting.GREEN)));
		if (!visitors.isEmpty()) out.add(Component.literal("Visitors: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(visitors).withStyle(ChatFormatting.AQUA))
				.append(Component.literal(nextVisitor.isEmpty() ? "" : "  next " + nextVisitor).withStyle(ChatFormatting.DARK_GRAY)));
		long now = System.currentTimeMillis();
		int left = jacobMinutesLeft(now);
		out.add(left >= 0
				? Component.literal("Jacob's contest: ").withStyle(ChatFormatting.GRAY).append(Component.literal(left + "m left").withStyle(ChatFormatting.GOLD))
				: Component.literal("Next contest: ").withStyle(ChatFormatting.GRAY).append(Component.literal(jacobMinutesUntil(now) + "m").withStyle(ChatFormatting.YELLOW))
						.append(Component.literal(nextCrops(now)).withStyle(ChatFormatting.DARK_GRAY)));
		return out;
	}

	private static String nextCrops(long now) {
		List<String> crops = JacobContests.cropsAt(com.sbrat.feature.calendar.CalendarEvents.nextAtMinute(now, 15));
		return crops.isEmpty() ? "" : "  " + String.join(", ", crops);
	}
}
