package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Your own reminders: /sbr remind 10m Check the minions. They're saved with your settings, so they survive a
 * restart; one that came due while the game was closed goes off as soon as you're back in a world.
 */
public final class Reminders {
	public static final int MAX = 20;
	private static final long SNOOZE_MS = 5 * 60_000L;
	private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT);
	private static final DateTimeFormatter H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US);

	private static int tick;

	private Reminders() {}

	public static void init() {
		HudManager.add(new Hud());
	}

	private static List<SkyToolsConfig.Reminder> list() {
		return SkyToolsConfig.get().misc.reminderList;
	}

	// ---- commands ----

	public static void add(String input) {
		ReminderTime.Parsed p;
		try {
			p = ReminderTime.parse(input, ZonedDateTime.now());
		} catch (ReminderTime.Bad e) {
			Notify.chat(Component.literal(e.getMessage()).withStyle(ChatFormatting.RED));
			Notify.chat(Component.literal("Example: /sbr remind 10m Check the minions").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (list().size() >= MAX) {
			Notify.chat(Component.literal("You already have " + MAX + " reminders. Cancel one first (/sbr remind list).").withStyle(ChatFormatting.RED));
			return;
		}
		list().add(new SkyToolsConfig.Reminder(p.text(), p.atMs(), p.repeatMs()));
		sort();
		SkyToolsConfig.save();
		long now = System.currentTimeMillis();
		MutableComponent msg = Component.literal("Okay, I'll remind you ").withStyle(ChatFormatting.GRAY);
		if (p.repeatMs() > 0) msg.append(Component.literal("every " + ReminderTime.every(p.repeatMs())).withStyle(ChatFormatting.YELLOW));
		else msg.append(Component.literal("in " + ReminderTime.left(p.atMs() - now)).withStyle(ChatFormatting.YELLOW))
				.append(Component.literal(" (" + clock(p.atMs()) + ")").withStyle(ChatFormatting.DARK_GRAY));
		msg.append(Component.literal(": ").withStyle(ChatFormatting.GRAY)).append(Component.literal(p.text()).withStyle(ChatFormatting.WHITE));
		if (!SkyToolsConfig.get().misc.reminders) msg.append(Component.literal(" (reminders are turned off in Misc › Reminders)").withStyle(ChatFormatting.RED));
		Notify.chat(msg);
	}

	public static void showList() {
		List<SkyToolsConfig.Reminder> all = list();
		if (all.isEmpty()) {
			Notify.chat("No reminders set. Try /sbr remind 10m Check the minions, /sbr remind at 18:30 Dark Auction or /sbr remind every 20m Drink a potion.");
			return;
		}
		Notify.chat(Component.literal("Your reminders:").withStyle(ChatFormatting.YELLOW));
		long now = System.currentTimeMillis();
		for (int i = 0; i < all.size(); i++) {
			SkyToolsConfig.Reminder r = all.get(i);
			int n = i + 1;
			MutableComponent line = Component.literal("  " + n + ". ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(r.text).withStyle(ChatFormatting.WHITE))
					.append(Component.literal(" in " + ReminderTime.left(r.atMs - now)).withStyle(ChatFormatting.YELLOW))
					.append(Component.literal(" (" + clock(r.atMs) + (r.repeatMs > 0 ? ", every " + ReminderTime.every(r.repeatMs) : "") + ") ")
							.withStyle(ChatFormatting.DARK_GRAY))
					.append(Component.literal("[Cancel]").withStyle(s -> s.withColor(ChatFormatting.RED)
							.withClickEvent(new ClickEvent.RunCommand("/sbrat remind cancel " + n + " " + r.text))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("Cancel this reminder")))));
			Notify.chat(line);
		}
	}

	public static void cancel(int number) {
		List<SkyToolsConfig.Reminder> all = list();
		if (number < 1 || number > all.size()) {
			Notify.chat(Component.literal("There's no reminder " + number + ". See /sbr remind list.").withStyle(ChatFormatting.RED));
			return;
		}
		SkyToolsConfig.Reminder r = all.remove(number - 1);
		SkyToolsConfig.save();
		Notify.chat("Cancelled: " + r.text);
	}

	/** From a [Cancel] button: the numbers in an older list may be out of date, so the text has to match too. */
	public static void cancel(int number, String text) {
		List<String> texts = list().stream().map(r -> r.text).toList();
		int n = find(texts, number, text);
		if (n < 0) Notify.chat("That reminder is already gone.");
		else cancel(n);
	}

	/** The number of the reminder saying {@code text}: {@code number} if that's the one, or else the first match; -1 if none. */
	static int find(List<String> texts, int number, String text) {
		if (number >= 1 && number <= texts.size() && texts.get(number - 1).equals(text)) return number;
		int i = texts.indexOf(text);
		return i < 0 ? -1 : i + 1;
	}

	public static void clear() {
		int n = list().size();
		list().clear();
		SkyToolsConfig.save();
		Notify.chat(n == 0 ? "You had no reminders." : "Cancelled all " + n + " reminder" + (n == 1 ? "" : "s") + ".");
	}

	// ---- going off ----

	public static void tick(Minecraft mc) {
		if (++tick % 10 != 0 || mc.player == null) return;
		if (!SkyToolsConfig.get().misc.reminders) return;
		List<SkyToolsConfig.Reminder> all = list();
		if (all.isEmpty()) return;
		long now = System.currentTimeMillis();
		boolean changed = false;
		for (int i = 0; i < all.size(); i++) {
			SkyToolsConfig.Reminder r = all.get(i);
			if (r.atMs > now) continue;
			fire(r, now - r.atMs);
			changed = true;
			if (r.repeatMs > 0) {
				r.atMs = ReminderTime.nextRepeat(r.atMs, r.repeatMs, now);
			} else {
				all.remove(i--);
			}
		}
		if (changed) {
			sort();
			SkyToolsConfig.save();
		}
	}

	private static void fire(SkyToolsConfig.Reminder r, long lateMs) {
		MutableComponent msg = Component.literal("⏰ Reminder: ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal(r.text).withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false)));
		if (lateMs > 60_000L) msg.append(Component.literal(" (due " + ReminderTime.left(lateMs) + " ago)").withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY).withBold(false)));
		if (r.repeatMs <= 0) {
			String again = "/sbrat remind " + (SNOOZE_MS / 60_000L) + "m " + r.text;
			msg.append(Component.literal(" [Snooze 5m]").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withBold(false)
					.withClickEvent(new ClickEvent.RunCommand(again))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Remind me again in 5 minutes")))));
		}
		Notify.chat(msg);
		if (SkyToolsConfig.get().misc.reminderAlert) {
			Notify.title(Component.literal("⏰ Reminder").withStyle(ChatFormatting.GOLD),
					Component.literal(r.text).withStyle(ChatFormatting.WHITE), 60);
			Notify.sound(SoundEvents.NOTE_BLOCK_BELL, 1.0f);
		}
	}

	private static void sort() {
		list().sort((a, b) -> Long.compare(a.atMs, b.atMs));
	}

	private static String clock(long atMs) {
		ZonedDateTime at = Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault());
		String time = at.format(SkyToolsConfig.get().hud.clock24h ? H24 : H12);
		ZonedDateTime now = ZonedDateTime.now();
		if (at.toLocalDate().equals(now.toLocalDate())) return time;
		if (at.toLocalDate().equals(now.toLocalDate().plusDays(1))) return "tomorrow " + time;
		return at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.US)) + " " + time;
	}

	/** HUD box with your reminders counting down. Hidden when you have none. */
	public static final class Hud extends HudWidget {
		Hud() {
			super("reminders", "Reminders", 4, 315);
		}

		/** Bottom-left corner. */
		@Override
		public int[] defaultPosition(int screenW, int screenH, int width, int height) {
			return new int[]{defaultX, screenH - height - 2};
		}

		@Override
		public boolean enabled() {
			return SkyToolsConfig.get().hud.reminders && SkyToolsConfig.get().misc.reminders;
		}

		@Override
		public boolean visible() {
			return Minecraft.getInstance().player != null;
		}

		@Override
		public List<Component> lines() {
			List<SkyToolsConfig.Reminder> all = list();
			if (all.isEmpty()) return List.of();
			List<Component> out = new ArrayList<>();
			out.add(title("Reminders", ChatFormatting.GOLD));
			long now = System.currentTimeMillis();
			for (int i = 0; i < Math.min(5, all.size()); i++) {
				SkyToolsConfig.Reminder r = all.get(i);
				out.add(Component.literal(r.text.length() > 30 ? r.text.substring(0, 29) + "…" : r.text).withStyle(ChatFormatting.WHITE)
						.append(Component.literal("  " + ReminderTime.left(r.atMs - now)).withStyle(ChatFormatting.YELLOW)));
			}
			if (all.size() > 5) out.add(Component.literal("+" + (all.size() - 5) + " more").withStyle(ChatFormatting.DARK_GRAY));
			return out;
		}

		@Override
		public List<Component> exampleLines() {
			return List.of(title("Reminders", ChatFormatting.GOLD),
					Component.literal("Check the minions").withStyle(ChatFormatting.WHITE)
							.append(Component.literal("  12m 5s").withStyle(ChatFormatting.YELLOW)),
					Component.literal("Dark Auction").withStyle(ChatFormatting.WHITE)
							.append(Component.literal("  1h 4m").withStyle(ChatFormatting.YELLOW)));
		}
	}
}
