package com.sbrat.core;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Tools › Waypoints — manage waypoints.
 * Chat tab: everything people posted in chat; pick which chats count and (optionally) keywords a message
 * must mention; click a row to hide/show it, ★ to keep it, ✕ to delete it.
 * Saved tab: your own waypoints on this island; add one at your position or at typed coordinates; click a row to
 * hide/show it, its dot for the next color, Edit to change it, Share to post it in party chat, ✕ to delete it
 * (Undo brings it back). Copy and Paste move the whole list through the clipboard.
 */
public final class WaypointsScreen extends Screen {
	private static final int HEADER = 26;
	private static final int FOOTER = 28;
	private static final int ROW = 18;
	private static final int PAD = 10;

	private static int lastTab;

	private final Screen parent;
	private int tab = lastTab;
	private int x0, y0, w, h;
	private double scroll;
	private EditBox keywords, name, bx, by, bz;
	private String message = "";
	private int messageColor = Theme.MUTED;
	/** The saved waypoint in the boxes at the top, or null when they're for a new one. */
	private SkyToolsConfig.Waypoint editing;
	/** The last one deleted, where it was in which list. */
	private SkyToolsConfig.Waypoint deleted;
	private int deletedIndex;
	private List<SkyToolsConfig.Waypoint> deletedFrom;

	private static final int[] COLORS = {0x55FF55, 0x55FFFF, 0x6C8CFF, 0xB04DFF, 0xFF77E0, 0xFF5555, 0xFFAA00, 0xFFFF55, 0xFFFFFF};

