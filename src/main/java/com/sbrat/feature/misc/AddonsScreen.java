package com.sbrat.feature.misc;

import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Tools › Addons: every mod in your mods folder with an On / Off switch. See {@link Addons}. */
public final class AddonsScreen extends Screen {
	private static final int ROW_H = 28;
	private static final String BLURB = "Extra mods made for SB-Rat. Turned-off addons stay in your mods folder "
			+ "(renamed to .disabled) and come back when you turn them on. Changes apply when you restart Minecraft.";
	/** How to make an addon. */
	public static final String GUIDE_URL = com.sbrat.config.ui.SettingsRegistry.REPO_URL + "/blob/main/ADDONS.md";

	private final Screen parent;
	private List<Addons.Mod> mods;
	private int offset;
	private String error;

	public AddonsScreen(Screen parent) {
		super(Component.literal("Addons"));
		this.parent = parent;
	}

	private int panelW() { return Math.min(width - 20, 400); }
	private int panelX() { return (width - panelW()) / 2; }
	private int listTop() { return 60; }
	private int visibleRows() { return Math.max(1, (height - listTop() - 56) / ROW_H); }

	@Override
	protected void init() {
		if (mods == null) mods = Addons.scan();
		int x = panelX();
		int w = panelW();
		offset = Math.max(0, Math.min(offset, Math.max(0, mods.size() - visibleRows())));
		int end = Math.min(mods.size(), offset + visibleRows());
		for (int i = offset; i < end; i++) {
			Addons.Mod m = mods.get(i);
			int y = listTop() + (i - offset) * ROW_H + 3;
			Component label = m.on()
					? Component.literal("On").withStyle(ChatFormatting.GREEN)
					: Component.literal("Off").withStyle(ChatFormatting.RED);
			Button b = Button.builder(label, btn -> {
				error = Addons.toggle(m);
				mods = Addons.scan();
				rebuild();
			}).bounds(x + w - 44, y, 44, 20).build();
			b.active = !m.locked();
			addRenderableWidget(b);
		}
		int by = height - 30;
		addRenderableWidget(Button.builder(Component.literal("Open mods folder"), b ->
				com.sbrat.compat.Compat.openUri(Addons.modsDir().toUri())).bounds(x, by, 110, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Make an addon"), b ->
				net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(GUIDE_URL)))
				.bounds(x + 114, by, 96, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(x + w - 76, by, 76, 20).build());
	}

	private void rebuild() {
		init(width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int x = panelX();
		int w = panelW();
		Theme.panel(g, x - 8, 8, w + 16, height - 12, Theme.BG);
		Theme.outline(g, x - 8, 8, w + 16, height - 12, 0x30FFFFFF);
		g.text(font, "Addons", x, 16, Theme.TEXT, false);
		int y = 28;
		for (FormattedCharSequence line : font.split(Component.literal(BLURB), w)) {
			if (y > 48) break;
			g.text(font, line, x, y, Theme.MUTED, false);
			y += 10;
		}

		if (mods.isEmpty()) {
			g.text(font, "No SB-Rat addons installed yet.", x, listTop() + 4, Theme.MUTED, false);
			g.text(font, "Drop one in your mods folder and it shows up here.", x, listTop() + 16, Theme.FAINT, false);
		}
		int end = Math.min(mods.size(), offset + visibleRows());
		int textW = w - 52;
		for (int i = offset; i < end; i++) {
			Addons.Mod m = mods.get(i);
			int ry = listTop() + (i - offset) * ROW_H;
			if (mx >= x - 4 && mx < x + w + 4 && my >= ry && my < ry + ROW_H) Theme.panel(g, x - 4, ry, w + 8, ROW_H, Theme.ROW_HOVER);
			String title = m.name() + (m.version().isEmpty() ? "" : "  " + m.version());
			g.text(font, font.plainSubstrByWidth(title, textW), x, ry + 4, m.on() ? Theme.TEXT : Theme.MUTED, false);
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
			g.text(font, ellipsize(sub, textW), x, ry + 15, color, false);
		}

		int sy = height - 44;
		if (error != null) {
			g.text(font, ellipsize(error, w), x, sy, Theme.BAD, false);
		} else if (mods.stream().anyMatch(Addons.Mod::restartPending)) {
			g.text(font, "Restart Minecraft to apply your changes.", x, sy, Theme.WARN, false);
		}
		if (mods.size() > visibleRows()) {
			String more = (offset + 1) + "–" + end + " of " + mods.size();
			g.text(font, more, x + 214, height - 24, Theme.FAINT, false);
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
