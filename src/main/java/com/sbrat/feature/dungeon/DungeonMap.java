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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dungeon mini-map: Hypixel's own dungeon map (the "Magical Map" in hotbar slot 9), drawn on the HUD so
 * it's always visible — rooms, doors, and every player's marker, exactly as Hypixel draws them. Move and
 * resize it in the HUD editor like any other box. With "Secret counts" on, each room SB-Rat has recognised
 * (see {@link SecretWaypoints}) shows how many of its secrets are found, e.g. "2/5", green once they all are.
 */
public final class DungeonMap extends HudWidget {
	private static final int MAP_PX = 128;
	private static final int SIZE = 100; // drawn size before HUD scaling
	private static final int PAD = 3;

	private final MapRenderState state = new MapRenderState();
	private boolean hasMap;
	/** One room's count on the map: where to centre it (map pixels) and what it says. */
	private record Label(float x, float y, String text, int color) {}
	private final List<Label> labels = new ArrayList<>();
	/** The entrance room's grid segment, from Mort (who stands in it), for this dungeon. */
	private ClientLevel mortLevel;
	private RoomMatcher.Seg mortSeg;
	private long nextMortLook;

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
		labels.clear();
		if (SkyToolsConfig.get().dungeons.mapSecretCounts) secretLabels(mc, data);
		return List.of(Component.literal("Dungeon map"));
	}

	/** Works out where each recognised room is on the map and what its label says. */
	private void secretLabels(Minecraft mc, MapItemSavedData data) {
		MapGrid.Layout layout = MapGrid.find(data.colors);
		if (layout == null || mc.player == null) return;
		RoomMatcher.Seg entrance = entrance(mc, data, layout);
		if (entrance == null) return;
		Map<Set<RoomMatcher.Seg>, Boolean> done = new IdentityHashMap<>();
		for (int col = 0; col < layout.cols(); col++) {
			for (int row = 0; row < layout.rows(); row++) {
				RoomMatcher.Seg seg = layout.seg(entrance, col, row);
				if (!RoomMatcher.onGrid(seg)) continue;
				SecretWaypoints.RoomSecrets r = SecretWaypoints.secretsAt(seg);
				if (r == null || r.total() <= 0 || done.put(r.segs(), true) != null) continue;
				int found = r.found();
				for (RoomMatcher.Seg s : r.segs()) {
					if (MapGrid.greenTick(data.colors, layout, layout.col(entrance, s), layout.row(entrance, s))) found = r.total();
				}
				float[] c = centre(layout, entrance, r.segs());
				int color = found >= r.total() ? 0xFF55FF55 : found > 0 ? 0xFFFFFF55 : 0xFFFFFFFF;
				labels.add(new Label(c[0], c[1], found + "/" + r.total(), color));
			}
		}
	}

	/** The middle of a room on the map; an L-shaped room's is its corner square, so the label sits on the room. */
	private static float[] centre(MapGrid.Layout l, RoomMatcher.Seg entrance, Set<RoomMatcher.Seg> segs) {
		float half = l.roomSize() / 2f;
		if (segs.size() == 3) {
			for (RoomMatcher.Seg s : segs) {
				int n = 0;
				for (RoomMatcher.Seg o : segs) {
					if (Math.abs(o.x() - s.x()) + Math.abs(o.z() - s.z()) == 32) n++;
				}
				if (n == 2) return new float[]{l.x(l.col(entrance, s)) + half, l.y(l.row(entrance, s)) + half};
			}
		}
		float x = 0, y = 0;
		for (RoomMatcher.Seg s : segs) {
			x += l.x(l.col(entrance, s)) + half;
			y += l.y(l.row(entrance, s)) + half;
		}
		return new float[]{x / segs.size(), y / segs.size()};
	}

	/** The entrance room's segment: from Mort when he's loaded, otherwise from your own map marker. */
	private RoomMatcher.Seg entrance(Minecraft mc, MapItemSavedData data, MapGrid.Layout layout) {
		if (mortLevel != mc.level) {
			mortLevel = mc.level;
			mortSeg = null;
			nextMortLook = 0;
		}
		long now = System.currentTimeMillis();
		if (mortSeg == null && now >= nextMortLook && mc.level != null) {
			nextMortLook = now + 1_000L;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (e instanceof ArmorStand && e.getCustomName() != null && e.getCustomName().getString().contains("Mort")) {
					RoomMatcher.Seg s = RoomMatcher.segmentOf(e.getBlockX(), e.getBlockZ());
					if (RoomMatcher.onGrid(s)) mortSeg = s;
					break;
				}
			}
		}
		if (mortSeg != null) return mortSeg;
		RoomMatcher.Seg here = RoomMatcher.segmentOf(mc.player.getBlockX(), mc.player.getBlockZ());
		if (!RoomMatcher.onGrid(here)) return null;
		for (MapDecoration d : data.getDecorations()) {
			if (d.type().value().equals(MapDecorationTypes.FRAME.value())) { // Hypixel marks you with the green "frame" arrow
				return layout.entranceFrom((d.x() >> 1) + 64, (d.y() >> 1) + 64, here);
			}
		}
		return null;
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
			g.text(font, t, x + (w - font.width(t)) / 2, y + h / 2 - 4, Theme.MUTED, false);
			return;
		}
		g.pose().pushMatrix();
		g.pose().translate(x + PAD, y + PAD);
		g.pose().scale(SIZE / (float) MAP_PX, SIZE / (float) MAP_PX);
		g.map(state);
		for (Label l : labels) {
			Component t = Component.literal(l.text());
			int tw = font.width(t);
			// As big as fits in one room square (in map pixels), never bigger than 3/4 size.
			float s = Math.min(0.75f, 15f / Math.max(1, tw));
			g.pose().pushMatrix();
			g.pose().translate(l.x(), l.y());
			g.pose().scale(s, s);
			g.text(font, t, -tw / 2, -4, l.color(), true);
			g.pose().popMatrix();
		}
		g.pose().popMatrix();
	}
}