	public WaypointsScreen(Screen parent) {
		super(Component.literal("SB-Rat Waypoints"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 440);
		h = Math.min(height - 16, 290);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		keywords = name = bx = by = bz = null;
		int cx = x0 + PAD;
		int top = y0 + HEADER + 6;
		if (tab == 0) {
			int labelW = font.width("Only if it mentions ") + 4;
			keywords = box(cx + labelW + 4, top + 20, w - PAD * 2 - labelW - 8, "inquis, corpse, treasure", 120);
			keywords.setValue(String.join(", ", SkyToolsConfig.get().chat.chatWaypointKeywords));
			keywords.setResponder(v -> {
				List<String> list = new ArrayList<>();
				for (String k : v.split(",")) if (!k.isBlank()) list.add(k.trim());
				SkyToolsConfig.get().chat.chatWaypointKeywords = list;
			});
		} else {
			// Laid out right to left so it fits any width: [name......] [X] [Y] [Z] [Here] [+ Add]
			int zFrame = hereRect()[0] - 6 - 44;
			int yFrame = zFrame - 46;
			int xFrame = yFrame - 46;
			bx = box(xFrame + 4, top + 2, 36, "X", 8);
			by = box(yFrame + 4, top + 2, 36, "Y", 8);
			bz = box(zFrame + 4, top + 2, 36, "Z", 8);
			name = box(cx + 4, top + 2, Math.max(30, xFrame - 6 - cx - 8), "Name", 40);
			if (editing != null) fillFrom(editing);
			else fillHere();
		}
	}

	private EditBox box(int x, int y, int bw, String hint, int max) {
		EditBox b = new EditBox(font, x, y + 3, bw, 10, Component.literal(hint));
		b.setBordered(false);
		b.setMaxLength(max);
		b.setTextColor(Theme.TEXT);
		b.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
		addRenderableWidget(b);
		return b;
	}

	private void fillHere() {
		if (minecraft == null || minecraft.player == null || bx == null) return;
		BlockPos p = minecraft.player.blockPosition();
		bx.setValue(Integer.toString(p.getX()));
		by.setValue(Integer.toString(p.getY()));
		bz.setValue(Integer.toString(p.getZ()));
	}

	private void fillFrom(SkyToolsConfig.Waypoint wp) {
		name.setValue(wp.name);
		bx.setValue(Integer.toString(wp.x));
		by.setValue(Integer.toString(wp.y));
		bz.setValue(Integer.toString(wp.z));
	}

	// ---------------------------------------------------------------- layout

	private int listTop() { return y0 + HEADER + (tab == 0 ? 44 : 26); }
	private int listBottom() { return y0 + h - FOOTER; }
	private int rowX() { return x0 + PAD; }
	private int rowW() { return w - PAD * 2 - 4; }

	private int[] tabRect(int i) {
		int tw = 72;
		int start = x0 + 10 + font.width("Waypoints") + 14;
		return new int[]{start + i * (tw + 4), y0 + 5, tw, 16};
	}

	private int[] closeRect() { return new int[]{x0 + w - 21, y0 + 5, 16, 16}; }
	private int[] doneRect() { return new int[]{x0 + w - 8 - 48, y0 + h - FOOTER + 6, 48, 16}; }
	private int[] clearRect() { int[] d = doneRect(); return new int[]{d[0] - 6 - 58, d[1], 58, 16}; }

	// Saved tab footer: [Undo] [Copy] [Paste] [Done]
	private int[] pasteRect() { int[] d = doneRect(); return new int[]{d[0] - 6 - 40, d[1], 40, 16}; }
	private int[] copyRect() { int[] p = pasteRect(); return new int[]{p[0] - 4 - 38, p[1], 38, 16}; }
	private int[] undoRect() { int[] c = copyRect(); return new int[]{c[0] - 4 - 38, c[1], 38, 16}; }
	private boolean canUndo() { return deleted != null && deletedFrom == savedRows(); }

	// Saved tab rows: ... [Edit] [Share] [✕]
	private int[] rowDelete(int y) { return new int[]{rowX() + rowW() - 14, y + 2, 14, 13}; }
	private int[] rowShare(int y) { return new int[]{rowX() + rowW() - 14 - 4 - 38, y + 2, 38, 13}; }
	private int[] rowEdit(int y) { int[] s = rowShare(y); return new int[]{s[0] - 4 - 30, s[1], 30, 13}; }
	private int[] rowColor(int y) { return new int[]{rowX() - 4, y, 13, ROW - 1}; }

	private int[] sourceRect(int i) {
		int x = x0 + PAD + font.width("From") + 8;
		for (int k = 0; k < i; k++) x += font.width(ChatWaypoints.Source.values()[k].label) + 14 + 4;
		return new int[]{x, y0 + HEADER + 5, font.width(ChatWaypoints.Source.values()[i].label) + 14, 14};
	}

	private int[] hereRect() { return new int[]{x0 + w - PAD - 44 - 4 - 40, y0 + HEADER + 7, 40, 14}; }
	private int[] addRect() { return new int[]{x0 + w - PAD - 44, y0 + HEADER + 7, 44, 14}; }

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	private List<ChatWaypoints.Entry> chatRows() { return ChatWaypoints.all(); }
	private List<SkyToolsConfig.Waypoint> savedRows() { return Waypoints.forCurrentIsland(); }
	private int rowCount() { return tab == 0 ? chatRows().size() : savedRows().size(); }

	private int maxScroll() {
		return Math.max(0, rowCount() * ROW - (listBottom() - listTop()) + 4);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		Theme.panel(g, x0 - 1, y0 - 1, w + 2, h + 2, 0x60000000);
		Theme.panel(g, x0, y0, w, h, Theme.BG);
		Theme.outline(g, x0, y0, w, h, 0x26FFFFFF);
		g.fill(x0 + 1, y0, x0 + w - 1, y0 + 1, Theme.withAlpha(Theme.ACCENT, 0xAA));
		g.fill(x0, y0 + HEADER - 1, x0 + w, y0 + HEADER, Theme.LINE);
		g.fill(x0 + 1, listBottom(), x0 + w - 1, listBottom() + 1, Theme.LINE);

		// header: title, tabs, close
		g.text(font, Component.literal("Waypoints").withStyle(s -> s.withBold(true)), x0 + 10, y0 + 9, Theme.TEXT, false);
		String[] tabs = {"Chat · " + chatRows().size(), "Saved · " + savedRows().size()};
		for (int i = 0; i < 2; i++) {
			int[] r = tabRect(i);
			boolean sel = i == tab;
			boolean hov = in(r, mx, my);
			Theme.panel(g, r[0], r[1], r[2], r[3], sel ? Theme.ACCENT : hov ? 0xFF262636 : 0xFF1A1A24);
			g.text(font, tabs[i], r[0] + (r[2] - font.width(tabs[i])) / 2, r[1] + 4, sel ? 0xFF0E0E14 : Theme.TEXT, false);
		}
		int[] cr = closeRect();
		boolean hc = in(cr, mx, my);
		if (hc) Theme.panel(g, cr[0], cr[1], cr[2], cr[3], 0x40FF6B6B);
		g.text(font, "✕", cr[0] + (cr[2] - font.width("✕")) / 2, cr[1] + 4, hc ? Theme.BAD : Theme.MUTED, false);

		String hint;
		if (tab == 0) hint = drawChatTab(g, mx, my);
		else hint = drawSavedTab(g, mx, my);

		// footer
		String foot = !message.isEmpty() ? message : hint;
		int footColor = !message.isEmpty() ? messageColor : Theme.FAINT;
		int maxW = (tab == 0 ? clearRect()[0] : canUndo() ? undoRect()[0] : copyRect()[0]) - 8 - (x0 + PAD);
		g.text(font, fit(foot, maxW), x0 + PAD, y0 + h - FOOTER + 10, footColor, false);
		if (tab == 0) {
			pill(g, clearRect(), "Clear all", in(clearRect(), mx, my), false);
		} else {
			if (canUndo()) pill(g, undoRect(), "Undo", in(undoRect(), mx, my), false);
			pill(g, copyRect(), "Copy", in(copyRect(), mx, my), false);
			pill(g, pasteRect(), "Paste", in(pasteRect(), mx, my), false);
		}
		int[] d = doneRect();
		boolean hd = in(d, mx, my);
		Theme.panel(g, d[0], d[1], d[2], d[3], hd ? 0xFFA48CFF : Theme.ACCENT);
		g.text(font, "Done", d[0] + (d[2] - font.width("Done")) / 2, d[1] + 4, 0xFF0E0E14, false);

		super.extractRenderState(g, mx, my, delta); // edit boxes
	}

	private String drawChatTab(GuiGraphicsExtractor g, int mx, int my) {
		int top = y0 + HEADER;
		g.text(font, "From", x0 + PAD, top + 8, Theme.MUTED, false);
		for (ChatWaypoints.Source s : ChatWaypoints.Source.values()) {
			int[] r = sourceRect(s.ordinal());
			boolean on = ChatWaypoints.allowed(s);
			boolean hov = in(r, mx, my);
			int color = 0xFF000000 | s.color;
			Theme.panel(g, r[0], r[1], r[2], r[3], on ? Theme.withAlpha(color, 0xC8) : hov ? 0xFF262636 : 0xFF17171F);
			if (!on) Theme.outline(g, r[0], r[1], r[2], r[3], Theme.withAlpha(color, hov ? 0xFF : 0x70));
			g.text(font, s.label, r[0] + 7, r[1] + 3, on ? 0xFF0B0B10 : color, false);
		}
		g.text(font, "Only if it mentions", x0 + PAD, top + 28, Theme.MUTED, false);
		int kx = keywords.getX() - 4;
		Theme.panel(g, kx, top + 23, keywords.getWidth() + 8, 16, keywords.isFocused() ? 0xFF1E1E2C : 0xFF17171F);
		Theme.outline(g, kx, top + 23, keywords.getWidth() + 8, 16, keywords.isFocused() ? Theme.withAlpha(Theme.ACCENT, 0xCC) : 0x22FFFFFF);

		List<ChatWaypoints.Entry> rows = chatRows();
		String hint = SkyToolsConfig.get().chat.coordsToWaypoint
				? "Click a row to hide or show it"
				: "Chat waypoints are off (Settings › Misc › Chat waypoints)";
		int lt = listTop(), lb = listBottom();
		g.enableScissor(x0 + 1, lt, x0 + w - 1, lb);
		if (rows.isEmpty()) {
			g.text(font, "No chat waypoints yet. Coordinates people post in chat show up here.", rowX(), lt + 6, Theme.FAINT, false);
		}
		int y = lt + 2 - (int) scroll;
		long now = System.currentTimeMillis();
		for (ChatWaypoints.Entry e : rows) {
			if (y + ROW > lt && y < lb) {
				boolean hov = mx >= rowX() - 4 && mx < rowX() + rowW() + 4 && my >= y && my < y + ROW && my >= lt && my < lb;
				if (hov) Theme.panel(g, rowX() - 4, y, rowW() + 8, ROW - 1, Theme.ROW_HOVER);
				int right = rowX() + rowW();
				int[] del = {right - 14, y + 2, 14, 13};
				int[] keep = {right - 32, y + 2, 14, 13};
				Theme.panel(g, rowX(), y + 6, 5, 5, 0xFF000000 | e.source.color);
				String meta = distance(e.pos) + " · " + ago(now - e.createdAt) + (ChatWaypoints.onThisIsland(e) ? "" : ChatWaypoints.otherLobby(e) ? " · other lobby" : " · " + e.island);
				int metaW = font.width(meta);
				int labelMax = keep[0] - 8 - metaW - (rowX() + 10);
				String coords = "  " + e.pos.getX() + ", " + e.pos.getY() + ", " + e.pos.getZ();
				String label = fit(e.label(), Math.max(20, labelMax - font.width(coords)));
				g.text(font, label, rowX() + 10, y + 5, e.hidden ? Theme.FAINT : Theme.TEXT, false);
				g.text(font, coords, rowX() + 10 + font.width(label), y + 5, Theme.FAINT, false);
				g.text(font, meta, keep[0] - 8 - metaW, y + 5, Theme.MUTED, false);
				pill(g, keep, "★", in(keep, mx, my), false);
				pill(g, del, "✕", in(del, mx, my), true);
				if (e.hidden) g.fill(rowX() - 4, y, rowX() + rowW() + 4, y + ROW - 1, 0x50111118);
				if (in(keep, mx, my)) hint = "Keep it: save it under Saved";
				else if (in(del, mx, my)) hint = "Delete this chat waypoint";
				else if (hov) hint = e.hidden ? "Hidden · click to show it again" : "Click to hide it (it stays in the list)";
			}
			y += ROW;
		}
		g.disableScissor();
		scrollbar(g);
		return hint;
	}

	private String drawSavedTab(GuiGraphicsExtractor g, int mx, int my) {
		for (EditBox b : new EditBox[]{name, bx, by, bz}) {
			int fx = b.getX() - 4, fy = b.getY() - 3;
			Theme.panel(g, fx, fy, b.getWidth() + 8, 16, b.isFocused() ? 0xFF1E1E2C : 0xFF17171F);
			Theme.outline(g, fx, fy, b.getWidth() + 8, 16, b.isFocused() ? Theme.withAlpha(Theme.ACCENT, 0xCC) : 0x22FFFFFF);
		}
		pill(g, hereRect(), "Here", in(hereRect(), mx, my), false);
		int[] add = addRect();
		boolean ha = in(add, mx, my);
		Theme.panel(g, add[0], add[1], add[2], add[3], ha ? 0xFFA48CFF : Theme.ACCENT);
		String addLabel = editing != null ? "Save" : "+ Add";
		g.text(font, addLabel, add[0] + (add[2] - font.width(addLabel)) / 2, add[1] + 3, 0xFF0E0E14, false);

		String island = SkyblockState.area().isEmpty() ? "this island" : SkyblockState.area();
		String hint = editing != null ? "Editing " + editing.name : "Waypoints on " + island;
		if (in(copyRect(), mx, my)) hint = "Copy this island's list";
		else if (in(pasteRect(), mx, my)) hint = "Add the ones you copied";
		List<SkyToolsConfig.Waypoint> rows = savedRows();
		int lt = listTop(), lb = listBottom();
		g.enableScissor(x0 + 1, lt, x0 + w - 1, lb);
		if (rows.isEmpty()) g.text(font, "No saved waypoints on " + island + " yet.", rowX(), lt + 6, Theme.FAINT, false);
		int y = lt + 2 - (int) scroll;
		for (SkyToolsConfig.Waypoint wp : rows) {
			if (y + ROW > lt && y < lb) {
				boolean hov = mx >= rowX() - 4 && mx < rowX() + rowW() + 4 && my >= y && my < y + ROW && my >= lt && my < lb;
				if (hov) Theme.panel(g, rowX() - 4, y, rowW() + 8, ROW - 1, Theme.ROW_HOVER);
				int[] del = rowDelete(y), share = rowShare(y), edit = rowEdit(y), dot = rowColor(y);
				if (wp == editing) Theme.outline(g, rowX() - 4, y, rowW() + 8, ROW - 1, Theme.withAlpha(Theme.ACCENT, 0xCC));
				BlockPos pos = new BlockPos(wp.x, wp.y, wp.z);
				Theme.panel(g, rowX(), y + 6, 5, 5, 0xFF000000 | wp.color);
				String dist = distance(pos);
				String coords = "  " + wp.x + ", " + wp.y + ", " + wp.z;
				String label = fit(wp.name, Math.max(20, edit[0] - 8 - font.width(dist) - (rowX() + 10) - font.width(coords)));
				g.text(font, label, rowX() + 10, y + 5, wp.hidden ? Theme.FAINT : Theme.TEXT, false);
				g.text(font, coords, rowX() + 10 + font.width(label), y + 5, Theme.FAINT, false);
				g.text(font, dist, edit[0] - 8 - font.width(dist), y + 5, Theme.MUTED, false);
				pill(g, edit, "Edit", hov && in(edit, mx, my), false);
				pill(g, share, "Share", hov && in(share, mx, my), false);
				pill(g, del, "✕", hov && in(del, mx, my), true);
				if (wp.hidden) g.fill(rowX() - 4, y, rowX() + rowW() + 4, y + ROW - 1, 0x50111118);
				if (hov) {
					if (in(del, mx, my)) hint = "Delete " + wp.name;
					else if (in(share, mx, my)) hint = "Post it in party chat";
					else if (in(edit, mx, my)) hint = wp == editing ? "Stop editing" : "Change its name or spot";
					else if (in(dot, mx, my)) hint = "Click for the next color";
					else hint = wp.hidden ? "Hidden · click to show it" : "Click to hide it";
				}
			}
			y += ROW;
		}
		g.disableScissor();
		scrollbar(g);
		return hint;
	}

	private void scrollbar(GuiGraphicsExtractor g) {
		int max = maxScroll();
		if (max <= 0) return;
		int lt = listTop(), lb = listBottom(), ch = lb - lt;
		int barH = Math.max(14, ch * ch / Math.max(1, rowCount() * ROW));
		int barY = lt + (int) ((ch - barH) * (scroll / max));
		Theme.panel(g, x0 + w - 5, barY, 3, barH, 0x50FFFFFF);
	}

	private void pill(GuiGraphicsExtractor g, int[] r, String label, boolean hover, boolean danger) {
		int hoverBg = danger ? Theme.BAD : Theme.ACCENT;
		Theme.panel(g, r[0], r[1], r[2], r[3], hover ? hoverBg : 0xFF262636);
		if (!hover) Theme.outline(g, r[0], r[1], r[2], r[3], 0x30FFFFFF);
		g.text(font, label, r[0] + (r[2] - font.width(label)) / 2 + (r[2] % 2 == 0 ? 0 : 1), r[1] + (r[3] - 8) / 2,
				hover ? 0xFF0E0E14 : Theme.TEXT, false);
	}

	private String distance(BlockPos pos) {
		if (minecraft == null || minecraft.player == null) return "—";
		return (int) minecraft.player.position().distanceTo(Vec3.atCenterOf(pos)) + "m";
	}

	private static String ago(long ms) {
		long s = Math.max(0, ms / 1000);
		if (s < 60) return s + "s ago";
		if (s < 3600) return s / 60 + "m ago";
		return s / 3600 + "h ago";
	}

	private String fit(String text, int maxW) {
		if (font.width(text) <= maxW) return text;
		return font.plainSubstrByWidth(text, Math.max(0, maxW - font.width("…"))).stripTrailing() + "…";
	}

	// ---------------------------------------------------------------- input

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
	}

