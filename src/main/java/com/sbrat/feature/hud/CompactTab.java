package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.TabOverlayAccessor;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact tab list for SkyBlock: Hypixel's columns without the blank rows, empty columns, skin heads, ping bars
 * and the advert header and footer, in one tidy panel.
 */
public final class CompactTab {
	/** Hypixel fills its tab list in columns of 20. */
	public static final int COLUMN = 20;

	private CompactTab() {}

	/** Hypixel's columns with blank rows and empty columns dropped. Public for the self-test. */
	public static <T> List<List<T>> columns(List<T> entries, java.util.function.Predicate<T> blank) {
		List<List<T>> out = new ArrayList<>();
		for (int start = 0; start < entries.size(); start += COLUMN) {
			List<T> col = new ArrayList<>();
			for (T e : entries.subList(start, Math.min(entries.size(), start + COLUMN))) if (!blank.test(e)) col.add(e);
			if (!col.isEmpty()) out.add(col);
		}
		return out;
	}

	/** True for a bold line, which is how Hypixel marks the top of each tab-list section. */
	private static boolean isHeader(Component c) {
		// read through Minecraft's formatter so legacy § codes count as styles too
		boolean[] bold = {false};
		c.getVisualOrderText().accept((index, style, codepoint) -> {
			if (!Character.isWhitespace(codepoint) && style.isBold()) {
				bold[0] = true;
				return false;
			}
			return true;
		});
		return bold[0];
	}

		/** Draws the compact list; false means "draw the normal one" (turned off, or not on SkyBlock). */
	public static boolean draw(PlayerTabOverlay overlay, GuiGraphicsExtractor g, int screenWidth) {
		if (!SkyToolsConfig.get().hud.compactTab || !SkyblockState.inSkyblock()) return false;
		List<PlayerInfo> infos = ((TabOverlayAccessor) overlay).sbrat$playerInfos();
		List<Component> names = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) names.add(overlay.getNameForDisplay(info));
		List<List<Component>> cols = columns(names, c -> Text.strip(c).isBlank());
		if (cols.isEmpty()) return false;

		Font font = Minecraft.getInstance().font;
		int pad = 5, gap = 12, line = font.lineHeight + 1;
		int[] widths = new int[cols.size()];
		int total = pad * 2 - gap, rows = 0;
		for (int i = 0; i < cols.size(); i++) {
			for (Component c : cols.get(i)) widths[i] = Math.max(widths[i], font.width(c));
			total += widths[i] + gap;
			rows = Math.max(rows, cols.get(i).size());
		}
		int height = pad * 2 + rows * line - 1;
		float scale = Math.min(1f, (screenWidth - 10f) / total);
		g.pose().pushMatrix();
		g.pose().translate((screenWidth - total * scale) / 2f, 8);
		g.pose().scale(scale, scale);
		// shadow, a body that fades from the accent's tint into the second color's, hairline border, accent top edge
		Theme.panel(g, -2, -1, total + 4, height + 4, 0x18000000);
		Theme.panel(g, -1, 0, total + 2, height + 2, 0x30000000);
		Theme.panel(g, 0, 0, total, height, Theme.withAlpha(Theme.BG_BOTTOM, 0xE6));
		Theme.vgrad(g, 1, 1, total - 2, height - 2, Theme.withAlpha(Theme.BG_TOP, 0xE6), Theme.withAlpha(Theme.BG_BOTTOM, 0xE6));
		Theme.outline(g, 0, 0, total, height, 0x26FFFFFF);
		Theme.hgrad(g, 1, 0, total - 2, 1, Theme.ACCENT, Theme.TEAL);
		int x = pad;
		for (int i = 0; i < cols.size(); i++) {
			if (i > 0) Theme.vgrad(g, x - gap / 2, pad, 1, height - pad * 2, Theme.withAlpha(Theme.ACCENT, 0x40), 0x08FFFFFF);
			int y = pad;
			List<Component> col = cols.get(i);
			for (int r = 0; r < col.size(); r++) {
				// Hypixel's section headers ("Players (24)", "Info", "Skills: ...") are bold; give them a tinted band
				if (isHeader(col.get(r))) {
					Theme.hgrad(g, x - 3, y - 1, widths[i] + 6, line, Theme.withAlpha(Theme.ACCENT, 0x30), Theme.withAlpha(Theme.TEAL, 0x00));
				} else if (r % 2 == 1) {
					g.fill(x - 3, y - 1, x + widths[i] + 3, y + line - 1, 0x08FFFFFF); // faint zebra rows
				}
				g.text(font, col.get(r), x, y, 0xFFFFFFFF, false);
				y += line;
			}
			x += widths[i] + gap;
		}
		g.pose().popMatrix();
		return true;
	}
}
