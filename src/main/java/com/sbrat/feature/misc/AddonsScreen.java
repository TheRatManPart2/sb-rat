package com.sbrat.feature.misc;

import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Tools › Addons: every mod in your mods folder with an On / Off switch. See {@link Addons}. */
public final class AddonsScreen extends Screen {
	private static final int ROW_H = 32, PAD = 12;
	private static final String BLURB = "Extra mods made for SB-Rat. Turned-off addons stay in your mods folder "
			+ "(renamed to .disabled) and come back when you turn them on. Changes apply when you restart Minecraft.";
	/** How to make an addon. */
	public static final String GUIDE_URL = com.sbrat.config.ui.SettingsRegistry.REPO_URL + "/blob/main/ADDONS.md";

	private final Screen parent;
	private List<Addons.Mod> mods;
	private int offset;
	private String error;

	public AddonsScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Addons"));
		this.parent = parent;
	}

	private int panelW() { return Math.min(width - 16 - PAD * 2, 400); }
	private int panelX() { return (width - panelW()) / 2; }
	private int windowH() { return Math.min(height - 16, 280); }
	private int windowY() { return (height - windowH()) / 2; }
	private int buttonsY() { return windowY() + windowH() - PAD - 18; }
	private List<String> about() { return Ui.wrap(font, BLURB, panelW(), 3); }
	private int listTop() { return windowY() + 32 + about().size() * 11 + 6; }
	private int visibleRows() { return Math.max(1, (buttonsY() - 18 - listTop()) / ROW_H); }

	@Override
	protected void init() {
		if (mods == null) mods = Addons.scan();
		int x = panelX();
		int w = panelW();
		offset = Math.max(0, Math.min(offset, Math.max(0, mods.size() - visibleRows())));
		int end = Math.min(mods.size(), offset + visibleRows());
		for (int i = offset; i < end; i++) {
			Addons.Mod m = mods.get(i);
			int y = listTop() + (i - offset) * ROW_H + 5;
			Button b = Ui.button(Component.literal(m.on() ? "On" : "Off"), x + w - 50, y, 44, 18, m.on() ? Ui.Kind.PRIMARY : Ui.Kind.NEUTRAL, btn -> {
				error = Addons.toggle(m);
				mods = Addons.scan();
				rebuild();
			});
			b.active = !m.locked();
			addRenderableWidget(b);
		}
		int by = buttonsY();
		addRenderableWidget(Ui.button(Component.literal("Open mods folder"), x, by, 110, 18, Ui.Kind.NEUTRAL, b ->
				com.sbrat.compat.Compat.openUri(Addons.modsDir().toUri())));
		addRenderableWidget(Ui.button(Component.literal("Make an addon"), x + 114, by, 96, 18, Ui.Kind.NEUTRAL, b ->
				net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(GUIDE_URL))));
		addRenderableWidget(Ui.button(Component.literal("Done"), x + w - 76, by, 76, 18, Ui.Kind.PRIMARY, b -> onClose()));
	}

	private void rebuild() {
		init(width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int x = panelX();
		int w = panelW();
		Theme.window(g, x - PAD, windowY(), w + PAD * 2, windowH());
		Ui.header(g, "Addons", x, windowY(), w);
		int y = windowY() + 32;
		for (String line : about()) {
			g.text(font, line, x, y, Theme.MUTED, false);
			y += 11;
		}

		if (mods.isEmpty()) {
			Ui.empty(g, com.sbrat.core.Icon.PUZZLE, "No SB-Rat addons installed yet", "Drop one in your mods folder and it shows up here.",
					x, listTop(), w, buttonsY() - 8 - listTop());
		}
		int end = Math.min(mods.size(), offset + visibleRows());
		int textW = w - 68;
		for (int i = offset; i < end; i++) {
			Addons.Mod m = mods.get(i);
			int ry = listTop() + (i - offset) * ROW_H;
			Theme.soft(g, x, ry, w, ROW_H - 4, mx >= x && mx < x + w && my >= ry && my < ry + ROW_H - 4 ? Theme.TILE_HOVER : m.on() ? Theme.TILE : Theme.TILE_OFF);
			String title = m.name() + (m.version().isEmpty() ? "" : "  " + m.version());
			g.text(Ui.BOLD, Ui.fit(Ui.BOLD, title, textW), x + 8, ry + 5, m.on() ? Theme.TEXT : Theme.MUTED, false);
			String sub;
			int color = Theme.FAINT;
			if (m.self()) {
				sub = "This is SB-Rat.";
			} else if (m.locked()) {
				sub = "Needed by " + String.join(", ", m.neededBy());
			} else if (m.on() && !m.needs().isEmpty()) {
				sub = "Needs " + String.join(", ", m.needs()) + " to start";
				color = Theme.WARN;
			} else if (m.restartPending()) {
				sub = m.on() ? "Turns on when you restart" : "Turns off when you restart";
				color = Theme.WARN;
			} else {
				sub = m.description().isBlank() ? m.file().getFileName().toString() : m.description().replace('\n', ' ');
			}
			g.text(Ui.SMALL, Ui.fit(Ui.SMALL, sub, textW), x + 8, ry + 16, color, false);
		}

		int sy = buttonsY() - 14;
		if (error != null) {
			g.text(font, ellipsize(error, w), x, sy, Theme.BAD, false);
		} else if (mods.stream().anyMatch(Addons.Mod::restartPending)) {
			g.text(font, "Restart Minecraft to apply your changes.", x, sy, Theme.WARN, false);
		}
		if (mods.size() > visibleRows()) {
			String more = (offset + 1) + "–" + end + " of " + mods.size();
			Ui.left(g, font, more, x + 218, buttonsY(), 18, Theme.FAINT);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	private String ellipsize(String text, int maxW) {
		if (font.width(text) <= maxW) return text;
		return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		int before = offset;
		offset = Math.max(0, Math.min(Math.max(0, mods.size() - visibleRows()), offset - (int) Math.signum(dy)));
		if (offset != before) rebuild();
		return true;
	}

	@Override
	public void onClose() {
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
