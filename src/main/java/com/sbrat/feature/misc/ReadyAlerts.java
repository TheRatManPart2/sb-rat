package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.config.SkyToolsConfig.Composter;
import com.sbrat.config.SkyToolsConfig.ForgeItem;
import com.sbrat.core.Notify;
import com.sbrat.feature.farming.Garden;
import com.sbrat.feature.solver.ContainerSolver;
import com.sbrat.util.Profile;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * "It's ready" alerts: a Forge item is done, or the Garden composter is running low or has stopped. Both are read
 * from the tab list (or their menus) while you're there and remembered per profile, so the alert reaches you on any
 * island, and after a restart.
 */
public final class ReadyAlerts {
	private static int tick;

	private ReadyAlerts() {}

	private static SkyToolsConfig.Ready config() {
		return SkyToolsConfig.get().ready;
	}

	private static List<ForgeItem> forge(String profile) {
		return config().forgeItems.computeIfAbsent(profile, k -> new ArrayList<>());
	}

	private static Composter composter(String profile) {
		return config().composters.computeIfAbsent(profile, k -> new Composter());
	}

	public static void tick(Minecraft mc) {
		if (++tick % 10 != 0 || mc.player == null || !SkyblockState.inSkyblock()) return;
		long now = System.currentTimeMillis();
		String profile = Profile.name();
		boolean save = false;
		if (!profile.isEmpty()) {
			List<String> tab = SkyblockState.tabLines();
			if (config().forge) {
				List<ForgeSlots.Seen> seen = ForgeSlots.fromTab(tab);
				if (!seen.isEmpty()) save = ForgeSlots.update(forge(profile), seen, now);
			}
			if (config().composter && Garden.inGarden()) {
				ComposterTimer.Reading r = ComposterTimer.fromTab(tab);
				if (r != null) save |= readComposter(composter(profile), r, now);
			}
		}
		if (config().forge) {
			for (Map.Entry<String, List<ForgeItem>> e : config().forgeItems.entrySet()) {
				List<ForgeItem> done = ForgeSlots.takeDone(e.getValue(), now);
				if (done.isEmpty()) continue;
				save = true;
				forgeDone(done, onProfile(e.getKey(), profile));
			}
		}
		if (config().composter) {
			for (Map.Entry<String, Composter> e : config().composters.entrySet()) {
				ComposterTimer.Alert a = ComposterTimer.takeAlert(e.getValue(), now, config().composterMinutes * 60_000L);
				if (a == ComposterTimer.Alert.NONE) continue;
				save = true;
				composterAlert(a, e.getValue(), now, onProfile(e.getKey(), profile));
			}
		}
		if (save) SkyToolsConfig.save();
	}

	private static boolean readComposter(Composter c, ComposterTimer.Reading r, long now) {
		boolean changed = ComposterTimer.update(c, r, now);
		if (c.running && c.speed < 0 && !c.hinted) {
			c.hinted = true;
			changed = true;
			Notify.chat("Open Composter Upgrades (at your composter) once, so SB-Rat can work out when it runs out.");
		}
		return changed;
	}

	/** " on Banana" when that isn't the profile you're playing now. */
	private static String onProfile(String profile, String current) {
		return current.isEmpty() || profile.equals(current) ? "" : " on " + profile;
	}

	private static void forgeDone(List<ForgeItem> done, String where) {
		List<String> names = new ArrayList<>();
		for (ForgeItem f : done) names.add(f.item);
		String items = String.join(", ", names);
		alert("Forge ready" + where, items, items + (done.size() == 1 ? " is" : " are") + " done in the Forge" + where + ".", "forge");
	}

	private static void composterAlert(ComposterTimer.Alert a, Composter c, long now, String where) {
		String needs = "It needs " + c.shortOf + ".";
		if (a == ComposterTimer.Alert.EMPTY) {
			alert("Composter stopped" + where, "Out of " + c.shortOf, "Your composter" + where + " has stopped. " + needs, "garden");
			return;
		}
		String left = ReminderTime.left(c.emptyMs - now);
		alert("Composter low" + where, "Runs out in " + left, "Your composter" + where + " runs out in about " + left + ". " + needs, "garden");
	}

