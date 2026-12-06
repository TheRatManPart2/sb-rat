package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Theme;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.List;

/**
 * Dungeon mini-map: Hypixel's own dungeon map (the "Magical Map" in hotbar slot 9), drawn on the HUD so
 * it's always visible — rooms, doors, and every player's marker, exactly as Hypixel draws them. Move and
 * resize it in the HUD editor like any other box.
 */
public final class DungeonMap extends HudWidget {
	private static final int MAP_PX = 128;
	private static final int SIZE = 100; // drawn size before HUD scaling
	private static final int PAD = 3;

	private final MapRenderState state = new MapRenderState();
	private boolean hasMap;

	private DungeonMap() {
		super("dungeon_map", "Dungeon map", 0, 0);
	}

	public static void init() {
		HudManager.add(new DungeonMap());
	}

	@Override public boolean enabled() { return SkyToolsConfig.get().dungeons.dungeonMap; }
	@Override public boolean visible() { return SkyblockState.inDungeon(); }

	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{screenW - width - 2, 2};
	}

	/** The map item Hypixel puts in the last hotbar slot during a dungeon (or wherever you moved it), or EMPTY. */
	static ItemStack mapStack(Minecraft mc) {
		if (mc.player == null) return ItemStack.EMPTY;
		for (int slot = 8; slot >= 0; slot--) {
			ItemStack s = mc.player.getInventory().getItem(slot);
			if (s.has(DataComponents.MAP_ID)) return s;
		}
		return ItemStack.EMPTY;
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		hasMap = false;
		ItemStack stack = mapStack(mc);
		if (stack.isEmpty() || mc.level == null) return List.of();
		MapId id = stack.get(DataComponents.MAP_ID);
		MapItemSavedData data = MapItem.getSavedData(id, mc.level);
		if (data == null) return List.of();
		mc.getMapRenderer().extractRenderState(id, data, state);
		hasMap = true;
		return List.of(Component.literal("Dungeon map"));
	}

	@Override
	public List<Component> exampleLines() {
		hasMap = false;
		return List.of(Component.literal("Dungeon map").withStyle(ChatFormatting.GRAY));
	}

	@Override
	public int width(Font font, List<Component> lines) {
		return SIZE + PAD * 2;
	}

	@Override
	public int height(Font font, List<Component> lines) {
		return SIZE + PAD * 2;
	}

	@Override
	public void draw(GuiGraphicsExtractor g, Font font, int x, int y, List<Component> lines) {
		int w = width(font, lines), h = height(font, lines);
		Theme.hudBox(g, x, y, w, h);
		if (!hasMap) {
			Component t = lines.isEmpty() ? Component.literal("Dungeon map") : lines.get(0);
			g.text(font, t, x + (w - font.width(t)) / 2, y + h / 2 - 4, 0xFF9A9AB2, false);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x + PAD, y + PAD);
		g.pose().scale(SIZE / (float) MAP_PX, SIZE / (float) MAP_PX);
		g.map(state);
		g.pose().popMatrix();
	}
}
