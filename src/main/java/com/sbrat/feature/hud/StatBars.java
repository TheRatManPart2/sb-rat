package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Icon;
import com.sbrat.core.Shapes;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads health, defense and mana from the action bar and draws them as bars.
 * Can also cut those parts out of the action bar.
 */
public final class StatBars extends HudWidget {
	private static final Pattern HEALTH = Pattern.compile("([\\d,]+)/([\\d,]+)❤");
	private static final Pattern DEFENSE = Pattern.compile("([\\d,]+)❈ Defense");
	private static final Pattern MANA = Pattern.compile("([\\d,]+)/([\\d,]+)✎");
	private static final Pattern OVERFLOW = Pattern.compile("([\\d,]+)ʬ");

	private static final String C = "(?:§[0-9a-fk-or])*";
	private static final Pattern STRIP = Pattern.compile(
			C + "[\\d,]+/[\\d,]+❤" + C + "|"
					+ C + "[\\d,]+" + C + "❈ Defense" + C + "|"
					+ C + "[\\d,]+/[\\d,]+✎(?: Mana)?" + C + "|"
					+ C + "[\\d,]+ʬ" + C);

	private static double health = -1, maxHealth = -1, defense = -1, mana = -1, maxMana = -1, overflow = 0;
	private static long lastSeen;

	public StatBars() {
		super("stat_bars", "Health / mana bars", 0, 0);
	}

	public static void init() {
		ChatBus.onActionBar((message, plain) -> {
			Matcher m;
			boolean any = false;
			if ((m = HEALTH.matcher(plain)).find()) {
				health = Numbers.parse(m.group(1));
				maxHealth = Numbers.parse(m.group(2));
				any = true;
			}
			if ((m = DEFENSE.matcher(plain)).find()) {
				defense = Numbers.parse(m.group(1));
				any = true;
			}
			if ((m = MANA.matcher(plain)).find()) {
				mana = Numbers.parse(m.group(1));
				maxMana = Numbers.parse(m.group(2));
				any = true;
			}
			overflow = (m = OVERFLOW.matcher(plain)).find() ? Numbers.parse(m.group(1)) : 0;
			if (any) lastSeen = System.currentTimeMillis();
		});
		ChatBus.modifyActionBar((message, plain) -> {
			SkyToolsConfig.Hud c = SkyToolsConfig.get().hud;
			if (!c.hideActionBarStats || !SkyblockState.inSkyblock()) return message;
			Component cut = Text.removeMatches(message, STRIP);
			return cut == message ? message : Text.collapseSpaces(cut);
		});
		HudManager.add(new StatBars());
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().hud.statBars;
	}

	@Override
	public List<Component> lines() {
		// Placeholder content; drawing is custom. Hide when we haven't seen stats recently.
		return System.currentTimeMillis() - lastSeen < 5000 && maxHealth > 0 ? List.of(Component.empty()) : List.of();
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(Component.empty());
	}

	/** Side by side: health, mana, and how much defense. */
	private static final int BAR_W = 78, BAR_H = 11, DEFENSE_W = 54, PAD = 4;

	/** Above the hotbar, clear of the hearts and the action bar. */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{(screenW - width) / 2, screenH - 74 - height};
	}

	@Override
	public int width(Font font, List<Component> lines) {
		return PAD + (BAR_W + PAD) * 2 + DEFENSE_W;
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return BAR_H + PAD * 2;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		boolean example = maxHealth <= 0;
		double hp = example ? 1500 : health, maxHp = example ? 2000 : maxHealth;
		double mp = example ? 600 : mana, maxMp = example ? 900 : maxMana;
		double def = example ? 450 : defense;

		if (HudManager.backgrounds()) Theme.hudBox(g, x, y, width(font, lines), height(font, lines));
		bar(g, x + PAD, y + PAD, hp, maxHp, 0xFFE35D6A, 0xFF4A2433, Numbers.full(hp) + " / " + Numbers.full(maxHp));
		bar(g, x + PAD * 2 + BAR_W, y + PAD, mp, maxMp, 0xFF4F86F0, 0xFF22305C,
				Numbers.full(mp) + (overflow > 0 ? "+" + Numbers.full(overflow) : "") + " / " + Numbers.full(maxMp));
		if (def >= 0) {
			int dx = x + (PAD + BAR_W) * 2 + PAD;
			Icon.SHIELD.draw(g, dx, y + PAD, BAR_H, Theme.GOOD, Theme.mix(Theme.GOOD, 0xFF000000, 0.6f));
			Ui.left(g, Ui.BOLD, Numbers.full(def), dx + 14, y + PAD, BAR_H, Theme.TEXT);
		}
	}

	private static void bar(GuiGraphicsExtractor g, int x, int y, double value, double max, int color, int back, String label) {
		Shapes.bar(g, x, y, BAR_W, BAR_H, max > 0 ? value / max : 0, back, color);
		Ui.middle(g, Ui.SMALL, label, x, y, BAR_W, BAR_H, 0xFFFFFFFF);
	}
}