	private void switchTab(int t) {
		if (t == tab) return;
		SkyToolsConfig.save();
		tab = t;
		lastTab = t;
		editing = null;
		scroll = 0;
		message = "";
		init(width, height);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if (super.mouseClicked(event, doubleClick)) return true; // edit boxes
		setFocused(null);
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		if (in(closeRect(), mx, my) || in(doneRect(), mx, my)) {
			click();
			onClose();
			return true;
		}
		for (int i = 0; i < 2; i++) {
			if (in(tabRect(i), mx, my)) {
				click();
				switchTab(i);
				return true;
			}
		}
		if (tab == 0) return clickChat(mx, my);
		return clickSaved(mx, my);
	}

	private boolean clickChat(double mx, double my) {
		if (in(clearRect(), mx, my)) {
			click();
			ChatWaypoints.clear();
			message = "Cleared all chat waypoints.";
			messageColor = Theme.MUTED;
			return true;
		}
		for (ChatWaypoints.Source s : ChatWaypoints.Source.values()) {
			if (in(sourceRect(s.ordinal()), mx, my)) {
				click();
				ChatWaypoints.setAllowed(s, !ChatWaypoints.allowed(s));
				SkyToolsConfig.save();
				return true;
			}
		}
		int lt = listTop(), lb = listBottom();
		if (my < lt || my >= lb) return false;
		int y = lt + 2 - (int) scroll;
		int right = rowX() + rowW();
		for (ChatWaypoints.Entry e : chatRows()) {
			if (my >= y && my < y + ROW) {
				click();
				if (in(new int[]{right - 14, y + 2, 14, 13}, mx, my)) {
					ChatWaypoints.remove(e.id);
				} else if (in(new int[]{right - 32, y + 2, 14, 13}, mx, my)) {
					ChatWaypoints.save(e.id);
					message = "Saved \"" + e.label() + "\" on " + (e.island.isEmpty() ? Waypoints.islandKey() : e.island) + ".";
					messageColor = Theme.GOOD;
				} else {
					ChatWaypoints.toggleHidden(e.id);
				}
				return true;
			}
			y += ROW;
		}
		return false;
	}

