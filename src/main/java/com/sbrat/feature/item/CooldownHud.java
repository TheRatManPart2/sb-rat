package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** HUD list of running ability cooldowns (item abilities and pickaxe abilities), with a "ready" alert. */
public final class CooldownHud extends HudWidget {
	private static final Set<String> alerted = new HashSet<>();
	private static List<AbilityCooldowns.Entry> shown = List.of();

	private CooldownHud() {
		super("cooldowns", "Cooldowns", 4, 250);
	}

	public static void init() {
		HudManager.add(new CooldownHud());
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null) return;
		long now = System.currentTimeMillis();
		for (AbilityCooldowns.Entry e : AbilityCooldowns.all()) {
			String key = e.key() + "@" + e.readyAt();
			if (e.readyAt() <= now && alerted.add(key) && e.readyAt() - e.startedAt() >= 5000
					&& SkyToolsConfig.get().hud.cooldownReadyAlert && SkyToolsConfig.get().hud.cooldowns) {
				Notify.title(Component.empty(), Component.literal(e.name() + " ready!").withStyle(ChatFormatting.GREEN), 25);
				Notify.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.4f);
			}
		}
		if (alerted.size() > 64) alerted.clear();
	}

	@Override public boolean enabled() { return SkyToolsConfig.get().hud.cooldowns && SkyToolsConfig.get().items.abilityCooldowns; }

	/** Bottom-right, clear of the hotbar and below the scoreboard. */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{screenW - width - 2, screenH - height - 36};
	}

	@Override
	public List<Component> lines() {
		shown = AbilityCooldowns.all();
		if (shown.isEmpty()) return List.of();
		return build(shown);
	}

	@Override
	public List<Component> exampleLines() {
		long now = System.currentTimeMillis();
		shown = List.of(new AbilityCooldowns.Entry("pickaxe", "Mining Speed Boost", now - 40_000, now + 80_000),
				new AbilityCooldowns.Entry("x", "Wither Impact", now - 100, now + 50));
		return build(shown);
	}

	private static List<Component> build(List<AbilityCooldowns.Entry> list) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal("Cooldowns").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
		for (AbilityCooldowns.Entry e : list) {
			double s = e.secondsLeft();
			Component time = s <= 0
					? Component.literal("READY").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
					: Component.literal(s >= 60 ? String.format(Locale.ROOT, "%dm %02ds", (int) s / 60, (int) s % 60)
							: String.format(Locale.ROOT, "%.1fs", s)).withStyle(s < 5 ? ChatFormatting.YELLOW : ChatFormatting.RED);
			out.add(Component.literal(e.name() + "  ").withStyle(ChatFormatting.WHITE).append(time));
		}
		return out;
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return lines.size() * (font.lineHeight + 3) + 3;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines);
		int h = height(font, lines);
		if (HudManager.backgrounds()) Theme.hudBox(g, x, y, w, h);
		int ty = y + 3;
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + 4, ty, 0xFFFFFFFF, true);
			if (i > 0 && i - 1 < shown.size()) {
				double f = shown.get(i - 1).fractionDone();
				int barW = w - 8;
				int by = ty + font.lineHeight;
				g.fill(x + 4, by, x + 4 + barW, by + 1, 0x40FFFFFF);
				g.fill(x + 4, by, x + 4 + (int) Math.round(barW * f), by + 1, f >= 1 ? Theme.GOOD : Theme.TEAL);
			}
			ty += font.lineHeight + 3;
		}
	}
}