	private static void alert(String title, String subtitle, String chat, String warp) {
		Notify.chat(Component.literal(chat).withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" [Warp]").withStyle(s -> s.withColor(ChatFormatting.YELLOW)
						.withClickEvent(new ClickEvent.RunCommand("/warp " + warp))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("/warp " + warp))))));
		// Nothing over your screen in the middle of a run: the chat line is enough there.
		if (!config().title || SkyblockState.inDungeon()) return;
		Notify.title(Component.literal(title).withStyle(ChatFormatting.GOLD), Component.literal(subtitle).withStyle(ChatFormatting.WHITE), 50);
		Notify.ping();
	}

	/** /sbr ready: what's in the Forge and how long the composter lasts, for this profile. */
	public static void show() {
		String profile = Profile.name();
		long now = System.currentTimeMillis();
		List<ForgeItem> items = new ArrayList<>(config().forgeItems.getOrDefault(profile, List.of()));
		items.sort(Comparator.comparingLong(f -> f.doneMs));
		if (items.isEmpty()) {
			Notify.chat("Forge: nothing seen yet. Visit the Dwarven Mines with the Forge widget on in /tablist, or open The Forge.");
		} else {
			Notify.chat(Component.literal("Forge:").withStyle(ChatFormatting.YELLOW));
			for (ForgeItem f : items) {
				Notify.chat(row("  " + f.slot + ". " + f.item + " ", f.doneMs <= now ? "ready" : ReminderTime.left(f.doneMs - now), f.doneMs <= now));
			}
		}
		Composter c = config().composters.get(profile);
		if (c == null || !c.used) {
			Notify.chat("Composter: nothing seen yet. Visit your Garden with the Composter widget on in /tablist.");
		} else if (c.emptyMs <= 0) {
			Notify.chat("Composter: running. Open Composter Upgrades once to see for how long.");
		} else {
			boolean stopped = c.emptyMs <= now;
			Notify.chat(row("Composter: ", stopped ? "stopped, needs " + c.shortOf : "runs out in about " + ReminderTime.left(c.emptyMs - now), !stopped));
		}
	}

	private static MutableComponent row(String what, String state, boolean good) {
		return Component.literal(what).withStyle(ChatFormatting.WHITE)
				.append(Component.literal(state).withStyle(good ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
	}

	/** The Forge menu: exact times for every slot, also when the tab list widget is off. */
	public static final class ForgeMenu extends ContainerSolver {
		public ForgeMenu() { super("Forge timers", "^The Forge$"); }

		@Override public boolean enabled() { return config().forge; }

		@Override
		public void tick(Board board) {
			String profile = Profile.name();
			if (profile.isEmpty()) return;
			List<ForgeSlots.Seen> seen = new ArrayList<>();
			boolean loaded = false;
			for (int i = 0; i < board.size(); i++) {
				Cell c = board.get(i);
				if (c.isEmpty()) continue;
				loaded |= c.name().equals("Close");
				// The slots sit side by side, one column in from the edge.
				ForgeSlots.Seen s = ForgeSlots.fromMenu(i % 9, c.name(), c.lore());
				if (s != null && s.slot() >= 1 && s.slot() <= 7) seen.add(s);
			}
			List<ForgeItem> known = forge(profile);
			boolean changed = ForgeSlots.update(known, seen, System.currentTimeMillis());
			// You collected it: an item we called done that the loaded menu no longer shows.
			if (loaded) changed |= known.removeIf(f -> f.told && seen.stream().noneMatch(s -> s.slot() == f.slot));
			if (changed) SkyToolsConfig.save();
		}

		@Override public void draw(Board board, Overlay out) {}
	}

	/** Composter Upgrades: remembers your speed and cost reduction, which decide how long the composter lasts. */
	public static final class ComposterUpgrades extends ContainerSolver {
		public ComposterUpgrades() { super("Composter upgrades", "^Composter Upgrades$"); }

		@Override public boolean enabled() { return config().composter; }

		@Override
		public void tick(Board board) {
			String profile = Profile.name();
			if (profile.isEmpty()) return;
			int speed = -1, cost = -1;
			for (int i = 0; i < board.size(); i++) {
				speed = Math.max(speed, ComposterTimer.upgradeLevel(board.name(i), "Composter Speed"));
				cost = Math.max(cost, ComposterTimer.upgradeLevel(board.name(i), "Cost Reduction"));
			}
			if (speed < 0 || cost < 0) return;
			Composter c = composter(profile);
			if (c.speed == speed && c.costReduction == cost) return;
			c.speed = speed;
			c.costReduction = cost;
			SkyToolsConfig.save();
		}

		@Override public void draw(Board board, Overlay out) {}
	}
}