	private boolean clickSaved(double mx, double my) {
		if (in(hereRect(), mx, my)) {
			click();
			fillHere();
			return true;
		}
		if (in(addRect(), mx, my)) {
			click();
			addSaved();
			return true;
		}
		if (canUndo() && in(undoRect(), mx, my)) {
			click();
			deletedFrom.add(Math.min(deletedIndex, deletedFrom.size()), deleted);
			say("Brought back " + deleted.name + ".", Theme.GOOD);
			deleted = null;
			SkyToolsConfig.save();
			return true;
		}
		if (in(copyRect(), mx, my)) {
			click();
			int n = savedRows().size();
			if (n > 0) minecraft.keyboardHandler.setClipboard(Waypoints.copyText());
			say(n == 0 ? "Nothing to copy yet." : "Copied " + count(n) + ".", n == 0 ? Theme.MUTED : Theme.GOOD);
			return true;
		}
		if (in(pasteRect(), mx, my)) {
			click();
			int[] r = Waypoints.paste(minecraft.keyboardHandler.getClipboard());
			if (r[1] == 0) say("No coordinates in what you copied.", Theme.BAD);
			else if (r[0] == 0) say("You already have those.", Theme.MUTED);
			else say("Added " + count(r[0]) + ".", Theme.GOOD);
			return true;
		}
		int lt = listTop(), lb = listBottom();
		if (my < lt || my >= lb) return false;
		int y = lt + 2 - (int) scroll;
		List<SkyToolsConfig.Waypoint> rows = savedRows();
		for (int i = 0; i < rows.size(); i++) {
			if (my >= y && my < y + ROW && mx >= rowX() - 4 && mx < rowX() + rowW() + 4) {
				click();
				clickRow(rows, i, y, mx, my);
				return true;
			}
			y += ROW;
		}
		return false;
	}

