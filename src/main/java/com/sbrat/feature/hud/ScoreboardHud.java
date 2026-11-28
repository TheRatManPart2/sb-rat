package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Theme;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SB-Rat's own sidebar: same lines as Hypixel's scoreboard, but movable and scalable, with money shown
 * as K / M / B / T, the "www.hypixel.net" footer dropped and repeated blank lines collapsed. Hides the
 * vanilla sidebar while it's showing (optional).
 */
public final class ScoreboardHud extends HudWidget {
	private static final Pattern MONEY_LINE = Pattern.compile(
			"^(?:Purse|Piggy|Bank|Bits|Motes|Copper|Gems|North Stars|Gold)\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern NUMBER = Pattern.compile("\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d{5,}(?:\\.\\d+)?");

	private static final ScoreboardHud INSTANCE = new ScoreboardHud();

	private List<Component> cachedFrom;
	private int cachedSettings;
	private List<Component> cached = List.of();

	private ScoreboardHud() {
		super("scoreboard", "Scoreboard", 0, 0);
	}

	public static void init() {
		HudManager.add(INSTANCE);
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, vanilla -> (g, delta) -> {
			if (replacingVanilla()) return;
			vanilla.extractRenderState(g, delta);
		});
	}

	/** True when our sidebar is drawn instead of Hypixel's. */
	public static boolean replacingVanilla() {
		SkyToolsConfig.Hud c = SkyToolsConfig.get().hud;
		return c.scoreboard && c.scoreboardHideVanilla && SkyblockState.inSkyblock()
				&& !SkyblockState.sidebarStyled().isEmpty();
	}

	@Override public boolean enabled() { return SkyToolsConfig.get().hud.scoreboard; }

	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{screenW - width - 2, Math.max(0, (screenH - height) / 2)};
	}

	@Override
	public List<Component> lines() {
		List<Component> styled = SkyblockState.sidebarStyled();
		if (styled.isEmpty()) return List.of();
		SkyToolsConfig.Hud c = SkyToolsConfig.get().hud;
		int settings = (c.scoreboardCompactNumbers ? 1 : 0) | (c.scoreboardHideFooter ? 2 : 0)
				| (c.scoreboardCollapseBlank ? 4 : 0);
		if (styled == cachedFrom && settings == cachedSettings) return cached;

		List<String> plain = SkyblockState.sidebar();
		List<Component> out = new ArrayList<>();
		List<Boolean> blank = new ArrayList<>();
		out.add(SkyblockState.sidebarTitle());
		blank.add(false);
		for (int i = 0; i < styled.size(); i++) {
			String p = i < plain.size() ? plain.get(i) : "";
			if (c.scoreboardHideFooter && p.toLowerCase(Locale.ROOT).contains("hypixel.net")) continue;
			boolean isBlank = p.isBlank();
			if (isBlank && c.scoreboardCollapseBlank && blank.get(blank.size() - 1)) continue;
			Component line = styled.get(i);
			if (c.scoreboardCompactNumbers && MONEY_LINE.matcher(p).find()) line = compactNumbers(line);
			out.add(line);
			blank.add(isBlank);
		}
		while (out.size() > 1 && blank.get(blank.size() - 1)) {
			out.remove(out.size() - 1);
			blank.remove(blank.size() - 1);
		}
		cachedFrom = styled;
		cachedSettings = settings;
		cached = List.copyOf(out);
		return cached;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(
				Component.literal("SKYBLOCK").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
				Component.literal("11/28/26 m14C").withStyle(ChatFormatting.GRAY),
				Component.empty(),
				Component.literal(" Late Autumn 21st").withStyle(ChatFormatting.WHITE),
				Component.literal(" 3:20pm ☀").withStyle(ChatFormatting.GRAY),
				Component.literal(" ⏣ ").withStyle(ChatFormatting.GRAY).append(Component.literal("Hub").withStyle(ChatFormatting.AQUA)),
				Component.empty(),
				Component.literal("Purse: ").withStyle(ChatFormatting.WHITE).append(Component.literal("12.35M").withStyle(ChatFormatting.GOLD)),
				Component.literal("Bits: ").withStyle(ChatFormatting.WHITE).append(Component.literal("45.2K").withStyle(ChatFormatting.AQUA)));
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return lines.size() * (font.lineHeight + 1) + 7;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines);
		int h = height(font, lines);
		if (HudManager.backgrounds()) {
			Theme.hudBox(g, x, y, w, h);
			g.fill(x + 1, y + font.lineHeight + 4, x + w - 1, y + font.lineHeight + 5, Theme.LINE);
		}
		Component title = lines.get(0);
		g.text(font, title, x + (w - font.width(title)) / 2, y + 3, 0xFFFFFFFF, true);
		int ty = y + font.lineHeight + 7;
		for (int i = 1; i < lines.size(); i++) {
			g.text(font, lines.get(i), x + 4, ty, 0xFFFFFFFF, true);
			ty += font.lineHeight + 1;
		}
	}

	/**
	 * Rewrites big numbers in a line ("Purse: 12,345,678 (+5)") as "12.35M" while keeping each piece's
	 * color. Hypixel splits lines into a team prefix and suffix, so the number can span pieces.
	 */
	public static Component compactNumbers(Component line) {
		List<Style> pieceStyles = new ArrayList<>();
		List<String> pieceText = new ArrayList<>();
		line.visit((style, text) -> {
			if (!text.isEmpty()) {
				pieceStyles.add(style);
				pieceText.add(text);
			}
			return Optional.empty();
		}, Style.EMPTY);

		StringBuilder full = new StringBuilder();
		List<Style> charStyle = new ArrayList<>();
		for (int i = 0; i < pieceText.size(); i++) {
			full.append(pieceText.get(i));
			for (int k = 0; k < pieceText.get(i).length(); k++) charStyle.add(pieceStyles.get(i));
		}
		String s = full.toString();
		Matcher m = NUMBER.matcher(s);
		MutableComponent out = Component.empty();
		int pos = 0;
		boolean changed = false;
		while (m.find()) {
			double v = Numbers.parse(m.group());
			if (Double.isNaN(v) || Math.abs(v) < 10_000) continue;
			appendRange(out, s, charStyle, pos, m.start());
			out.append(Component.literal(Numbers.coins(v)).setStyle(charStyle.get(m.start())));
			pos = m.end();
			changed = true;
		}
		if (!changed) return line;
		appendRange(out, s, charStyle, pos, s.length());
		return out;
	}

	private static void appendRange(MutableComponent out, String s, List<Style> styles, int from, int to) {
		int i = from;
		while (i < to) {
			Style st = styles.get(i);
			int j = i + 1;
			while (j < to && styles.get(j) == st) j++;
			out.append(Component.literal(s.substring(i, j)).setStyle(st));
			i = j;
		}
	}
}
