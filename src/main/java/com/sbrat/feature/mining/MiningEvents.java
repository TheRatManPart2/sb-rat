package com.sbrat.feature.mining;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "EVENT READY": a big flashing line in the middle of the screen, with what the event is (and which of your
 * commissions it's for) underneath, when a Dwarven Mines event starts or when you pick up a commission for the
 * event that's running right now (Goblin Raid Slayer during a Goblin Raid, Lucky Raffle during a Raffle…).
 */
public final class MiningEvents {
	/** "⚑ The GOBLIN RAID event starts in 20 seconds! ..." */
	private static final Pattern STARTS = Pattern.compile("(?i)^\\W*The (.+?) event starts in (\\d+) seconds?!.*$");
	private static final long SHOW_MS = 8_000, FLASH_MS = 4_000;

	/** The event in the tab list: name in upper case as Hypixel writes it, and its time line. */
	public record Event(String name, String time, boolean running) {}

	/** One line on what each event is, by (upper-case) event name. */
	private static final Map<String, String> ABOUT = Map.of(
			"GOBLIN RAID", "Raid Goblins are attacking. Kill them for loot.",
			"RAFFLE", "Mine to earn Raffle tickets before the draw.",
			"2X POWDER", "Double powder everywhere in the mines.",
			"BETTER TOGETHER", "Bonus powder while mining near other players.",
			"GONE WITH THE WIND", "Mine facing the wind for bonus powder.",
			"MITHRIL GOURMAND", "Mithril Gourmand is running in the mines.");

	private static long shownAt;
	private static List<Component> context = List.of();
	/** Event (upper case) we already flashed for, so one event flashes once. */
	private static String flashedEvent = "";
	/** Commissions we already flashed for during {@link #flashedEvent}. */
	private static final Set<String> flashedCommissions = new HashSet<>();

	private MiningEvents() {}

	public static void init() {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
				Identifier.fromNamespaceAndPath(SkyTools.MOD_ID, "event_ready"), (g, delta) -> render(g));
		ChatBus.onChat((message, plain) -> {
			if (plain.contains(": ")) return; // someone typing it
			Matcher m = STARTS.matcher(plain.trim());
			if (!m.matches()) return;
			String name = m.group(1).trim().toUpperCase(Locale.ROOT);
			onEvent(new Event(name, "starts in " + m.group(2) + "s", false), Commissions.current());
		});
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 20 != 0 || !Commissions.inMiningArea()) return;
		Event e = parse(SkyblockState.tabLines());
		if (e == null) {
			flashedEvent = "";
			flashedCommissions.clear();
			return;
		}
		if (e.running()) onEvent(e, Commissions.current());
	}

	/** Reads "Event: GOBLIN RAID" + "Ends In: 12m" (or "Starts In: ...") from the tab list. Public for the self-test. */
	public static Event parse(List<String> tab) {
		String name = null, time = "";
		boolean running = true;
		for (String raw : tab) {
			String l = raw.trim();
			if (l.startsWith("Event: ")) name = l.substring(7).trim().toUpperCase(Locale.ROOT);
			else if (name != null && l.startsWith("Ends In: ")) time = "ends in " + l.substring(9).trim();
			else if (name != null && l.startsWith("Starts In: ")) {
				time = "starts in " + l.substring(11).trim();
				running = false;
			}
		}
		return name == null || name.isEmpty() ? null : new Event(name, time, running);
	}

	/** The first unfinished commission that belongs to this event, or null. Public for the self-test. */
	public static String commissionFor(String event, List<Commissions.Commission> commissions) {
		String key = switch (event.toUpperCase(Locale.ROOT)) {
			case "GOBLIN RAID" -> "raid";
			case "RAFFLE" -> "raffle";
			case "2X POWDER" -> "powder";
			default -> null;
		};
		if (key == null) return null;
		for (Commissions.Commission c : commissions) {
			if (!c.done() && c.name().toLowerCase(Locale.ROOT).contains(key)) return c.name();
		}
		return null;
	}

	/** Flashes for a new event, or for a commission that now matches the running one. */
	static void onEvent(Event e, List<Commissions.Commission> commissions) {
		String commission = commissionFor(e.name(), commissions);
		boolean newEvent = !e.name().equals(flashedEvent);
		boolean newCommission = commission != null && !flashedCommissions.contains(commission);
		if (!newEvent && !newCommission) return;
		if (newEvent) {
			flashedEvent = e.name();
			flashedCommissions.clear();
		}
		if (commission != null) flashedCommissions.add(commission);
		if (!SkyToolsConfig.get().mining.eventReadyAlert) return;
		context = contextLines(e, commission);
		shownAt = System.currentTimeMillis();
		Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 1.0f);
		Notify.sound(SoundEvents.PLAYER_LEVELUP, 1.4f);
	}

	/** The lines under "EVENT READY". Public for the self-test. */
	public static List<Component> contextLines(Event e, String commission) {
		List<Component> out = new ArrayList<>();
		var head = Component.literal(pretty(e.name())).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
		if (!e.time().isEmpty()) head.append(Component.literal("  " + e.time()).withStyle(ChatFormatting.GRAY));
		out.add(head);
		String about = ABOUT.get(e.name());
		if (about != null) out.add(Component.literal(about).withStyle(ChatFormatting.WHITE));
		if (commission != null) {
			out.add(Component.literal("For your commission: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(commission).withStyle(ChatFormatting.GREEN)));
		}
		return out;
	}

	/** "GOBLIN RAID" -> "Goblin Raid", "2X POWDER" -> "2x Powder". */
	static String pretty(String upper) {
		StringBuilder b = new StringBuilder();
		for (String w : upper.toLowerCase(Locale.ROOT).split(" ")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(Character.isLetter(w.charAt(0)) ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w);
		}
		return b.toString();
	}

	private static void render(GuiGraphicsExtractor g) {
		long age = System.currentTimeMillis() - shownAt;
		if (shownAt == 0 || age > SHOW_MS) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.options.hideGui) return;
		Font font = mc.font;
		// Fade out over the last second.
		int alpha = age > SHOW_MS - 1000 ? (int) (255 * (SHOW_MS - age) / 1000.0) : 255;
		if (alpha < 8) return;
		int a = alpha << 24;
		// Flash between gold and white for the first few seconds, then stay gold.
		boolean bright = age < FLASH_MS && (age / 250) % 2 == 1;
		int color = a | (bright ? 0xFFFFFF : 0xFFAA00);
		String title = "EVENT READY";
		float scale = 3f;
		int cx = g.guiWidth() / 2;
		int y = g.guiHeight() / 4;
		g.pose().pushMatrix();
		g.pose().translate(cx - font.width(title) * scale / 2f, y);
		g.pose().scale(scale, scale);
		g.text(font, title, 0, 0, color, true);
		g.pose().popMatrix();
		int ty = y + Math.round(font.lineHeight * scale) + 4;
		for (Component line : context) {
			g.text(font, line, cx - font.width(line) / 2, ty, a | 0xFFFFFF, true);
			ty += font.lineHeight + 2;
		}
	}

	/** Self-test only: forget what was flashed. */
	public static void resetForTest() {
		flashedEvent = "";
		flashedCommissions.clear();
		shownAt = 0;
	}

	/** Whether the flash is on screen right now (self-test). */
	public static boolean showing() {
		return shownAt != 0 && System.currentTimeMillis() - shownAt <= SHOW_MS;
	}
}