	private void clickRow(List<SkyToolsConfig.Waypoint> rows, int i, int y, double mx, double my) {
		SkyToolsConfig.Waypoint wp = rows.get(i);
		if (in(rowDelete(y), mx, my)) {
			deleted = wp;
			deletedIndex = i;
			deletedFrom = rows;
			if (wp == editing) stopEditing();
			say("Deleted " + wp.name + ".", Theme.MUTED);
			Waypoints.removeAt(i);
		} else if (in(rowShare(y), mx, my)) {
			if (minecraft.getConnection() == null) return;
			minecraft.getConnection().sendCommand("pc x: " + wp.x + ", y: " + wp.y + ", z: " + wp.z + " | " + wp.name);
			say("Posted " + wp.name + " in party chat.", Theme.GOOD);
		} else if (in(rowEdit(y), mx, my)) {
			message = "";
			if (wp == editing) {
				stopEditing();
			} else {
				editing = wp;
				fillFrom(wp);
			}
		} else {
			if (in(rowColor(y), mx, my)) wp.color = nextColor(wp.color);
			else wp.hidden = !wp.hidden;
			message = "";
			SkyToolsConfig.save();
		}
	}

	private void stopEditing() {
		editing = null;
		name.setValue("");
		fillHere();
	}

	private void say(String text, int color) {
		message = text;
		messageColor = color;
	}

