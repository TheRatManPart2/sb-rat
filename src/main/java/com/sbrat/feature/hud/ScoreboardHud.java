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

	/**
	 * Right edge, with a fixed top a little above the middle. (Vanilla centres the sidebar vertically, so it
	 * jumps up and down whenever a line appears or disappears; a fixed top keeps it still.)
	 */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{screenW - width - 2, Math.max(2, screenH / 2 - 75)};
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
			if (c.scoreboardHideFooter && (isFooter(p) || isFooter(styled.get(i).getString()))) continue;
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

	/**
	 * True for Hypixel's "www.hypixel.net" footer however it's written: colour codes, an animated highlight
	 * split over several pieces, small-caps or full-width letters, odd dots or spacing. Public for the self-test.
	 */
	/** The sidebar's lines without the www.hypixel.net footer (when that's turned on, on SkyBlock). */
	public static java.util.Collection<net.minecraft.world.scores.PlayerScoreEntry> withoutFooter(
			net.minecraft.world.scores.Scoreboard scoreboard, java.util.Collection<net.minecraft.world.scores.PlayerScoreEntry> entries) {
		if (!SkyToolsConfig.get().hud.scoreboardHideFooter || !SkyblockState.inSkyblock()) return entries;
		java.util.List<net.minecraft.world.scores.PlayerScoreEntry> out = new ArrayList<>(entries.size());
		for (var e : entries) {
			Component text = e.display() != null ? e.display()
					: net.minecraft.world.scores.PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(e.owner()), Component.literal(e.owner()));
			if (!isFooter(text.getString())) out.add(e);
		}
		return out;
	}

	public static boolean isFooter(String line) {
		if (line == null || line.isEmpty()) return false;
		String s = java.text.Normalizer.normalize(com.sbrat.util.Text.strip(line), java.text.Normalizer.Form.NFKC)
				.toLowerCase(Locale.ROOT);
		StringBuilder letters = new StringBuilder(s.length());
		s.codePoints().forEach(cp -> {
			int mapped = smallCap(cp);
			if ((mapped >= 'a' && mapped <= 'z') || (mapped >= '0' && mapped <= '9')) letters.append((char) mapped);
		});
		String t = letters.toString();
		return t.contains("hypixelnet") || t.equals("hypixel") || t.endsWith("hypixelnet");
	}

	/** Small-capital letters (ᴡ ʜ ʏ ᴘ ɪ ᴇ ʟ ɴ ᴛ ...) to their plain lowercase letter. */
	private static int smallCap(int cp) {
		return switch (cp) {
			case 'ᴀ' -> 'a'; case 'ʙ' -> 'b'; case 'ᴄ' -> 'c'; case 'ᴅ' -> 'd'; case 'ᴇ' -> 'e'; case 'ꜰ' -> 'f';
			case 'ɢ' -> 'g'; case 'ʜ' -> 'h'; case 'ɪ' -> 'i'; case 'ᴊ' -> 'j'; case 'ᴋ' -> 'k'; case 'ʟ' -> 'l';
			case 'ᴍ' -> 'm'; case 'ɴ' -> 'n'; case 'ᴏ' -> 'o'; case 'ᴘ' -> 'p'; case 'ʀ' -> 'r'; case 'ꜱ' -> 's';
			case 'ᴛ' -> 't'; case 'ᴜ' -> 'u'; case 'ᴠ' -> 'v'; case 'ᴡ' -> 'w'; case 'ʏ' -> 'y'; case 'ᴢ' -> 'z';
			default -> cp;
		};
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
			// a title band that glows from the middle out, with a centred accent line under it
			int band = font.lineHeight + 4;
			int half = (w - 2) / 2;
			Theme.hgrad(g, x + 1, y + 1, half, band - 1, Theme.withAlpha(Theme.ACCENT, 0x00), Theme.withAlpha(Theme.ACCENT, 0x2A));
			Theme.hgrad(g, x + 1 + half, y + 1, w - 2 - half, band - 1, Theme.withAlpha(Theme.ACCENT, 0x2A), Theme.withAlpha(Theme.TEAL, 0x00));
			Theme.hgrad(g, x + 3, y + band, half - 2, 1, Theme.withAlpha(Theme.ACCENT, 0x00), Theme.withAlpha(Theme.ACCENT, 0xAA));
			Theme.hgrad(g, x + 1 + half, y + band, w - 4 - half, 1, Theme.withAlpha(Theme.ACCENT, 0xAA), Theme.withAlpha(Theme.TEAL, 0x00));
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
	 * color. Hypixel splits lines into a team prefix and suffix with an invisible "§7§r" name in between,
	 * so the number can span pieces and contain legacy § codes. Reading the line character by character
	 * through Minecraft's own formatter resolves those codes into real styles first, so the number is
	 * whole again and keeps its color.
	 */
	public static Component compactNumbers(Component line) {
		StringBuilder full = new StringBuilder();
		List<Style> charStyle = new ArrayList<>();
		line.getVisualOrderText().accept((index, style, codepoint) -> {
			int before = full.length();
			full.appendCodePoint(codepoint);
			for (int k = before; k < full.length(); k++) charStyle.add(style);
			return true;
		});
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
			while (j < to && styles.get(j).equals(st)) j++;
			out.append(Component.literal(s.substring(i, j)).setStyle(st));
			i = j;
		}
	}
}
