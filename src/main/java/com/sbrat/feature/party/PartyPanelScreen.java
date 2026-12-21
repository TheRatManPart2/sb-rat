package com.sbrat.feature.party;

import com.sbrat.compat.Keys;
import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Party control panel (P): everyone in your party with an online dot and their role, buttons to transfer,
 * promote/demote or kick each one, and party-wide buttons — warp, kick offline, party / all chat, leave,
 * disband (click twice) — plus an invite box. Every button just runs the normal /party command.
 * Each member's dungeon class is shown too, with anyone sharing a class flagged (see {@link PartyClasses}).
 */
public final class PartyPanelScreen extends Screen {
	private static final int HEADER = 26, ROW = 18, PAD = 10;

	/**
	 * Button styles. One filled primary per area, quiet neutral buttons for everything else, and red only
	 * for things you can't take back. GHOST has no body until hovered (the close button).
	 */
	private enum Kind { PRIMARY, NEUTRAL, DANGER, DANGER_SOLID, GHOST }

	/** A clickable button: where it is, what it says, how it looks and what it does. */
	private record Pill(int[] rect, String label, Kind kind, boolean enabled, Runnable action) {}

	private static final int BTN_H = 16, ROW_BTN_H = 13, GAP = 4;

	/** How long the refresh icon keeps spinning when the list doesn't come back. */
	private static final long SPIN_MAX_MS = 2500;

	private final Screen parent;
	private final List<Pill> pills = new ArrayList<>();
	private EditBox invite;
	private int x0, y0, w, h;
	private double scroll;
	private String message = "";
	private int messageColor = Theme.MUTED;
	private long disbandArmedUntil;
	private long refreshAt;
	private long seenChange;
	private long seenUpdate;
	private long spinSince;
	private long spinUpdate;
	private int[] refreshRect = new int[4];
	/**
	 * Top and bottom of the scrolling member list as last drawn. A member's buttons can stick out of it while the
	 * row is half scrolled away; that hidden part must not take clicks meant for the close button or Warp.
	 */
	private int listClipTop, listClipBottom;

