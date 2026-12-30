package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.RichText;
import com.sbrat.core.Theme;
import com.sbrat.mixin.TabOverlayAccessor;
import com.sbrat.util.ClientTicks;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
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

	/** A row, ready to draw. */
	private record Row(RichText.Line text, boolean header) {}

	/** The whole panel, ready to draw: its columns, how wide each one is, and its size. */
	private record Panel(List<List<Row>> columns, int[] widths, int width, int height) {}

	private static final int PAD = 6, GAP = 13;
	private static Panel panel;
	private static int madeAt = -1;
	private static double madeFor;
	private static int madeIn;
	private static List<Component> madeOf = List.of();

	/** The panel for what the tab list says right now; null when it's empty. The last one, if nothing changed. */
	private static Panel make(PlayerTabOverlay overlay, int line, boolean sameSize) {
		List<PlayerInfo> infos = ((TabOverlayAccessor) overlay).sbrat$playerInfos();
		List<Component> names = new ArrayList<>(infos.size());
		for (PlayerInfo info : infos) names.add(overlay.getNameForDisplay(info));
		if (sameSize && names.equals(madeOf)) return panel;
		madeOf = names;
		List<List<Component>> cols = columns(names, c -> Text.strip(c).isBlank());
		if (cols.isEmpty()) return null;
		List<List<Row>> rows = new ArrayList<>();
		int[] widths = new int[cols.size()];
		int total = PAD * 2 - GAP, longest = 0;
		for (int i = 0; i < widths.length; i++) {
			List<Row> col = new ArrayList<>();
			for (Component c : cols.get(i)) {
				RichText.Line text = RichText.line(c);
				widths[i] = Math.max(widths[i], text.width());
				col.add(new Row(text, isHeader(c)));
			}
			rows.add(col);
			total += widths[i] + GAP;
			longest = Math.max(longest, col.size());
		}
		return new Panel(rows, widths, total, PAD * 2 + longest * line - 1);
	}

	/** Draws the compact list; false means "draw the normal one" (turned off, or not on SkyBlock). */
	public static boolean draw(PlayerTabOverlay overlay, GuiGraphicsExtractor g, int screenWidth) {
		if (!SkyToolsConfig.get().hud.compactTab || !SkyblockState.inSkyblock()) return false;
		Minecraft mc = Minecraft.getInstance();
		int line = mc.font.lineHeight + 1;
		double guiScale = mc.getWindow().getGuiScale();
		// four times a second is plenty for a list, no need to read and measure it all again every frame
		int font = RichText.fontVersion();
		if (madeAt < 0 || ClientTicks.now() - madeAt >= 5 || madeFor != guiScale || madeIn != font) {
			panel = make(overlay, line, madeFor == guiScale && madeIn == font);
			madeAt = ClientTicks.now();
			madeFor = guiScale;
			madeIn = font;
		}
		Panel p = panel;
		if (p == null) return false;

		float scale = Math.min(1f, (screenWidth - 10f) / p.width);
		g.pose().pushMatrix();
		g.pose().translate((screenWidth - p.width * scale) / 2f, 8);
		g.pose().scale(scale, scale);
		Theme.hudBox(g, 0, 0, p.width, p.height);
		int x = PAD;
		for (int i = 0; i < p.widths.length; i++) {
			if (i > 0) g.fill(x - GAP / 2, PAD, x - GAP / 2 + 1, p.height - PAD, 0x28FFFFFF);
			int y = PAD;
			for (Row row : p.columns.get(i)) {
				// Hypixel's section headers ("Players (24)", "Info", "Skills: ...") are bold; give them a lighter band
				if (row.header) g.fill(x - 3, y - 1, x + p.widths[i] + 3, y + line - 1, 0x1CFFFFFF);
				row.text.drawKept(g, x, y, 0xFFFFFFFF, false);
				y += line;
			}
			x += p.widths[i] + GAP;
		}
		g.pose().popMatrix();
		return true;
	}
}
