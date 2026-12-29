package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.events.Burrows;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;

import java.util.Map;

/**
 * Smart HUD presets: your layout, with the changes you made for what you're doing right now on top. A preset only
 * holds what's different there (a box's spot, size, or whether it's hidden); everything else follows your usual layout.
 */
public final class HudPresets {
	/** How long after your last cast (or last holding a Diana spade) you still count as doing it. */
	private static final long HOLD_MS = 3 * 60_000L;

	private static HudPlace now = HudPlace.EVERYWHERE;
	private static long lastCast = -HOLD_MS, lastSpade = -HOLD_MS;

	private HudPresets() {}

	public static boolean on() {
		return SkyToolsConfig.get().hud.smartPresets;
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.player.tickCount % 10 != 0) return;
		if (!SkyblockState.inSkyblock()) {
			now = HudPlace.EVERYWHERE;
			lastCast = lastSpade = -HOLD_MS;
			return;
		}
		long time = System.currentTimeMillis();
		if (mc.player.fishing != null) lastCast = time;
		if (Burrows.isSpade(SkyblockItems.skyblockId(mc.player.getMainHandItem()))) lastSpade = time;
		HudPlace place = HudPlace.detect(SkyblockState.inDungeon(), Locraw.mode(), SkyblockState.area(), time - lastCast < HOLD_MS,
				SkyblockState.sidebar().contains("Slayer Quest"), time - lastSpade < HOLD_MS);
		if (place != null) now = place;
	}

	/** What you're doing right now. */
	public static HudPlace now() {
		return now;
	}

	/** Whose layout is on screen: the one open in the HUD editor, else the one for what you're doing. */
	private static HudPlace shown() {
		HudPlace editing = HudEditorScreen.editing();
		return editing != null ? editing : now;
	}

	/** The changes made for a place, or null if there are none (or presets are off). */
	private static SkyToolsConfig.HudPreset of(HudPlace place) {
		return on() && place != HudPlace.EVERYWHERE ? SkyToolsConfig.get().hudPresets.get(place.name()) : null;
	}

	/**
	 * Whether changing this box while editing {@code place} only counts there. Not for the place's own boxes: they
	 * have one spot, since they never show anywhere else.
	 */
	public static boolean onlyHere(String id, HudPlace place) {
		return on() && place != null && place != HudPlace.EVERYWHERE && HudPlace.of(id) == HudPlace.EVERYWHERE;
	}

	/** Where a box was put, or null if it's still at its default spot. */
	static SkyToolsConfig.HudPos position(String id) {
		SkyToolsConfig.HudPreset p = of(shown());
		SkyToolsConfig.HudPos at = p == null ? null : p.positions.get(id);
		return at != null ? at : SkyToolsConfig.get().hudPositions.get(id);
	}

	/** The size a box was given, or null if it was never changed. */
	static Float scale(String id) {
		SkyToolsConfig.HudPreset p = of(shown());
		Float s = p == null ? null : p.scales.get(id);
		return s != null ? s : SkyToolsConfig.get().hudScales.get(id);
	}

	/** Where a change to this box's spot is saved. */
	static Map<String, SkyToolsConfig.HudPos> positionsFor(String id) {
		return positionsFor(id, HudEditorScreen.editing());
	}

	static Map<String, SkyToolsConfig.HudPos> positionsFor(String id, HudPlace place) {
		return onlyHere(id, place) ? edit(place).positions : SkyToolsConfig.get().hudPositions;
	}

	/** Where a change to this box's size is saved. */
	static Map<String, Float> scalesFor(String id) {
		return scalesFor(id, HudEditorScreen.editing());
	}

	static Map<String, Float> scalesFor(String id, HudPlace place) {
		return onlyHere(id, place) ? edit(place).scales : SkyToolsConfig.get().hudScales;
	}

	private static SkyToolsConfig.HudPreset edit(HudPlace place) {
		return SkyToolsConfig.get().hudPresets.computeIfAbsent(place.name(), k -> new SkyToolsConfig.HudPreset());
	}

	/** Whether the preset on screen leaves this box out. */
	public static boolean hidden(String id) {
		return hidden(id, shown());
	}

	static boolean hidden(String id, HudPlace place) {
		if (!on() || place == HudPlace.EVERYWHERE) return false;
		SkyToolsConfig.HudPreset p = of(place);
		Boolean chosen = p == null ? null : p.hidden.get(id);
		return chosen != null ? chosen : place.hidesAtFirst(id);
	}

	static void setHidden(String id, HudPlace place, boolean hidden) {
		edit(place).hidden.put(id, hidden);
	}
}