	public PartyPanelScreen(Screen parent) {
		super(Component.literal("Party"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 380);
		h = Math.min(height - 16, 250);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typed = invite == null ? "" : invite.getValue();
		invite = new EditBox(font, x0 + PAD + 4, y0 + h - 22, w - PAD * 2 - 66, 10, Component.literal("Invite"));
		invite.setBordered(false);
		invite.setMaxLength(16);
		invite.setTextColor(Theme.TEXT);
		invite.setHint(Component.literal("Player to invite").withStyle(ChatFormatting.DARK_GRAY));
		invite.setValue(typed);
		addRenderableWidget(invite);
		seenChange = Party.changedAt();
		Party.requestList();
	}

	private String me() {
		var p = Minecraft.getInstance().player;
		return p == null ? "" : p.getGameProfile().name();
	}

	private boolean iAmLeader() {
		for (Party.Member m : Party.members()) if (m.role() == Party.Role.LEADER) return m.name().equalsIgnoreCase(me());
		return false;
	}

	private void run(String command, String feedback) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		connection.sendCommand(command);
		message = feedback;
		messageColor = Theme.GOOD;
		refreshAt = System.currentTimeMillis() + 1200; // re-read the list after the change
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		long now = System.currentTimeMillis();
		if ((refreshAt != 0 && now >= refreshAt) || Party.changedAt() != seenChange) {
			refreshAt = 0;
			seenChange = Party.changedAt();
			Party.requestList();
		}
		pills.clear();
		boolean classes = com.sbrat.config.SkyToolsConfig.get().dungeons.dupeClassWarning;
		if (classes && Party.updatedAt() != seenUpdate) {
			seenUpdate = Party.updatedAt();
			PartyClasses.lookUpUnknown(); // only for members we don't know yet; cached
		}
		Map<String, String> classOf = classes ? PartyClasses.partyClasses() : Map.of();
		Map<String, List<String>> dupes = PartyClasses.duplicates(classOf);

		Theme.window(g, x0, y0, w, h);
		Theme.hgrad(g, x0 + 1, y0 + 1, w - 2, HEADER - 2, Theme.HEADER_FROM, Theme.HEADER_TO);
		Theme.hgrad(g, x0 + 1, y0, w - 2, 2, Theme.ACCENT, Theme.TEAL);
		Theme.accentLine(g, x0 + 1, y0 + HEADER - 1, w - 2);

		List<Party.Member> members = Party.members();
		boolean leader = iAmLeader();
		String title = Party.inParty() ? "Party · " + members.size() : "Party";
		g.text(font, Component.literal(title).withStyle(s -> s.withBold(true)), x0 + 10, y0 + 9, Theme.TEXT, false);
		String summary = classSummary(classOf, dupes);
		if (!summary.isEmpty()) {
			int sx = x0 + 10 + font.width(Component.literal(title).withStyle(s -> s.withBold(true))) + 10;
			int room = x0 + w - 21 - 62 - 8 - sx;
			if (room > 20) g.text(font, font.plainSubstrByWidth(summary, room), sx, y0 + 9, dupes.isEmpty() ? Theme.MUTED : Theme.WARN, false);
		}
		refreshRect = new int[]{x0 + w - 21 - 62, y0 + 5, 58, 16};
		pills.add(new Pill(refreshRect, "Refresh", Kind.NEUTRAL, true, () -> {
			Party.requestList();
			spinSince = System.currentTimeMillis();
			spinUpdate = Party.updatedAt();
			message = "Refreshing…";
			messageColor = Theme.MUTED;
		}));
		pills.add(new Pill(new int[]{x0 + w - 21, y0 + 5, 16, 16}, "✕", Kind.GHOST, true, this::onClose));
		if (spinSince != 0 && (Party.updatedAt() != spinUpdate || now - spinSince > SPIN_MAX_MS)) {
			boolean got = Party.updatedAt() != spinUpdate;
			spinSince = 0;
			if (message.equals("Refreshing…")) {
				message = got ? "Party list updated" : "";
				messageColor = Theme.GOOD;
			}
		}

		// members
		int listTop = y0 + HEADER + 4;
		int actionsTop = y0 + h - 68;
		int rx = x0 + PAD, rw = w - PAD * 2;
		g.enableScissor(x0 + 1, listTop, x0 + w - 1, actionsTop - 4);
		listClipTop = listTop;
		listClipBottom = actionsTop - 4;
		if (!Party.inParty()) {
			g.text(font, Party.updatedAt() == 0 ? "Loading party…" : "You're not in a party. Invite someone below.",
					rx, listTop + 6, Theme.FAINT, false);
		}
		int y = listTop - (int) scroll;
		for (Party.Member m : members) {
			boolean hov = mx >= rx - 4 && mx < rx + rw + 4 && my >= y && my < y + ROW && my >= listTop && my < actionsTop - 4;
			if (hov) Theme.soft(g, rx - 4, y, rw + 8, ROW - 1, 0x12FFFFFF);
			int dot = m.online() == null ? Theme.FAINT : m.online() ? Theme.GOOD : Theme.BAD;
			Theme.panel(g, rx - 1, y + 5, 7, 7, Theme.withAlpha(dot, 0x30)); // soft halo
			Theme.panel(g, rx, y + 6, 5, 5, dot);
			String badge = m.role() == Party.Role.LEADER ? "★ " : m.role() == Party.Role.MODERATOR ? "◆ " : "";
			int badgeColor = m.role() == Party.Role.LEADER ? 0xFFFFC857 : Theme.TEAL;
			int tx = rx + 10;
			if (!badge.isEmpty()) {
				g.text(font, badge, tx, y + 5, badgeColor, false);
				tx += font.width(badge);
			}
			String name = (m.rank().isEmpty() ? "" : "[" + m.rank() + "] ") + m.name();
			boolean isMe = m.name().equalsIgnoreCase(me());
			String shown = name + (isMe ? " (you)" : "");
			g.text(font, shown, tx, y + 5, isMe ? Theme.MUTED : Theme.TEXT, false);
			String cls = classOf.getOrDefault(m.name(), "");
			if (!cls.isEmpty()) {
				boolean dupe = dupes.containsKey(cls);
				String tag = dupe ? "⚠ " + cls : cls;
				int cx = tx + font.width(shown) + 6;
				int cw = font.width(tag) + 6;
				int color = dupe ? Theme.WARN : classColor(cls);
				Theme.panel(g, cx, y + 3, cw, 11, Theme.withAlpha(color, 0x26));
				Theme.outline(g, cx, y + 3, cw, 11, Theme.withAlpha(color, dupe ? 0xCC : 0x66));
				g.text(font, tag, cx + 3, y + 5, color, false);
			}

			// member actions only make sense for the leader; everyone else gets a clean list
			if (leader && !isMe && y + ROW > listTop && y < actionsTop - 4) {
				int bx = rx + rw;
				bx = rowPill(bx, y, "Kick", Kind.DANGER, true, () -> run("party kick " + m.name(), "Kicked " + m.name()));
				boolean mod = m.role() == Party.Role.MODERATOR;
				bx = rowPill(bx, y, mod ? "Demote" : "Promote", Kind.NEUTRAL, m.role() != Party.Role.LEADER,
						() -> run("party " + (mod ? "demote " : "promote ") + m.name(), (mod ? "Demoted " : "Promoted ") + m.name()));
				rowPill(bx, y, "Transfer", Kind.NEUTRAL, true, () -> run("party transfer " + m.name(), "Transferred the party to " + m.name()));
			}
			y += ROW;
		}
		g.disableScissor();

		// party-wide actions
		g.fill(x0 + 1, actionsTop - 2, x0 + w - 1, actionsTop - 1, Theme.LINE);
		// an even 4-column grid so every button lines up
		boolean armed = now < disbandArmedUntil;
		int cell = (rw - GAP * 3) / 4;
		int r1 = actionsTop + 2, r2 = actionsTop + 2 + BTN_H + GAP;
		actionPill(rx, r1, cell, "Warp", Kind.PRIMARY, Party.inParty(), () -> run("party warp", "Warping the party"));
		actionPill(rx + (cell + GAP), r1, cell, "Kick offline", Kind.NEUTRAL, Party.inParty() && leader, () -> run("party kickoffline", "Kicked offline members"));
		actionPill(rx + (cell + GAP) * 2, r1, cell, "Party chat", Kind.NEUTRAL, Party.inParty(), () -> run("chat p", "Switched to party chat"));
		actionPill(rx + (cell + GAP) * 3, r1, rw - (cell + GAP) * 3, "All chat", Kind.NEUTRAL, true, () -> run("chat a", "Switched to all chat"));
		actionPill(rx, r2, cell, "Leave", Kind.DANGER, Party.inParty(), () -> run("party leave", "Left the party"));
		actionPill(rx + cell + GAP, r2, cell, armed ? "Confirm disband" : "Disband", armed ? Kind.DANGER_SOLID : Kind.DANGER, Party.inParty() && leader, () -> {
			if (System.currentTimeMillis() < disbandArmedUntil) {
				disbandArmedUntil = 0;
				run("party disband", "Disbanded the party");
			} else {
				disbandArmedUntil = System.currentTimeMillis() + 3000;
				message = "Click Disband again to confirm";
				messageColor = Theme.WARN;
			}
		});
		if (!message.isEmpty()) {
			int room = rw - (cell + GAP) * 2 - 4;
			String shownMsg = font.plainSubstrByWidth(message, room);
			g.text(font, shownMsg, x0 + w - PAD - font.width(shownMsg), r2 + (BTN_H - 8) / 2, messageColor, false);
		}

		// invite
		int iy = y0 + h - 26;
		boolean focused = invite.isFocused();
		Theme.soft(g, x0 + PAD, iy, w - PAD * 2 - 58, 16, focused ? 0x1EFFFFFF : 0x10FFFFFF);
		Theme.softOutline(g, x0 + PAD, iy, w - PAD * 2 - 58, 16, focused ? Theme.withAlpha(Theme.ACCENT, 0xCC) : 0x22FFFFFF);
		if (focused) Theme.accentLine(g, x0 + PAD + 1, iy + 15, w - PAD * 2 - 60);
		pills.add(new Pill(new int[]{x0 + w - PAD - 54, iy, 54, BTN_H}, "Invite", Kind.PRIMARY, true, this::inviteTyped));

		for (Pill p : pills) {
			if (p.rect() == refreshRect) drawRefresh(g, p, mx, my, now);
			else drawPill(g, p, mx, my);
		}
		super.extractRenderState(g, mx, my, delta);
	}

