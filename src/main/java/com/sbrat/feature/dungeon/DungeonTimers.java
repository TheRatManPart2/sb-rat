package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** HUD box with the time of each part of a dungeon run next to your best on that floor, and a summary in chat at the end. */
public final class DungeonTimers extends HudWidget {
	private static final RunSplits run = new RunSplits();
	private static ClientLevel lastLevel;

	private DungeonTimers() {
		super("dungeon_timers", "Dungeon timers", 208, 30);
	}

	public static void init() {
		HudManager.add(new DungeonTimers());
		ChatBus.onChat((message, plain) -> onChat(plain.trim(), System.currentTimeMillis()));
	}

	/** The whole run's time once it's won, else null. */
	static RunSplits.Done total() {
		return run.total();
	}

	/** How long the run has been going (or took), or -1 if its start was missed. */
	static long elapsed() {
		return run.started() ? run.elapsed(System.currentTimeMillis()) : -1;
	}

	private static Map<String, Long> bests(String floor) {
		Map<String, Long> best = SkyToolsConfig.get().dungeons.bestTimes.get(floor);
		return best == null ? Map.of() : best;
	}

	private static void onChat(String line, long now) {
		if (!SkyblockState.inDungeon()) return;
		String floor = run.floor().isEmpty() ? SkyblockState.dungeonFloor() : run.floor();
		Map<String, Long> best = floor.isEmpty() ? new HashMap<>()
				: SkyToolsConfig.get().dungeons.bestTimes.computeIfAbsent(floor, f -> new HashMap<>());
		if (!run.onLine(line, floor, best, now)) return;
		if (run.done().getLast().isBest() || run.total() != null && run.total().isBest()) SkyToolsConfig.save();
		if (run.total() != null && SkyToolsConfig.get().dungeons.runSummary) Notify.chat(summary(run));
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			run.reset();
		}
	}

	/** "F7 in 5:21, 12.0s faster than your best. New best: Storm 34.2s, Necron 28.0s". Public for the self-test. */
	public static Component summary(RunSplits run) {
		RunSplits.Done total = run.total();
		MutableComponent out = Component.literal(run.floor() + " in ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(RunSplits.time(total.time())).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
		if (total.before() < 0) return out.append(", your first time on record.");
		long d = total.time() - total.before();
		out.append(", ").append(Component.literal(RunSplits.time(Math.abs(d)) + (d < 0 ? " faster" : " slower"))
				.withStyle(d < 0 ? ChatFormatting.GREEN : ChatFormatting.RED)).append(" than your best.");
		List<String> better = new ArrayList<>();
		for (RunSplits.Done p : run.done()) if (p.isBest() && p.before() >= 0) better.add(p.name() + " " + RunSplits.time(p.time()));
		if (!better.isEmpty()) out.append(" New best: ").append(Component.literal(String.join(", ", better)).withStyle(ChatFormatting.GREEN));
		return out;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().dungeons.runTimers;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inDungeon();
	}

	@Override
	public List<Component> lines() {
		if (!run.started()) return List.of();
		return build(run, run.floor().isEmpty() ? Map.of() : bests(run.floor()), System.currentTimeMillis());
	}

	@Override
	public List<Component> exampleLines() {
		RunSplits example = new RunSplits();
		Map<String, Long> best = new HashMap<>(Map.of("Blood open", 51_300L, "Blood clear", 64_800L, "Boss entry", 30_500L, "Guardians", 21_900L,
				RunSplits.TOTAL, 214_000L));
		example.onLine(RunSplits.START, "F3", best, 0);
		example.onLine("The BLOOD DOOR has been opened!", "F3", best, 48_200);
		example.onLine("[BOSS] The Watcher: You have proven yourself. You may pass.", "F3", best, 118_700);
		example.onLine("[BOSS] The Professor: I was burdened with terrible news recently...", "F3", best, 142_100);
		return build(example, best, 154_000);
	}

	/** Public for the self-test. */
	public static List<Component> build(RunSplits run, Map<String, Long> best, long now) {
		List<Component> out = new ArrayList<>();
		RunSplits.Done total = run.total();
		out.add(title(run.floor().isEmpty() ? "Run" : run.floor() + " run", ChatFormatting.GOLD).append(Component.literal("  " + RunSplits.clock(run.elapsed(now)))
				.withStyle(total != null && total.isBest() ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
		for (RunSplits.Done d : run.done()) out.add(row(d.name(), d.time() < 0 ? "?" : RunSplits.time(d.time()), ChatFormatting.WHITE, difference(d)));
		String current = run.current();
		if (!current.isEmpty()) {
			long time = run.currentTime(now), b = best.getOrDefault(current, -1L);
			out.add(row(current, RunSplits.clock(time), b >= 0 && time > b ? ChatFormatting.RED : ChatFormatting.YELLOW,
					b < 0 ? null : Component.literal("best " + RunSplits.time(b)).withStyle(ChatFormatting.DARK_GRAY)));
		}
		// Once you've won, the best that counts is the one you came in with
		long whole = total != null ? total.before() : best.getOrDefault(RunSplits.TOTAL, -1L);
		if (whole >= 0) out.add(row("Best run", RunSplits.time(whole), ChatFormatting.WHITE, total == null ? null : difference(total)));
		return out;
	}

	private static Component difference(RunSplits.Done d) {
		if (d.time() < 0 || d.before() < 0) return null;
		long by = d.time() - d.before();
		return Component.literal(RunSplits.difference(by)).withStyle(by < 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	private static Component row(String label, String value, ChatFormatting color, Component note) {
		MutableComponent out = Component.literal(label + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(color));
		return note == null ? out : out.append("  ").append(note);
	}
}
