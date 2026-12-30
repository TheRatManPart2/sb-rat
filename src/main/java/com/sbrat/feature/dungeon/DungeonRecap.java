package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.feature.solver.DungeonChests;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/** HUD box once a dungeon run is over: time, score, secrets, deaths and what the reward chests make, until you leave. */
public final class DungeonRecap extends HudWidget {
	private static final RunRecap end = new RunRecap();
	private static ClientLevel lastLevel;
	/** The score estimate when the run ended: afterwards the tab list can change. */
	private static DungeonScore.Input stats;

	private DungeonRecap() {
		super("dungeon_recap", "Dungeon recap", 208, 160);
	}

	public static void init() {
		HudManager.add(new DungeonRecap());
		ChatBus.onChat((message, plain) -> {
			if (SkyblockState.inDungeon() && end.onLine(plain)) stats = DungeonScore.read();
		});
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			end.reset();
			stats = null;
		}
	}

	/** Whether the recap has taken over from the score box. */
	static boolean showing() {
		return end.over() && stats != null && SkyToolsConfig.get().dungeons.runRecap && !com.sbrat.core.HudPresets.hidden("dungeon_recap");
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().dungeons.runRecap;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inDungeon();
	}

	@Override
	public List<Component> lines() {
		if (!end.over() || stats == null) return List.of();
		RunSplits.Done total = DungeonTimers.total();
		long time = total != null ? total.time() : end.time() >= 0 ? end.time() : DungeonTimers.elapsed();
		return build(new Recap(stats.floor(), end.won() || total != null, time, total == null ? -1 : total.before(),
				end.score() >= 0 ? end.score() : DungeonScore.score(stats), end.rank(), stats.secretsPct(), Devices.deaths()),
				SkyToolsConfig.get().solvers.chestProfit, DungeonChests.runProfit());
	}

	@Override
	public List<Component> exampleLines() {
		return build(new Recap("F7", true, 321_000, 333_000, 304, "S+", 82, 1), true, new DungeonChests.RunProfit("Obsidian", 1_240_000, false));
	}

	/** {@code time} and {@code best} are -1 when unknown; {@code rank} is empty when the score is SB-Rat's estimate. */
	public record Recap(String floor, boolean won, long time, long best, int score, String rank, double secrets, int deaths) {}

	/** Public for the self-test. */
	public static List<Component> build(Recap r, boolean chestsOn, DungeonChests.RunProfit chests) {
		List<Component> out = new ArrayList<>();
		out.add(title((r.floor().isEmpty() ? "Run" : r.floor()) + (r.won() ? " done" : " over"), r.won() ? ChatFormatting.GOLD : ChatFormatting.RED));
		if (r.time() >= 0) {
			MutableComponent time = row("Time", RunSplits.time(r.time()), ChatFormatting.WHITE);
			if (r.won() && r.best() >= 0) {
				long by = r.time() - r.best();
				time.append("  ").append(Component.literal(RunSplits.difference(by)).withStyle(by < 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
			}
			out.add(time);
		}
		boolean guess = r.rank().isEmpty();
		out.add(row("Score", (guess ? "about " : "") + r.score() + " " + (guess ? DungeonScore.rank(r.score()) : r.rank()),
				r.score() >= 300 ? ChatFormatting.GOLD : r.score() >= 270 ? ChatFormatting.GREEN : r.score() >= 230 ? ChatFormatting.YELLOW : ChatFormatting.RED));
		out.add(row("Secrets", DungeonScore.pct(r.secrets()) + "%", ChatFormatting.WHITE));
		out.add(row("Deaths", String.valueOf(r.deaths()), r.deaths() == 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		if (chestsOn && r.won()) {
			if (chests == null) out.add(row("Chests", "look inside to see", ChatFormatting.DARK_GRAY));
			else out.add(row(chests.opened() ? "Chest profit" : "Best chest", (chests.profit() > 0 ? "+" : "") + Numbers.coins(chests.profit()),
					chests.profit() >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)
					.append(Component.literal("  " + chests.chest()).withStyle(ChatFormatting.DARK_GRAY)));
		}
		return out;
	}

	private static MutableComponent row(String label, String value, ChatFormatting color) {
		return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(color));
	}
}