	private static String count(int n) {
		return n + (n == 1 ? " waypoint" : " waypoints");
	}

	/** The next color to pick from; any other color goes to the first. Public for the self-test. */
	public static int nextColor(int color) {
		for (int i = 0; i < COLORS.length; i++) if (COLORS[i] == color) return COLORS[(i + 1) % COLORS.length];
		return COLORS[0];
	}

	private void addSaved() {
		try {
			BlockPos pos = new BlockPos(Integer.parseInt(bx.getValue().trim()), Integer.parseInt(by.getValue().trim()),
					Integer.parseInt(bz.getValue().trim()));
			String n = name.getValue().trim();
			if (editing != null) {
				if (!n.isEmpty()) editing.name = n;
				editing.x = pos.getX();
				editing.y = pos.getY();
				editing.z = pos.getZ();
				SkyToolsConfig.save();
				say("Changed " + editing.name + ".", Theme.GOOD);
				stopEditing();
				return;
			}
			if (n.isEmpty()) n = Waypoints.nextName();
			Waypoints.add(n, pos, WaypointText.DEFAULT_COLOR);
			name.setValue("");
			message = "Added " + n + " on " + Waypoints.islandKey() + ".";
			messageColor = Theme.GOOD;
		} catch (NumberFormatException e) {
			message = "X, Y and Z must be whole numbers.";
			messageColor = Theme.BAD;
		}
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - dy * ROW * 2));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (tab == 1 && (event.key() == com.sbrat.compat.Keys.KEY_RETURN || event.key() == com.sbrat.compat.Keys.KEY_NUMPADENTER)
				&& (name.isFocused() || bx.isFocused() || by.isFocused() || bz.isFocused())) {
			addSaved();
			return true;
		}
		return super.keyPressed(event);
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

	// ---- self-test ----

	public void showTab(int t) {
		switchTab(t);
	}

	public int tab() {
		return tab;
	}
}