	/** "⚠ 2× Mage" when classes double up, otherwise "Missing: Healer, Tank" once everyone's class is known. */
	private static String classSummary(Map<String, String> classOf, Map<String, List<String>> dupes) {
		if (classOf.size() < 2) return "";
		if (!dupes.isEmpty()) {
			List<String> parts = new ArrayList<>();
			for (var e : dupes.entrySet()) parts.add(e.getValue().size() + "× " + e.getKey());
			return "⚠ " + String.join(", ", parts);
		}
		if (classOf.containsValue("")) return "";
		List<String> missing = PartyClasses.missing(classOf.values());
		return missing.isEmpty() ? "" : "Missing: " + String.join(", ", missing);
	}

	private static int classColor(String cls) {
		return switch (cls) {
			case "Archer" -> 0xFFFFAA00;
			case "Berserk" -> 0xFFFF5555;
			case "Healer" -> 0xFFFF77CC;
			case "Mage" -> 0xFF55FFFF;
			case "Tank" -> 0xFF55CC55;
			default -> Theme.MUTED;
		};
	}

	/** Row buttons share one width so the columns line up down the list. */
	private int rowPill(int right, int y, String label, Kind kind, boolean enabled, Runnable action) {
		int pw = Math.max(font.width("Transfer"), font.width("Promote")) + 12;
		pills.add(new Pill(new int[]{right - pw, y + (ROW - ROW_BTN_H) / 2, pw, ROW_BTN_H}, label, kind, enabled, action));
		return right - pw - 3;
	}

