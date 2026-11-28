package com.skytools.feature.hud;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.ChatBus;
import com.skytools.core.HudManager;
import com.skytools.core.HudWidget;
import com.skytools.util.Numbers;
import com.skytools.util.SkyblockState;
import com.skytools.util.Text;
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

	@Override
	public int width(Font font, List<Component> lines) {
		return 124;
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return 34;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		boolean example = maxHealth <= 0;
		double hp = example ? 1500 : health, maxHp = example ? 2000 : maxHealth;
		double mp = example ? 600 : mana, maxMp = example ? 900 : maxMana;
		double def = example ? 450 : defense;

		if (HudManager.backgrounds()) g.fill(x, y, x + 124, y + 34, 0x80000000);
		bar(g, font, x + 2, y + 2, 120, hp, maxHp, 0xFFFF5555, 0xFF551111,
				Numbers.full(hp) + "/" + Numbers.full(maxHp) + " ❤");
		bar(g, font, x + 2, y + 13, 120, mp, maxMp, 0xFF5555FF, 0xFF111155,
				Numbers.full(mp) + "/" + Numbers.full(maxMp) + " ✎" + (overflow > 0 ? " +" + Numbers.full(overflow) + "ʬ" : ""));
		if (def >= 0) g.text(font, "❈ " + Numbers.full(def) + " Defense", x + 3, y + 24, 0xFF55FF55, true);
	}

	private static void bar(GuiGraphicsExtractor g, Font font, int x, int y, int w, double value, double max,
							int color, int back, String label) {
		g.fill(x, y, x + w, y + 9, back);
		double frac = max > 0 ? Math.min(1, Math.max(0, value / max)) : 0;
		g.fill(x, y, x + (int) (w * frac), y + 9, color);
		g.text(font, label, x + w / 2 - font.width(label) / 2, y + 1, 0xFFFFFFFF, true);
	}
}
