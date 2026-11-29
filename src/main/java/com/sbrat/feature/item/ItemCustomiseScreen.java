package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Tools › Customise items: pick one of your hotbar or armor items, then give it a name, a look (another item's
 * model), an armor dye, a trim or a glint. Changes show straight away and are saved when you close the screen.
 */
public final class ItemCustomiseScreen extends Screen {
	private static final int SLOT = 18, W = 300;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final Screen parent;
	private final List<ItemStack> items = new ArrayList<>();
	private int selected;
	private boolean picked;

	public ItemCustomiseScreen(Screen parent) {
		super(Component.literal("Customise items"));
		this.parent = parent;
	}

	private int left() { return (width - W) / 2; }
	private int top() { return Math.max(8, height / 2 - 100); }
	private int rowX() { return (width - (items.size() * SLOT + 6)) / 2; }
	private int rowY() { return top() + 24; }
	private int slotX(int i) { return rowX() + i * SLOT + (i >= 9 ? 6 : 0); }

	private ItemStack stack() {
		return selected < items.size() ? items.get(selected) : ItemStack.EMPTY;
	}

	private String uuid() {
		ItemStack s = stack();
		return s.isEmpty() ? "" : ItemCustomiser.uuid(s);
	}

	/** This item's look, made on first edit. */
	private SkyToolsConfig.ItemLook look() {
		return SkyToolsConfig.get().items.looks.computeIfAbsent(uuid(), k -> new SkyToolsConfig.ItemLook());
	}

	@Override
	protected void init() {
		items.clear();
		if (minecraft.player != null) {
			var inv = minecraft.player.getInventory();
			for (int i = 0; i < 9; i++) items.add(inv.getItem(i));
			for (EquipmentSlot slot : ARMOR) items.add(minecraft.player.getItemBySlot(slot));
			if (!picked) selected = inv.getSelectedSlot(); // start on the item you're holding
			picked = true;
		}
		int x = left() + 10, w = W - 20, y = rowY() + SLOT + 14;
		if (!uuid().isEmpty()) {
			SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
			String realName = ItemCustomiser.raw(() -> stack().getHoverName().getString());
			box(x + 56, y, w - 56, l == null ? "" : l.name, realName, v -> look().name = v);
			box(x + 56, y + 22, w - 80, l == null ? "" : l.model, "item id, e.g. diamond_sword", v -> look().model = v.trim());
			box(x + 56, y + 44, 70, l == null || l.dye < 0 ? "" : String.format("#%06X", l.dye), "#RRGGBB", v -> look().dye = ItemCustomiser.parseColor(v));
			int by = y + 68;
			addRenderableWidget(cycle(x, by, (w - 4) / 2, "Trim", true));
			addRenderableWidget(cycle(x + (w + 4) / 2, by, (w - 4) / 2, "Material", false));
			addRenderableWidget(Button.builder(Component.literal("Glint: " + glintLabel()), b -> {
				SkyToolsConfig.ItemLook lk = look();
				lk.glint = lk.glint.isEmpty() ? "on" : lk.glint.equals("on") ? "off" : "";
				b.setMessage(Component.literal("Glint: " + glintLabel()));
			}).bounds(x, by + 22, (w - 4) / 2, 20).build());
			addRenderableWidget(Button.builder(Component.literal("Reset item"), b -> {
				SkyToolsConfig.get().items.looks.remove(uuid());
				rebuild();
			}).bounds(x + (w + 4) / 2, by + 22, (w - 4) / 2, 20).build());
		}
		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x + w - 60, top() + 176, 60, 20).build());
	}

	private void box(int x, int y, int w, String value, String hint, java.util.function.Consumer<String> set) {
		EditBox box = new EditBox(font, x, y, w, 18, Component.literal(hint));
		box.setMaxLength(64);
		box.setValue(value);
		box.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
		box.setResponder(set);
		addRenderableWidget(box);
	}

	private String glintLabel() {
		SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
		return l == null || l.glint.isEmpty() ? "normal" : l.glint;
	}

	/** A button that steps through the trim patterns (or materials), then "none". */
	private Button cycle(int x, int y, int w, String label, boolean pattern) {
		List<String> options = ItemCustomiser.trimOptions(pattern);
		return Button.builder(Component.literal(label + ": " + shortName(current(pattern))), b -> {
			String now = current(pattern);
			int i = options.indexOf(now);
			String next = i + 1 < options.size() ? options.get(i + 1) : "";
			if (pattern) look().trimPattern = next;
			else look().trimMaterial = next;
			b.setMessage(Component.literal(label + ": " + shortName(next)));
		}).bounds(x, y, w, 20).build();
	}

	private String current(boolean pattern) {
		SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
		return l == null ? "" : pattern ? l.trimPattern : l.trimMaterial;
	}

	private static String shortName(String id) {
		return id.isEmpty() ? "none" : id.substring(id.indexOf(':') + 1).replace('_', ' ');
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.y() < rowY() || event.y() >= rowY() + SLOT) return false;
		for (int i = 0; i < items.size(); i++) {
			if (event.x() >= slotX(i) && event.x() < slotX(i) + SLOT) {
				selected = i;
				rebuild();
				return true;
			}
		}
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int x = left(), y = top();
		Theme.panel(g, x, y, W, 204, Theme.BG);
		g.fill(x + 1, y, x + W - 1, y + 1, Theme.withAlpha(Theme.ACCENT, 0xAA));
		g.text(font, "Customise items", x + 10, y + 8, Theme.TEXT, false);
		g.text(font, "Only you see this", x + W - 10 - font.width("Only you see this"), y + 8, Theme.FAINT, false);
		for (int i = 0; i < items.size(); i++) {
			int sx = slotX(i), sy = rowY();
			boolean sel = i == selected;
			Theme.panel(g, sx, sy, SLOT - 1, SLOT - 1, sel ? Theme.withAlpha(Theme.ACCENT, 0xC0) : Theme.ROW);
			if (sel) Theme.outline(g, sx, sy, SLOT - 1, SLOT - 1, Theme.withAlpha(Theme.TEAL, 0xCC));
			if (!items.get(i).isEmpty()) g.item(items.get(i), sx, sy);
		}
		int fy = rowY() + SLOT + 14;
		if (minecraft.player == null) {
			g.text(font, "Join SkyBlock to customise your items.", x + 10, rowY() + 4, Theme.MUTED, false);
		} else if (stack().isEmpty()) {
			g.text(font, "Pick an item from your hotbar or armor.", x + 10, fy + 4, Theme.MUTED, false);
		} else if (uuid().isEmpty()) {
			g.text(font, "This item can't be customised (it has no SkyBlock id).", x + 10, fy + 4, Theme.MUTED, false);
		} else {
			g.text(font, "Name", x + 10, fy + 5, Theme.MUTED, false);
			g.text(font, "Look", x + 10, fy + 27, Theme.MUTED, false);
			g.text(font, "Dye", x + 10, fy + 49, Theme.MUTED, false);
			g.item(stack(), x + W - 30, fy + 23);
			SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
			if (l != null && l.dye >= 0) g.fill(x + 140, fy + 45, x + 156, fy + 61, 0xFF000000 | l.dye);
			g.text(font, "& for colors", x + W - 10 - font.width("& for colors"), fy + 49, Theme.FAINT, false);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	@Override
	public void onClose() {
		SkyToolsConfig.get().items.looks.values().removeIf(SkyToolsConfig.ItemLook::isEmpty);
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
