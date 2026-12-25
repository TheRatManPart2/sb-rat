package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Theme;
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

	private static final int BAR_W = 120, BAR_H = 11, PAD = 4, GAP = 2;

	/** Above the hotbar, clear of the hearts and the action bar. */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{(screenW - width) / 2, screenH - 74 - height};
	}

	@Override
	public int width(Font font, List<Component> lines) {
		return BAR_W + PAD * 2;
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return PAD * 2 + BAR_H * 2 + GAP + 11;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		boolean example = maxHealth <= 0;
		double hp = example ? 1500 : health, maxHp = example ? 2000 : maxHealth;
		double mp = example ? 600 : mana, maxMp = example ? 900 : maxMana;
		double def = example ? 450 : defense;

		if (HudManager.backgrounds()) Theme.hudBox(g, x, y, width(font, lines), height(font, lines));
		x += PAD;
		y += PAD;
		bar(g, font, x, y, hp, maxHp, 0xFFC9403F, 0xFF3B1716, Numbers.full(hp) + "/" + Numbers.full(maxHp) + " ❤");
		bar(g, font, x, y + BAR_H + GAP, mp, maxMp, 0xFF3F62C9, 0xFF16203B,
				Numbers.full(mp) + "/" + Numbers.full(maxMp) + " ✎" + (overflow > 0 ? " +" + Numbers.full(overflow) + "ʬ" : ""));
		if (def >= 0) g.text(font, "❈ " + Numbers.full(def) + " Defense", x, y + BAR_H * 2 + GAP + 3, 0xFF55FF55, true);
	}

	private static void bar(GuiGraphicsExtractor g, Font font, int x, int y, double value, double max, int color, int back, String label) {
		g.fill(x, y, x + BAR_W, y + BAR_H, back);
		int filled = max > 0 ? (int) (BAR_W * Math.max(0, Math.min(1, value / max))) : 0;
		g.fill(x, y, x + filled, y + BAR_H, color);
		g.text(font, label, x + (BAR_W - font.width(label)) / 2, y + 2, 0xFFFFFFFF, true);
	}
}
