package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import net.minecraft.client.Minecraft;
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
	private static final int SLOT = 18, W = 304, H = 212, PAD = 12;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private final Screen parent;
	private final List<ItemStack> items = new ArrayList<>();
	private int selected;
	private boolean picked;

	public ItemCustomiseScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Customise items"));
		this.parent = parent;
	}

	private int left() { return (width - W) / 2; }
	private int top() { return Math.max(8, (height - H) / 2); }
	private int rowX() { return (width - (items.size() * SLOT + 6)) / 2; }
	private int rowY() { return top() + 34; }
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
		int x = left() + PAD, w = W - PAD * 2, y = rowY() + SLOT + 10;
		if (!uuid().isEmpty()) {
			SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
			String realName = ItemCustomiser.raw(() -> stack().getHoverName().getString());
			box(x + 56, y, w - 56, l == null ? "" : l.name, realName, v -> look().name = v);
			box(x + 56, y + 22, w - 80, l == null ? "" : l.model, "item id, e.g. diamond_sword", v -> look().model = v.trim());
			box(x + 56, y + 44, 70, l == null || l.dye < 0 ? "" : String.format("#%06X", l.dye), "#RRGGBB", v -> look().dye = ItemCustomiser.parseColor(v));
			int by = y + 66;
			addRenderableWidget(cycle(x, by, (w - 4) / 2, "Trim", true));
			addRenderableWidget(cycle(x + (w + 4) / 2, by, (w - 4) / 2, "Material", false));
			addRenderableWidget(Ui.button(Component.literal("Glint: " + glintLabel()), x, by + 22, (w - 4) / 2, 18, Ui.Kind.NEUTRAL, b -> {
				SkyToolsConfig.ItemLook lk = look();
				lk.glint = lk.glint.isEmpty() ? "on" : lk.glint.equals("on") ? "off" : "";
				b.setMessage(Component.literal("Glint: " + glintLabel()));
			}));
			addRenderableWidget(Ui.button(Component.literal("Reset item"), x + (w + 4) / 2, by + 22, (w - 4) / 2, 18, Ui.Kind.NEUTRAL, b -> {
				SkyToolsConfig.get().items.looks.remove(uuid());
				rebuild();
			}));
		}
		addRenderableWidget(Ui.button(Component.literal("Done"), x + w - 60, top() + H - PAD - 18, 60, 18, Ui.Kind.PRIMARY, b -> onClose()));
	}

	private void box(int x, int y, int w, String value, String hint, java.util.function.Consumer<String> set) {
		EditBox box = new Ui.Field(font, x, y, w, 18, Component.literal(hint));
		box.setMaxLength(64);
		box.setValue(value);
		box.setHint(Ui.hint(hint));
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
		return Ui.button(Component.literal(label + ": " + shortName(current(pattern))), x, y, w, 18, Ui.Kind.NEUTRAL, b -> {
			String now = current(pattern);
			int i = options.indexOf(now);
			String next = i + 1 < options.size() ? options.get(i + 1) : "";
			if (pattern) look().trimPattern = next;
			else look().trimMaterial = next;
			b.setMessage(Component.literal(label + ": " + shortName(next)));
		});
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
		Theme.window(g, x, y, W, H);
		int end = Ui.header(g, "Customise items", x + PAD, y, W - PAD * 2);
		String note = "Only you see this";
		if (end + 8 + Ui.SMALL.width(note) <= x + W - PAD) Ui.left(g, Ui.SMALL, note, x + W - PAD - Ui.SMALL.width(note), y + 8, 16, Theme.FAINT);
		for (int i = 0; i < items.size(); i++) {
			int sx = slotX(i), sy = rowY();
			boolean sel = i == selected;
			com.sbrat.core.Shapes.slot(g, sx, sy, sel ? Theme.ACCENT : Theme.TILE);
			if (!items.get(i).isEmpty()) g.item(items.get(i), sx, sy);
		}
		int fy = rowY() + SLOT + 10, ew = W - PAD * 2, eh = H - PAD - 18 - 8 - (fy - y);
		var wand = com.sbrat.core.Icon.WAND;
		if (minecraft.player == null) {
			Ui.empty(g, wand, "Join SkyBlock first", "Your hotbar and armor show up here.", x + PAD, rowY(), ew, eh + fy - rowY());
		} else if (stack().isEmpty()) {
			Ui.empty(g, wand, "Pick an item", "Click one from your hotbar or armor.", x + PAD, fy, ew, eh);
		} else if (uuid().isEmpty()) {
			Ui.empty(g, wand, "This item can't be customised", "It has no SkyBlock id.", x + PAD, fy, ew, eh);
		} else {
			Ui.left(g, font, "Name", x + PAD, fy, 18, Theme.MUTED);
			Ui.left(g, font, "Look", x + PAD, fy + 22, 18, Theme.MUTED);
			Ui.left(g, font, "Dye", x + PAD, fy + 44, 18, Theme.MUTED);
			g.item(stack(), x + W - PAD - 17, fy + 23);
			SkyToolsConfig.ItemLook l = SkyToolsConfig.get().items.looks.get(uuid());
			if (l != null && l.dye >= 0) Theme.soft(g, x + PAD + 130, fy + 44, 18, 18, 0xFF000000 | l.dye);
			Ui.left(g, Ui.SMALL, "Names: & for colors", x + W - PAD - Ui.SMALL.width("Names: & for colors"), fy + 44, 18, Theme.FAINT);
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
