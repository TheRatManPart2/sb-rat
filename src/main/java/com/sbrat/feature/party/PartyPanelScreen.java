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

	/** A clickable pill: where it is, what it says, and what it does. */
	private record Pill(int[] rect, String label, int color, boolean enabled, Runnable action) {}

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
		pills.add(new Pill(refreshRect, "Refresh", Theme.TEAL, true, () -> {
			Party.requestList();
			spinSince = System.currentTimeMillis();
			spinUpdate = Party.updatedAt();
			message = "Refreshing…";
			messageColor = Theme.MUTED;
		}));
		pills.add(new Pill(new int[]{x0 + w - 21, y0 + 5, 16, 16}, "✕", Theme.BAD, true, this::onClose));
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
		int actionsTop = y0 + h - 64;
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

			if (!isMe && y + ROW > listTop && y < actionsTop - 4) {
				int bx = rx + rw;
				bx = rowPill(bx, y, "Kick", Theme.BAD, leader, () -> run("party kick " + m.name(), "Kicked " + m.name()));
				boolean mod = m.role() == Party.Role.MODERATOR;
				bx = rowPill(bx, y, mod ? "Demote" : "Promote", Theme.TEAL, leader && m.role() != Party.Role.LEADER,
						() -> run("party " + (mod ? "demote " : "promote ") + m.name(), (mod ? "Demoted " : "Promoted ") + m.name()));
				rowPill(bx, y, "Transfer", Theme.ACCENT, leader, () -> run("party transfer " + m.name(), "Transferred the party to " + m.name()));
			}
			y += ROW;
		}
		g.disableScissor();

		// party-wide actions
		g.fill(x0 + 1, actionsTop - 2, x0 + w - 1, actionsTop - 1, Theme.LINE);
		int ax = rx;
		boolean armed = now < disbandArmedUntil;
		ax = actionPill(ax, actionsTop + 2, "Warp", Theme.ACCENT, Party.inParty(), () -> run("party warp", "Warping the party"));
		ax = actionPill(ax, actionsTop + 2, "Kick offline", Theme.TEAL, Party.inParty() && leader, () -> run("party kickoffline", "Kicked offline members"));
		ax = actionPill(ax, actionsTop + 2, "Party chat", 0xFF6C8CFF, Party.inParty(), () -> run("chat p", "Switched to party chat"));
		actionPill(ax, actionsTop + 2, "All chat", 0xFFD0D0DC, true, () -> run("chat a", "Switched to all chat"));
		ax = rx;
		ax = actionPill(ax, actionsTop + 20, "Leave", Theme.WARN, Party.inParty(), () -> run("party leave", "Left the party"));
		actionPill(ax, actionsTop + 20, armed ? "Sure? Disband" : "Disband", Theme.BAD, Party.inParty() && leader, () -> {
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
			g.text(font, message, x0 + w - PAD - font.width(message), actionsTop + 25, messageColor, false);
		}

		// invite
		int iy = y0 + h - 26;
		boolean focused = invite.isFocused();
		Theme.soft(g, x0 + PAD, iy, w - PAD * 2 - 58, 16, focused ? 0x1EFFFFFF : 0x10FFFFFF);
		Theme.softOutline(g, x0 + PAD, iy, w - PAD * 2 - 58, 16, focused ? Theme.withAlpha(Theme.ACCENT, 0xCC) : 0x22FFFFFF);
		if (focused) Theme.accentLine(g, x0 + PAD + 1, iy + 15, w - PAD * 2 - 60);
		pills.add(new Pill(new int[]{x0 + w - PAD - 54, iy, 54, 16}, "Invite", Theme.GOOD, true, this::inviteTyped));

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

	private int rowPill(int right, int y, String label, int color, boolean enabled, Runnable action) {
		int pw = font.width(label) + 10;
		pills.add(new Pill(new int[]{right - pw, y + 2, pw, ROW - 5}, label, color, enabled, action));
		return right - pw - 4;
	}

	private int actionPill(int x, int y, String label, int color, boolean enabled, Runnable action) {
		int pw = font.width(label) + 14;
		pills.add(new Pill(new int[]{x, y, pw, 15}, label, color, enabled, action));
		return x + pw + 5;
	}

	/**
	 * A pill: a glassy body tinted with its color and a light top edge; on hover it fills with its color,
	 * brighter at the top. Disabled pills go flat and grey.
	 */
	private void drawPill(GuiGraphicsExtractor g, Pill p, int mx, int my) {
		int[] r = p.rect();
		boolean hov = p.enabled() && in(r, mx, my);
		pillBody(g, r, p.color(), p.enabled(), hov);
		int text = !p.enabled() ? Theme.FAINT : hov ? 0xFF0E0E14 : Theme.mix(p.color(), 0xFFFFFFFF, 0.15f);
		g.text(font, p.label(), r[0] + (r[2] - font.width(p.label())) / 2, r[1] + (r[3] - 8) / 2, text, false);
	}

	private static void pillBody(GuiGraphicsExtractor g, int[] r, int color, boolean enabled, boolean hov) {
		if (!enabled) {
			Theme.soft(g, r[0], r[1], r[2], r[3], 0x10FFFFFF);
			Theme.softOutline(g, r[0], r[1], r[2], r[3], 0x12FFFFFF);
			return;
		}
		if (hov) {
			Theme.soft(g, r[0], r[1], r[2], r[3], color);
			Theme.vgrad(g, r[0] + 1, r[1] + 1, r[2] - 2, r[3] / 2, Theme.mix(color, 0xFFFFFFFF, 0.25f), color);
			g.fill(r[0] + 2, r[1], r[0] + r[2] - 2, r[1] + 1, 0x90FFFFFF);
		} else {
			// frosted glass with a tint of the pill's color
			Theme.soft(g, r[0], r[1], r[2], r[3], Theme.withAlpha(color, 0x1E));
			Theme.vgrad(g, r[0] + 1, r[1] + 1, r[2] - 2, r[3] / 2, 0x14FFFFFF, 0x00FFFFFF);
			Theme.softOutline(g, r[0], r[1], r[2], r[3], Theme.withAlpha(color, 0x70));
			g.fill(r[0] + 2, r[1], r[0] + r[2] - 2, r[1] + 1, 0x38FFFFFF);
		}
	}

	/**
	 * The refresh button: the theme's accent-to-second gradient, a circular-arrow icon that spins while the
	 * list is being re-read, and a "Refresh" label.
	 */
	private void drawRefresh(GuiGraphicsExtractor g, Pill p, int mx, int my, long now) {
		int[] r = p.rect();
		boolean hov = in(r, mx, my);
		boolean spinning = spinSince != 0;
		if (hov || spinning) {
			Theme.accentButton(g, r[0], r[1], r[2], r[3], hov);
		} else {
			Theme.soft(g, r[0], r[1], r[2], r[3], 0x14FFFFFF);
			Theme.hgrad(g, r[0] + 2, r[1] + 1, r[2] - 4, r[3] - 2, Theme.withAlpha(Theme.ACCENT, 0x30), Theme.withAlpha(Theme.TEAL, 0x20));
			Theme.vgrad(g, r[0] + 1, r[1] + 1, r[2] - 2, r[3] / 2, 0x16FFFFFF, 0x00FFFFFF);
			Theme.softOutline(g, r[0], r[1], r[2], r[3], Theme.withAlpha(Theme.mix(Theme.ACCENT, Theme.TEAL, 0.5f), 0x99));
			g.fill(r[0] + 2, r[1], r[0] + r[2] - 2, r[1] + 1, 0x44FFFFFF);
		}
		int fg = hov || spinning ? 0xFF0E0E14 : Theme.TEXT;
		String icon = "↻";
		int iw = font.width(icon);
		float cx = r[0] + 5 + iw / 2f, cy = r[1] + r[3] / 2f;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		if (spinning) g.pose().rotate((float) ((now - spinSince) / 1000.0 * Math.PI * 2 * 1.5));
		else if (hov) g.pose().rotate((float) (Math.sin(now / 180.0) * 0.25));
		g.text(font, icon, -iw / 2, -4, fg, false);
		g.pose().popMatrix();
		String label = p.label();
		g.text(font, label, r[0] + 7 + iw + (r[2] - 9 - iw - font.width(label)) / 2, r[1] + (r[3] - 8) / 2, fg, false);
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
		int visible = (y0 + h - 64 - 4) - (y0 + HEADER + 4);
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
