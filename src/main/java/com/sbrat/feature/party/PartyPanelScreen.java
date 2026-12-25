package com.sbrat.feature.party;

import com.sbrat.compat.Keys;
import com.sbrat.core.Skins;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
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
 * Party control panel (P): a card for everyone in your party with their skin, role and dungeon class, and buttons to
 * promote/demote, transfer to or kick each one; under them an invite field and the party-wide buttons — warp, kick
 * offline, party / all chat, leave, disband (click twice). Every button just runs the normal /party command.
 * Anyone sharing a class is flagged (see {@link PartyClasses}).
 */
public final class PartyPanelScreen extends Screen {
	private static final int HEADER = 32, PAD = 12, GAP = 4;
	private static final int BTN_H = 17, CARD_BTN_H = 13;
	/** Height of a card without and with the leader's buttons. */
	private static final int CARD = 116, CARD_BUTTONS = 33;

	/** A clickable button: where it is, what it says, how it looks and what it does. */
	private record Pill(int[] rect, String label, Ui.Kind kind, boolean enabled, Runnable action) {}

	/** How long the refresh icon keeps spinning when the list doesn't come back. */
	private static final long SPIN_MAX_MS = 2500;

	private final Screen parent;
	private final List<Pill> pills = new ArrayList<>();
	private EditBox invite;
	private int x0, y0, w, h;
	private double scroll;
	private String message = "";
	private int messageColor = Theme.MUTED;
	/** The message on show and since when; it makes room for the class summary after a few seconds. */
	private String shownMessage = "";
	private long shownSince;
	/** Whether there was room made for the leader's buttons when the window was laid out. */
	private boolean leaderLayout;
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
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Party"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 476);
		w -= (w - PAD * 2 - GAP * 4) % 5; // five equal columns
		leaderLayout = iAmLeader();
		h = Math.min(height - 16, HEADER + cardH() + GAP * 3 + BTN_H * 2 + PAD);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		String typed = invite == null ? "" : invite.getValue();
		int[] f = inviteRect();
		invite = new EditBox(font, f[0] + 7, f[1] + 5, f[2] - 14, 10, Component.literal("Invite"));
		invite.setMaxLength(16);
		Ui.style(invite, "Player name");
		invite.setValue(typed);
		addRenderableWidget(invite);
		seenChange = Party.changedAt();
		Party.requestList();
	}

	/** Five equal columns for the two rows of party-wide buttons. */
	private int cell() { return (w - PAD * 2 - GAP * 4) / 5; }
	private int actionsTop() { return y0 + h - PAD - BTN_H * 2 - GAP; }
	private int[] inviteRect() { return new int[]{x0 + PAD, actionsTop(), cell() * 2 + GAP, BTN_H}; }
	private int listTop() { return y0 + HEADER; }
	private int listBottom() { return actionsTop() - GAP * 2; }

	private int cardH() { return CARD + (iAmLeader() ? CARD_BUTTONS : 0); }
	/** Five cards next to each other, fewer on a narrow window. */
	private int perRow() { return Math.max(1, Math.min(5, (w - PAD * 2 + GAP) / (80 + GAP))); }

	private int maxScroll() {
		int lines = (Party.members().size() + perRow() - 1) / perRow();
		return Math.max(0, lines * (cardH() + GAP) - GAP - (listBottom() - listTop()));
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
		if (iAmLeader() != leaderLayout) rebuildWidgets();
		if (!message.equals(shownMessage)) {
			shownMessage = message;
			shownSince = now;
		} else if (now - shownSince > 4000) message = "";
		pills.clear();
		boolean classes = com.sbrat.config.SkyToolsConfig.get().dungeons.dupeClassWarning;
		if (classes && Party.updatedAt() != seenUpdate) {
			seenUpdate = Party.updatedAt();
			PartyClasses.lookUpUnknown(); // only for members we don't know yet; cached
		}
		Map<String, String> classOf = classes ? PartyClasses.partyClasses() : Map.of();
		Map<String, List<String>> dupes = PartyClasses.duplicates(classOf);

		Theme.window(g, x0, y0, w, h);
		List<Party.Member> members = Party.members();
		boolean leader = iAmLeader();
		Ui.title(g, "Party", x0 + PAD, y0 + 11, Theme.TEXT);
		int[] close = {x0 + w - PAD - 16, y0 + 8, 16, 16};
		refreshRect = new int[]{close[0] - 4 - 50, y0 + 8, 50, 16};
		pills.add(new Pill(close, "✕", Ui.Kind.PLAIN, true, this::onClose));
		pills.add(new Pill(refreshRect, spinSince != 0 ? "…" : "Refresh", Ui.Kind.NEUTRAL, true, () -> {
			Party.requestList();
			spinSince = System.currentTimeMillis();
			spinUpdate = Party.updatedAt();
			message = "Refreshing…";
			messageColor = Theme.MUTED;
		}));
		// next to the title: what just happened, else how the classes look, else how many are here
		String summary = classSummary(classOf, dupes);
		String head = !message.isEmpty() ? message : !summary.isEmpty() ? summary : Party.inParty() ? members.size() + (members.size() == 1 ? " player" : " players") : "";
		int headColor = !message.isEmpty() ? messageColor : !summary.isEmpty() && !dupes.isEmpty() ? Theme.WARN : Theme.MUTED;
		int hx = x0 + PAD + Ui.TITLE.width("Party") + 9;
		g.text(font, Ui.fit(font, head, refreshRect[0] - 8 - hx), hx, y0 + 13, headColor, false);
		if (spinSince != 0 && (Party.updatedAt() != spinUpdate || now - spinSince > SPIN_MAX_MS)) {
			boolean got = Party.updatedAt() != spinUpdate;
			spinSince = 0;
			if (message.equals("Refreshing…")) {
				message = got ? "Party list updated" : "";
				messageColor = Theme.GOOD;
			}
		}

		// members
		listClipTop = listTop();
		listClipBottom = listBottom();
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		int rx = x0 + PAD, rw = w - PAD * 2, per = perRow(), cw = (rw - GAP * (per - 1)) / per, ch = cardH();
		if (!Party.inParty()) {
			Ui.tile(g, rx, listClipTop, rw, listClipBottom - listClipTop);
			boolean loading = Party.updatedAt() == 0;
			int cy = (listClipTop + listClipBottom) / 2;
			Ui.center(g, Ui.BOLD, loading ? "Loading party…" : "You're not in a party", rx, rw, cy - 9, Theme.TEXT);
			if (!loading) Ui.center(g, font, "Type a name below to invite someone.", rx, rw, cy + 3, Theme.MUTED);
		}
		g.enableScissor(rx, listClipTop, rx + rw, listClipBottom);
		for (int i = 0; i < members.size(); i++) {
			int cx = rx + (i % per) * (cw + GAP), cy = listClipTop + (i / per) * (ch + GAP) - (int) scroll;
			if (cy + ch < listClipTop || cy > listClipBottom) continue;
			card(g, members.get(i), cx, cy, cw, ch, leader, classOf, dupes);
		}
		for (Pill p : pills) if (inList(p.rect())) draw(g, p, mx, my);
		g.disableScissor();
		Ui.scrollbar(g, x0 + w - PAD + 4, listClipTop, listClipBottom - listClipTop, scroll, maxScroll());

		// invite, then the party-wide buttons on the same five columns
		int[] f = inviteRect();
		Ui.field(g, f[0], f[1], f[2], f[3], invite.isFocused());
		boolean in = Party.inParty(), armed = now < disbandArmedUntil;
		int r1 = f[1], r2 = r1 + BTN_H + GAP;
		action(2, r1, "Invite", Ui.Kind.PRIMARY, true, this::inviteTyped);
		action(3, r1, "Warp party", Ui.Kind.NEUTRAL, in, () -> run("party warp", "Warping the party"));
		action(4, r1, "Kick offline", Ui.Kind.NEUTRAL, in && leader, () -> run("party kickoffline", "Kicked offline members"));
		action(0, r2, "Party chat", Ui.Kind.NEUTRAL, in, () -> run("chat p", "Switched to party chat"));
		action(1, r2, "All chat", Ui.Kind.NEUTRAL, true, () -> run("chat a", "Switched to all chat"));
		action(3, r2, "Leave", Ui.Kind.DANGER, in, () -> run("party leave", "Left the party"));
		action(4, r2, armed ? "Click again" : "Disband", armed ? Ui.Kind.DANGER_SOLID : Ui.Kind.DANGER, in && leader, () -> {
			if (System.currentTimeMillis() < disbandArmedUntil) {
				disbandArmedUntil = 0;
				run("party disband", "Disbanded the party");
			} else {
				disbandArmedUntil = System.currentTimeMillis() + 3000;
				message = "Click again to disband the party";
				messageColor = Theme.WARN;
			}
		});
		for (Pill p : pills) if (!inList(p.rect())) draw(g, p, mx, my);
		super.extractRenderState(g, mx, my, delta);
	}

	/** One member: skin, name, role, class, and for the leader the buttons. */
	private void card(GuiGraphicsExtractor g, Party.Member m, int x, int y, int cw, int ch, boolean leader,
					  Map<String, String> classOf, Map<String, List<String>> dupes) {
		boolean offline = Boolean.FALSE.equals(m.online());
		boolean isMe = m.name().equalsIgnoreCase(me());
		Theme.soft(g, x, y, cw, ch, offline ? Theme.TILE_OFF : Theme.TILE);
		Skins.front(g, Skins.of(m.name()), x + (cw - 32) / 2, y + 9, 2, offline ? 0xFF66707F : 0xFFFFFFFF);
		int ty = y + 79;
		Ui.center(g, Ui.BOLD, Ui.fit(Ui.BOLD, m.name(), cw - 8), x, cw, ty, offline ? Theme.FAINT : Theme.TEXT);
		String role = offline ? "Offline" : m.role() == Party.Role.LEADER ? "Leader" : m.role() == Party.Role.MODERATOR ? "Moderator" : "Member";
		if (isMe) role += " (you)";
		int roleColor = offline ? Theme.FAINT : m.role() == Party.Role.LEADER ? Theme.GOLD : Theme.MUTED;
		Ui.center(g, font, role, x, cw, ty + 11, roleColor);
		String cls = classOf.getOrDefault(m.name(), "");
		if (!cls.isEmpty()) {
			boolean dupe = dupes.containsKey(cls);
			Ui.center(g, dupe ? Ui.BOLD : font, dupe ? "⚠ " + cls : cls, x, cw, ty + 21, dupe ? Theme.WARN : offline ? Theme.FAINT : Theme.MUTED);
		}
		// member actions only make sense for the leader; everyone else gets a clean card
		if (!leader || isMe) return;
		boolean mod = m.role() == Party.Role.MODERATOR;
		int bw = cw - 12, by = y + ch - 6 - CARD_BTN_H * 2 - 3, half = (bw - 3) / 2;
		pills.add(new Pill(new int[]{x + 6, by, bw, CARD_BTN_H}, mod ? "Demote" : "Promote", Ui.Kind.NEUTRAL, m.role() != Party.Role.LEADER,
				() -> run("party " + (mod ? "demote " : "promote ") + m.name(), (mod ? "Demoted " : "Promoted ") + m.name())));
		pills.add(new Pill(new int[]{x + 6, by + CARD_BTN_H + 3, bw - half - 3, CARD_BTN_H}, "Transfer", Ui.Kind.NEUTRAL, true,
				() -> run("party transfer " + m.name(), "Transferred the party to " + m.name())));
		pills.add(new Pill(new int[]{x + 6 + bw - half, by + CARD_BTN_H + 3, half, CARD_BTN_H}, "Kick", Ui.Kind.DANGER, true,
				() -> run("party kick " + m.name(), "Kicked " + m.name())));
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

	/** A party-wide button in one of the five columns; the last one takes the rounding. */
	private void action(int col, int y, String label, Ui.Kind kind, boolean enabled, Runnable action) {
		int x = x0 + PAD + col * (cell() + GAP);
		pills.add(new Pill(new int[]{x, y, col == 4 ? x0 + w - PAD - x : cell(), BTN_H}, label, kind, enabled, action));
	}

	private void draw(GuiGraphicsExtractor g, Pill p, int mx, int my) {
		boolean small = p.rect()[3] == CARD_BTN_H;
		boolean hov = p.enabled() && Ui.in(p.rect(), mx, my) && !hiddenPart(p.rect(), my);
		Ui.button(g, small ? Ui.SMALL : Ui.BOLD, p.rect(), p.label(), p.kind(), p.enabled(), hov);
	}

	/** Whether a button belongs to a member card (those scroll) rather than the header or the bottom rows. */
	private static boolean inList(int[] r) {
		return r[3] == CARD_BTN_H;
	}

	/** Whether a click lands on a part of a member-row button that the list has scrolled out of view. */
	private boolean hiddenPart(int[] r, double my) {
		return inList(r) && (my < listClipTop || my >= listClipBottom);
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
			if (p.enabled() && Ui.in(p.rect(), event.x(), event.y()) && !hiddenPart(p.rect(), event.y())) {
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
				p.action().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - dy * 30));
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