	private void actionPill(int x, int y, int width, String label, Kind kind, boolean enabled, Runnable action) {
		pills.add(new Pill(new int[]{x, y, width, BTN_H}, label, kind, enabled, action));
	}

	/** Draws a button in its style, with its label centred. */
	private void drawPill(GuiGraphicsExtractor g, Pill p, int mx, int my) {
		int[] r = p.rect();
		boolean hov = p.enabled() && in(r, mx, my);
		int text = buttonBody(g, r, p.kind(), p.enabled(), hov);
		String label = font.plainSubstrByWidth(p.label(), r[2] - 6);
		g.text(font, label, r[0] + (r[2] - font.width(label) + 1) / 2, r[1] + (r[3] - 8) / 2 + 1, text, false);
	}

	/** Draws a button's body and returns the label color to use on it. */
	private static int buttonBody(GuiGraphicsExtractor g, int[] r, Kind kind, boolean enabled, boolean hov) {
		int x = r[0], y = r[1], bw = r[2], bh = r[3];
		if (!enabled) {
			if (kind != Kind.GHOST) {
				Theme.soft(g, x, y, bw, bh, 0x0AFFFFFF);
				Theme.softOutline(g, x, y, bw, bh, 0x10FFFFFF);
			}
			return Theme.FAINT;
		}
		switch (kind) {
			case PRIMARY -> {
				Theme.soft(g, x, y, bw, bh, hov ? Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.12f) : Theme.ACCENT);
				Theme.vgrad(g, x + 1, y + 1, bw - 2, bh - 2, 0x22FFFFFF, 0x00FFFFFF);
				Theme.softOutline(g, x, y, bw, bh, Theme.withAlpha(Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.3f), 0xCC));
				g.fill(x + 2, y + bh - 1, x + bw - 2, y + bh, 0x40000000); // a hint of depth underneath
				return 0xFFFFFFFF;
			}
			case DANGER_SOLID -> {
				Theme.soft(g, x, y, bw, bh, hov ? Theme.mix(Theme.BAD, 0xFFFFFFFF, 0.12f) : Theme.BAD);
				Theme.vgrad(g, x + 1, y + 1, bw - 2, bh - 2, 0x22FFFFFF, 0x00FFFFFF);
				g.fill(x + 2, y + bh - 1, x + bw - 2, y + bh, 0x40000000);
				return 0xFFFFFFFF;
			}
			case DANGER -> {
				Theme.soft(g, x, y, bw, bh, hov ? Theme.withAlpha(Theme.BAD, 0x38) : 0x12FFFFFF);
				Theme.softOutline(g, x, y, bw, bh, hov ? Theme.withAlpha(Theme.BAD, 0xCC) : Theme.withAlpha(Theme.BAD, 0x48));
				return hov ? 0xFFFFFFFF : Theme.mix(Theme.BAD, 0xFFFFFFFF, 0.2f);
			}
			case GHOST -> {
				if (hov) Theme.soft(g, x, y, bw, bh, Theme.withAlpha(Theme.BAD, 0x40));
				return hov ? 0xFFFFFFFF : Theme.MUTED;
			}
			default -> { // NEUTRAL
				Theme.soft(g, x, y, bw, bh, hov ? 0x26FFFFFF : 0x12FFFFFF);
				Theme.vgrad(g, x + 1, y + 1, bw - 2, bh / 2, 0x0CFFFFFF, 0x00FFFFFF);
				Theme.softOutline(g, x, y, bw, bh, hov ? 0x55FFFFFF : 0x24FFFFFF);
				return hov ? 0xFFFFFFFF : Theme.TEXT;
			}
		}
	}

	/**
	 * The refresh button: a neutral button with a circular-arrow icon in the accent color that spins while
	 * the list is being re-read.
	 */
	private void drawRefresh(GuiGraphicsExtractor g, Pill p, int mx, int my, long now) {
		int[] r = p.rect();
		boolean hov = in(r, mx, my);
		boolean spinning = spinSince != 0;
		int fg = buttonBody(g, r, Kind.NEUTRAL, true, hov || spinning);
		String icon = "↻";
		int iw = font.width(icon);
		float cx = r[0] + 6 + iw / 2f, cy = r[1] + r[3] / 2f + 0.5f;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		if (spinning) g.pose().rotate((float) ((now - spinSince) / 1000.0 * Math.PI * 2 * 1.5));
		g.text(font, icon, -iw / 2, -4, Theme.ACCENT, false);
		g.pose().popMatrix();
		String label = p.label();
		g.text(font, label, r[0] + 8 + iw + (r[2] - 10 - iw - font.width(label)) / 2, r[1] + (r[3] - 8) / 2 + 1, fg, false);
	}

	/** Whether a click lands on a part of a member-row button that the list has scrolled out of view. */
	private boolean hiddenPart(int[] r, double my) {
		boolean inList = r[1] < listClipBottom && r[1] + r[3] > listClipTop;
		return inList && (my < listClipTop || my >= listClipBottom);
	}

	private static boolean in(int[] r, double mx, double my) {
		return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
	}

	// ---------------------------------------------------------------- input

	private void inviteTyped() {
		String name = invite.getValue().trim();
		if (!name.matches("\\w{1,16}")) {
			message = "Type a player name to invite";
			messageColor = Theme.WARN;
			return;
		}
		run("party invite " + name, "Invited " + name);
		invite.setValue("");
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true; // invite box
		setFocused(null);
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		for (int i = pills.size() - 1; i >= 0; i--) {
			Pill p = pills.get(i);
			if (p.enabled() && in(p.rect(), event.x(), event.y()) && !hiddenPart(p.rect(), event.y())) {
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
				p.action().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		int visible = (y0 + h - 68 - 4) - (y0 + HEADER + 4);
		int max = Math.max(0, Party.members().size() * ROW - visible);
		scroll = Math.max(0, Math.min(max, scroll - dy * ROW));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (invite.isFocused() && (event.key() == com.sbrat.compat.Keys.KEY_RETURN || event.key() == com.sbrat.compat.Keys.KEY_NUMPADENTER)) {
			inviteTyped();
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
		minecraft.setScreenAndShow(parent);
	}
}
