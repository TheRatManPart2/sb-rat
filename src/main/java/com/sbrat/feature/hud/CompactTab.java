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
		Theme.panel(g, 0, 0, total, height, Theme.withAlpha(Theme.BG, 0xE6));
		Theme.outline(g, 0, 0, total, height, 0x26FFFFFF);
		int x = pad;
		for (int i = 0; i < cols.size(); i++) {
			if (i > 0) g.fill(x - gap / 2, pad, x - gap / 2 + 1, height - pad, 0x14FFFFFF);
			int y = pad;
			for (Component c : cols.get(i)) {
				g.text(font, c, x, y, 0xFFFFFFFF, false);
				y += line;
			}
			x += widths[i] + gap;
		}
		g.pose().popMatrix();
		return true;
	}
}
