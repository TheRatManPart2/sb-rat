package com.sbrat.config.ui;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Edits a list of text lines (filters, chat rules, aliases...). Done saves, Cancel throws the changes away. */
public final class ListEditScreen extends Screen {
	private static final int ROW_H = 22;

	private final Screen parent;
	private final Setting.StringList setting;
	private final List<String> working;
	private int offset;
	private int focusIndex = -1;

	public ListEditScreen(Screen parent, Setting.StringList setting) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal(setting.name));
		this.parent = parent;
		this.setting = setting;
		this.working = new ArrayList<>(setting.get());
	}

	private int panelW() { return Math.min(width - 20, 380); }
	private int panelX() { return (width - panelW()) / 2; }
	private int listTop() { return 58; }
	private int visibleRows() { return Math.max(1, (height - listTop() - 44) / ROW_H); }

	@Override
	protected void init() {
		int x = panelX();
		int w = panelW();
		offset = Math.max(0, Math.min(offset, Math.max(0, working.size() - visibleRows())));
		int end = Math.min(working.size(), offset + visibleRows());
		for (int i = offset; i < end; i++) {
			final int idx = i;
			int y = listTop() + (i - offset) * ROW_H;
			EditBox box = new Ui.Field(font, x, y, w - 26, 18, Component.literal("Line " + (i + 1)));
			box.setMaxLength(256);
			box.setValue(working.get(i));
			box.setHint(Ui.hint(setting.placeholder));
			box.setResponder(v -> working.set(idx, v));
			addRenderableWidget(box);
			if (idx == focusIndex) setInitialFocus(box);
			addRenderableWidget(Ui.button(Component.literal("✕"), x + w - 22, y, 22, 18, Ui.Kind.DANGER, b -> {
				working.remove(idx);
				focusIndex = -1;
				rebuild();
			}));
		}
		int by = height - 30;
		addRenderableWidget(Ui.button(Component.literal("+ Add line"), x, by, 90, 20, Ui.Kind.NEUTRAL, b -> {
			working.add("");
			focusIndex = working.size() - 1;
			offset = Math.max(0, working.size() - visibleRows());
			rebuild();
		}));
		addRenderableWidget(Ui.button(Component.literal("Cancel"), x + w - 150, by, 70, 20, Ui.Kind.NEUTRAL, b -> back()));
		addRenderableWidget(Ui.button(Component.literal("Done"), x + w - 76, by, 76, 20, Ui.Kind.PRIMARY, b -> {
			List<String> cleaned = new ArrayList<>();
			for (String s : working) if (s != null && !s.isBlank()) cleaned.add(s.trim());
			setting.set(cleaned);
			SkyToolsConfig.save();
			back();
		}));
	}

	private void rebuild() {
		init(width, height);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int x = panelX();
		int w = panelW();
		Theme.window(g, x - 12, 8, w + 24, height - 12);
		Ui.title(g, setting.name, x, 18, Theme.TEXT);
		int y = 34;
		for (FormattedCharSequence line : font.split(Component.literal(setting.description), w)) {
			if (y > 46) break;
			g.text(font, line, x, y, Theme.MUTED, false);
			y += 10;
		}
		if (working.isEmpty()) {
			g.text(font, "No lines yet. Click “+ Add line”.", x, listTop() + 4, Theme.FAINT, false);
		}
		if (working.size() > visibleRows()) {
			String more = (offset + 1) + "–" + Math.min(working.size(), offset + visibleRows()) + " of " + working.size();
			g.text(font, more, x + 96, height - 24, Theme.FAINT, false);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		int before = offset;
		offset = Math.max(0, Math.min(Math.max(0, working.size() - visibleRows()), offset - (int) Math.signum(dy)));
		if (offset != before) {
			focusIndex = -1;
			rebuild();
		}
		return true;
	}

	private void back() {
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public void onClose() {
		back();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
