package com.sbrat.core;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Drag HUD widgets around. Opened with /sbrat hud. */
public class HudEditorScreen extends Screen {
	private final Screen parent;
	private HudWidget dragging;
	private int dragOffsetX;
	private int dragOffsetY;

	public HudEditorScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("SB-Rat HUD editor"));
		this.parent = parent;
	}

	/** Boxes only show where they're useful, so the editor shows one kind of place at a time. */
	private HudPlace view;

	/** What you're doing right now, else the place of the first box that has something to show. */
	private static HudPlace here() {
		if (HudPresets.now() != HudPlace.EVERYWHERE) return HudPresets.now();
		for (HudWidget w : HudManager.widgets()) {
			if (HudPlace.of(w.id) != HudPlace.EVERYWHERE && w.enabled() && w.visible() && !w.lines().isEmpty()) return HudPlace.of(w.id);
		}
		return HudPlace.EVERYWHERE;
	}

	/** Turned on and in this view. The boxes that show everywhere are in every view, since they'd be there too. */
	private boolean shown(HudWidget w) {
		HudPlace of = HudPlace.of(w.id);
		return w.enabled() && (of == HudPlace.EVERYWHERE || of == view);
	}

	/** Left out of this place's preset. The editor still shows it, darkened, so you can bring it back. */
	private boolean hidden(HudWidget w) {
		return HudPresets.hidden(w.id, view);
	}

	/** The place whose layout is open in the editor, or null when the editor is closed. */
	public static HudPlace editing() {
		return Minecraft.getInstance().gui.screen() instanceof HudEditorScreen s ? s.view : null;
	}

	/** Is the editor open on the place this box is for? */
	public static boolean showing(String id) {
		return editing() == HudPlace.of(id);
	}

	private static final int PANEL_W = 258, PANEL_H = 100;

	/** The controls, in the middle of the screen where boxes rarely sit (they hug the edges). */
	private int[] panel() {
		return new int[]{(width - PANEL_W) / 2, (height - PANEL_H) / 2, PANEL_W, PANEL_H};
	}

	private void turn(int by) {
		view = HudPlace.values()[Math.floorMod(view.ordinal() + by, HudPlace.values().length)];
		nameReset();
	}

	private net.minecraft.client.gui.components.Button reset;

	/** With smart presets on, a place can go back to your usual layout without losing the others. */
	private boolean onePlace() {
		return HudPresets.on() && view != HudPlace.EVERYWHERE;
	}

	private void nameReset() {
		if (reset != null) reset.setMessage(Component.literal(onePlace() ? "Reset place" : "Reset all"));
	}

	private void reset() {
		SkyToolsConfig c = SkyToolsConfig.get();
		if (!onePlace()) {
			if (c.hudPositions.isEmpty() && c.hudScales.isEmpty() && c.hudPresets.isEmpty()) return;
			rememberLayout();
			c.hudPositions.clear();
			c.hudScales.clear();
			c.hudPresets.clear();
			say("Reset every box.");
			return;
		}
		rememberLayout();
		c.hudPresets.remove(view.name());
		c.hudPositions.keySet().removeIf(id -> HudPlace.of(id) == view);
		c.hudScales.keySet().removeIf(id -> HudPlace.of(id) == view);
		say("Reset " + view.label + ".");
	}

	@Override
	protected void init() {
		if (view == null) view = here();
		int x = panel()[0] + 8, y = panel()[1] + PANEL_H - 8 - 18, bw = (PANEL_W - 16 - 8) / 3;
		addRenderableWidget(Ui.button(Icon.LEFT, "Previous place", x - 3, panel()[1] + 5, 18, 16, Ui.Kind.PLAIN, b -> turn(-1)));
		addRenderableWidget(Ui.button(Icon.RIGHT, "Next place", x + PANEL_W - 16 - 15, panel()[1] + 5, 18, 16, Ui.Kind.PLAIN, b -> turn(1)));
		addRenderableWidget(Ui.button("Spread out", x, y, bw, 18, Ui.Kind.NEUTRAL, b -> {
			rememberLayout();
			spreadOut();
			say("Moved the boxes apart.");
		}));
		reset = addRenderableWidget(Ui.button("Reset all", x + bw + 4, y, bw, 18, Ui.Kind.NEUTRAL, b -> reset()));
		nameReset();
		addRenderableWidget(Ui.button("Done", x + (bw + 4) * 2, y, bw, 18, Ui.Kind.PRIMARY, b -> onClose()));
	}

	/** Lets Ctrl+Z bring back every spot and size as they are now. */
	private void rememberLayout() {
		var positions = new java.util.HashMap<>(SkyToolsConfig.get().hudPositions);
		var scales = new java.util.HashMap<>(SkyToolsConfig.get().hudScales);
		var presets = new java.util.HashMap<String, SkyToolsConfig.HudPreset>();
		SkyToolsConfig.get().hudPresets.forEach((place, p) -> presets.put(place, p.copy()));
		undo.addLast(() -> {
			SkyToolsConfig now = SkyToolsConfig.get();
			now.hudPositions.clear();
			now.hudPositions.putAll(positions);
			now.hudScales.clear();
			now.hudScales.putAll(scales);
			now.hudPresets.clear();
			now.hudPresets.putAll(presets);
			say("Your layout is back.");
		});
	}

	/**
	 * Moves boxes that overlap to the nearest free spot. A box that's on its own stays where it is, and so does one
	 * there's no room for.
	 */
	private void spreadOut() {
		List<int[]> taken = new java.util.ArrayList<>();
		taken.add(panel());
		java.util.Map<HudWidget, int[]> placed = placed();
		for (HudWidget w : HudManager.widgets()) {
			if (!shown(w) || hidden(w)) continue;
			List<Component> lines = linesFor(w);
			float scale = HudManager.scaleOf(w.id);
			int ww = Math.round(w.width(font, lines) * scale), hh = Math.round(w.height(font, lines) * scale);
			int[] at = placed.get(w), best = free(taken, at[0], at[1], ww, hh, 0) ? at : null;
			if (best == null) {
				long nearest = Long.MAX_VALUE;
				for (int x = 4; x + ww <= width - 4; x += 4) for (int y = 4; y + hh <= height - 4; y += 4) {
					long dx = x - at[0], dy = y - at[1], away = dx * dx + dy * dy;
					if (away < nearest && free(taken, x, y, ww, hh, 4)) {
						nearest = away;
						best = new int[]{x, y};
					}
				}
				if (best == null) continue;
				HudManager.setPosition(w, best[0], best[1], ww, hh, width, height);
			}
			taken.add(new int[]{best[0], best[1], ww, hh});
		}
	}

	private static boolean free(List<int[]> taken, int x, int y, int w, int h, int gap) {
		for (int[] t : taken) if (x < t[0] + t[2] + gap && t[0] < x + w + gap && y < t[1] + t[3] + gap && t[1] < y + h + gap) return false;
		return true;
	}

	private List<Component> linesFor(HudWidget w) {
		try {
			List<Component> live = w.visible() ? w.lines() : List.of();
			return live.isEmpty() ? w.exampleLines() : live;
		} catch (RuntimeException e) {
			ErrorLog.once("HUD box " + w.id, e);
			return List.of(Component.literal(w.title));
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		java.util.Map<HudWidget, int[]> placed = placed();
		HudWidget under = dragging; // the one the mouse is on goes on top of the others
		if (under == null && !Ui.in(panel(), mouseX, mouseY)) for (HudWidget w : HudManager.widgets()) if (shown(w) && hit(w, mouseX, mouseY)) under = w;
		List<HudWidget> order = new java.util.ArrayList<>(HudManager.widgets());
		if (under != null && order.remove(under)) order.add(under);
		for (HudWidget w : order) {
			if (!shown(w)) continue;
			List<Component> lines = linesFor(w);
			float scale = HudManager.scaleOf(w.id);
			int[] pos = placed.get(w);
			int ww = Math.round(w.width(font, lines) * scale);
			int hh = Math.round(w.height(font, lines) * scale);
			boolean hovered = w == under;

			HudManager.drawBox(g, font, w, pos[0], pos[1], lines);

			boolean out = hidden(w);
			if (out) g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + hh, Theme.withAlpha(Theme.SIDE, 0xC0));
			boolean deleting = hovered && !out && deleteHeld();
			if (deleting) g.fill(pos[0], pos[1], pos[0] + ww, pos[1] + hh, Theme.withAlpha(Theme.BAD, 0x40));
			Theme.outline(g, pos[0] - 1, pos[1] - 1, ww + 2, hh + 2, deleting ? Theme.BAD : hovered ? Theme.ACCENT : out ? 0x28FFFFFF : 0x50FFFFFF);
			if (hovered) {
				String tag = out ? w.title + " §7hidden here, Delete + click shows it"
						: deleting ? (HudPresets.onlyHere(w.id, view) ? "Click to hide here: " : "Click to turn off ") + w.title : w.title + " §7" + Math.round(scale * 100) + "%";
				int th = 13, ty = pos[1] >= th + 2 ? pos[1] - th - 2 : pos[1] + hh + 2;
				int tx = Math.max(2, Math.min(pos[0] - 1, width - font.width(tag) - 10));
				g.fill(tx, ty, tx + font.width(tag) + 8, ty + th, Theme.SIDE);
				Ui.left(g, tag, tx + 4, ty, th, deleting ? Theme.BAD : Theme.TEXT);
			}
		}
		boolean said = System.currentTimeMillis() < messageUntil;
		int[] p = panel();
		Theme.window(g, p[0], p[1], p[2], p[3]);
		Ui.bold(g, view.label, p[0] + (p[2] - Ui.boldWidth(view.label)) / 2, p[1] + 9, Theme.TEXT);
		Ui.text(g, said ? message : "Drag a box to move it, scroll on it to resize.", p[0] + 8, p[1] + 34, said ? Theme.TEXT : Theme.MUTED);
		Ui.text(g, said ? undo.isEmpty() ? "" : "Ctrl + Z takes it back." : "Right-click resets it, Delete + click hides it.", p[0] + 8, p[1] + 46, Theme.MUTED);
		if (!said) Ui.text(g, onePlace() ? "General boxes: changes only count here." : HudPresets.on() ? "Your usual layout. The arrows show each place's." : "",
				p[0] + 8, p[1] + 58, Theme.FAINT);
		super.extractRenderState(g, mouseX, mouseY, delta); // the buttons
	}

	/** How to undo each reset and each box turned off, newest last (Ctrl+Z runs the last one). */
	private final java.util.ArrayDeque<Runnable> undo = new java.util.ArrayDeque<>();
	private String message = "";
	private long messageUntil;

	private boolean deleteHeld() {
		return com.sbrat.compat.Compat.isKeyDown(com.sbrat.compat.Keys.KEY_DELETE)
				|| com.sbrat.compat.Compat.isKeyDown(com.sbrat.compat.Keys.KEY_BACKSPACE);
	}

	private void say(String text) {
		message = text;
		messageUntil = System.currentTimeMillis() + 4000;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
		if (event.key() == com.sbrat.compat.Keys.KEY_Z && event.hasControlDown() && !undo.isEmpty()) {
			undo.pollLast().run();
			SkyToolsConfig.save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (Ui.in(panel(), event.x(), event.y())) return super.mouseClicked(event, doubleClick);
		if (event.button() == Keys.MOUSE_BUTTON_LEFT && deleteHeld()) {
			// Delete (or Backspace) + click: turn that box off.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (shown(w) && hit(w, event.x(), event.y())) {
					boolean hide = !hidden(w);
					if (!hide || HudPresets.onlyHere(w.id, view)) {
						HudPlace place = view;
						HudPresets.setHidden(w.id, place, hide);
						SkyToolsConfig.save();
						undo.addLast(() -> {
							HudPresets.setHidden(w.id, place, !hide);
							say((hide ? "Showing " : "Hiding ") + w.title + " again.");
						});
						say((hide ? "Hid " : "Showing ") + w.title + " in " + place.label + ".");
						return true;
					}
					w.setEnabled(false);
					SkyToolsConfig.save();
					undo.addLast(() -> {
						w.setEnabled(true);
						say("Turned " + w.title + " back on.");
					});
					say("Turned off " + w.title + ".");
					return true;
				}
			}
		}
		if (event.button() == Keys.MOUSE_BUTTON_RIGHT) {
			// Right-click a box: back to its default place and size.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (shown(w) && hit(w, event.x(), event.y())) {
					HudPlace place = view;
					SkyToolsConfig.HudPos position = HudPresets.positionsFor(w.id, place).remove(w.id);
					Float scale = HudPresets.scalesFor(w.id, place).remove(w.id);
					if (position != null || scale != null) {
						undo.addLast(() -> {
							if (position != null) HudPresets.positionsFor(w.id, place).put(w.id, position);
							if (scale != null) HudPresets.scalesFor(w.id, place).put(w.id, scale);
							say("Put " + w.title + " back.");
						});
						say("Reset " + w.title + ".");
					}
					return true;
				}
			}
		}
		if (event.button() == Keys.MOUSE_BUTTON_LEFT) {
			// Topmost (last drawn) first.
			List<HudWidget> list = HudManager.widgets();
			for (int i = list.size() - 1; i >= 0; i--) {
				HudWidget w = list.get(i);
				if (!shown(w)) continue;
				if (hit(w, event.x(), event.y())) {
					dragging = w;
					int[] pos = placed().get(w);
					dragOffsetX = (int) event.x() - pos[0];
					dragOffsetY = (int) event.y() - pos[1];
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			List<Component> lines = linesFor(dragging);
			float scale = HudManager.scaleOf(dragging.id);
			int ww = Math.round(dragging.width(font, lines) * scale);
			int hh = Math.round(dragging.height(font, lines) * scale);
			HudManager.setPosition(dragging, (int) event.x() - dragOffsetX, (int) event.y() - dragOffsetY, ww, hh, width, height);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		if (Ui.in(panel(), mouseX, mouseY)) {
			if (dy != 0) turn(dy > 0 ? -1 : 1);
			return true;
		}
		List<HudWidget> list = HudManager.widgets();
		for (int i = list.size() - 1; i >= 0; i--) {
			HudWidget w = list.get(i);
			if (shown(w) && hit(w, mouseX, mouseY)) {
				if (dy != 0) HudManager.nudgeScale(w, dy); // a sideways scroll has no dy
				return true;
			}
		}
		return super.mouseScrolled(mouseX, mouseY, dx, dy);
	}

	/** Where every enabled box is drawn, laid out like the HUD itself (fixed spots). */
	private java.util.Map<HudWidget, int[]> placed() {
		List<HudWidget> on = new java.util.ArrayList<>();
		List<List<Component>> lines = new java.util.ArrayList<>();
		for (HudWidget w : HudManager.widgets()) {
			if (!shown(w)) continue;
			on.add(w);
			lines.add(linesFor(w));
		}
		List<int[]> pos = HudManager.layout(on, lines, font, width, height);
		java.util.Map<HudWidget, int[]> out = new java.util.IdentityHashMap<>();
		for (int i = 0; i < on.size(); i++) out.put(on.get(i), pos.get(i));
		return out;
	}

	/** Is (x, y) inside this widget's scaled box? */
	private boolean hit(HudWidget w, double x, double y) {
		List<Component> lines = linesFor(w);
		float scale = HudManager.scaleOf(w.id);
		int[] pos = placed().get(w);
		int ww = Math.round(w.width(font, lines) * scale);
		int hh = Math.round(w.height(font, lines) * scale);
		return x >= pos[0] && x < pos[0] + ww && y >= pos[1] && y < pos[1] + hh;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}
}
