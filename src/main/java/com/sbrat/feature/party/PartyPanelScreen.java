package com.sbrat.feature.party;

import com.sbrat.compat.Keys;
import com.sbrat.core.Icon;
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
 * Party control panel (P): everyone in your party with an online mark, their role and dungeon class, buttons to
 * transfer to, promote/demote or kick each one, and party-wide buttons — warp, kick offline, party / all chat, leave,
 * disband (click twice) — plus an invite box. Every button just runs the normal /party command.
 * Anyone sharing a class is flagged (see {@link PartyClasses}).
 */
public final class PartyPanelScreen extends Screen {
	private static final int ROW = 18, PAD = 10, GAP = 4;
	private static final int BTN_H = 16, ROW_BTN_H = 13;
	/** Height of the buttons and the invite box under the list. */
	private static final int ACTIONS = 8 + (BTN_H + GAP) * 3 + PAD - GAP;
	/** Widths of a row's buttons (Transfer, Promote or Demote, Kick) and of the class column in front of them. */
	private static final int[] ROW_BTN_W = {58, 52, 32};
	private static final int CLASS_W = 50;

	/** A clickable button: where it is, what it says, how it looks and what it does. */
	private record Pill(int[] rect, String label, Ui.Kind kind, boolean enabled, Runnable action) {}

	/** How long the refresh button stays off when the list doesn't come back. */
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
	private long disbandArmedUntil;
	private long refreshAt;
	private long seenChange;
	private long seenUpdate;
	private long spinSince;
	private long spinUpdate;
	/**
	 * Top and bottom of the scrolling member list as last drawn. A member's buttons can stick out of it while the
	 * row is half scrolled away; that hidden part must not take clicks meant for the close button or Warp.
	 */
	private int listClipTop, listClipBottom;

	public PartyPanelScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Party"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 400);
		h = wantedHeight();
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		boolean first = invite == null;
		String typed = first ? "" : invite.getValue();
		int[] f = inviteRect();
		invite = new EditBox(font, f[0] + 5, f[1] + 4, f[2] - 10, 10, Component.literal("Invite"));
		invite.setMaxLength(16);
		Ui.style(invite, "Player to invite");
		invite.setValue(typed);
		addRenderableWidget(invite);
		if (!first) return;
		seenChange = Party.changedAt();
		Party.requestList();
	}

	/** Room for a normal party of five, more for a bigger one. */
	private int wantedHeight() {
		return Math.min(height - 16, Ui.HEADER + 5 + ROW * Math.max(5, Math.min(10, Party.members().size())) + 5 + ACTIONS);
	}

	private int actionsTop() { return y0 + h - ACTIONS + 8; }
	private int[] inviteRect() { return new int[]{x0 + PAD, y0 + h - PAD - BTN_H, w - PAD * 2 - GAP - cell(), BTN_H}; }
	private int listTop() { return y0 + Ui.HEADER + 5; }
	private int listBottom() { return y0 + h - ACTIONS - 5; }
	/** Four equal columns for the party-wide buttons. */
	private int cell() { return (w - PAD * 2 - GAP * 3) / 4; }

	private int maxScroll() {
		return Math.max(0, Party.members().size() * ROW - (listBottom() - listTop()));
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
		if (h != wantedHeight()) rebuildWidgets();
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
		int titleEnd = Ui.header(g, "Party", x0 + PAD, y0);
		int[] close = {x0 + w - 21, y0 + 5, 16, 16};
		int[] refresh = {close[0] - 4 - 50, y0 + 5, 50, 16};
		pills.add(new Pill(close, "", Ui.Kind.PLAIN, true, this::onClose));
		pills.add(new Pill(refresh, "Refresh", Ui.Kind.NEUTRAL, spinSince == 0, () -> {
			Party.requestList();
			spinSince = System.currentTimeMillis();
			spinUpdate = Party.updatedAt();
			message = "Refreshing…";
			messageColor = Theme.MUTED;
		}));
		// next to the title: how the classes look, else how many are here
		String summary = classSummary(classOf, dupes);
		boolean clash = !summary.isEmpty() && !dupes.isEmpty();
		if (summary.isEmpty() && Party.inParty()) summary = members.size() + (members.size() == 1 ? " player" : " players");
		Ui.text(g, Ui.fit(summary, refresh[0] - 8 - titleEnd - 8), titleEnd + 8, y0 + 9, clash ? Theme.WARN : Theme.MUTED);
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
		int rx = x0 + PAD, rw = w - PAD * 2;
		if (!Party.inParty()) {
			if (Party.updatedAt() == 0) Ui.text(g, "Loading your party…", rx, listClipTop + 6, Theme.MUTED);
			else Ui.empty(g, "You're not in a party", "Type a name below to invite someone.", rx, listClipTop + 6, rw);
		}
		g.enableScissor(x0 + 1, listClipTop, x0 + w - 1, listClipBottom);
		int y = listClipTop - (int) scroll;
		for (Party.Member m : members) {
			if (y + ROW > listClipTop && y < listClipBottom) {
				boolean hov = mx >= rx - 4 && mx < rx + rw + 4 && my >= y && my < y + ROW && my >= listClipTop && my < listClipBottom;
				if (hov) Theme.panel(g, rx - 4, y, rw + 8, ROW, Theme.ROW);
				member(g, m, rx, y, rw, leader, classOf, dupes);
			}
			y += ROW;
		}
		for (Pill p : pills) if (inList(p.rect())) draw(g, p, mx, my);
		g.disableScissor();
		Ui.scrollbar(g, x0 + w - Ui.SCROLLBAR - 1, listClipTop, listClipBottom - listClipTop, scroll, maxScroll());

		// party-wide actions, on four equal columns
		g.fill(x0 + 1, y0 + h - ACTIONS, x0 + w - 1, y0 + h - ACTIONS + 1, Theme.LINE);
		boolean in = Party.inParty(), armed = now < disbandArmedUntil;
		int r1 = actionsTop(), r2 = r1 + BTN_H + GAP;
		action(0, r1, "Warp", in ? Ui.Kind.PRIMARY : Ui.Kind.NEUTRAL, in, () -> run("party warp", "Warping the party"));
		action(1, r1, "Kick offline", Ui.Kind.NEUTRAL, in && leader, () -> run("party kickoffline", "Kicked offline members"));
		action(2, r1, "Party chat", Ui.Kind.NEUTRAL, in, () -> run("chat p", "Switched to party chat"));
		action(3, r1, "All chat", Ui.Kind.NEUTRAL, true, () -> run("chat a", "Switched to all chat"));
		action(0, r2, "Leave", Ui.Kind.DANGER, in, () -> run("party leave", "Left the party"));
		action(1, r2, armed ? "Really disband?" : "Disband", armed ? Ui.Kind.DANGER_SOLID : Ui.Kind.DANGER, in && leader, () -> {
			if (System.currentTimeMillis() < disbandArmedUntil) {
				disbandArmedUntil = 0;
				run("party disband", "Disbanded the party");
			} else {
				disbandArmedUntil = System.currentTimeMillis() + 3000;
				message = "Click again to disband the party";
				messageColor = Theme.WARN;
			}
		});
		int mw = cell() * 2 + GAP;
		String said = Ui.fit(message, mw - 4);
		Ui.left(g, said, rx + rw - font.width(said), r2, BTN_H, messageColor);

		int[] f = inviteRect();
		Ui.field(g, f[0], f[1], f[2], f[3], invite.isFocused());
		action(3, f[1], "Invite", in ? Ui.Kind.NEUTRAL : Ui.Kind.PRIMARY, true, this::inviteTyped);
		for (Pill p : pills) if (!inList(p.rect())) draw(g, p, mx, my);
		super.extractRenderState(g, mx, my, delta);
	}

	/** One member: online mark, name, role, class, and for the leader the buttons. */
	private void member(GuiGraphicsExtractor g, Party.Member m, int x, int y, int rw, boolean leader,
						Map<String, String> classOf, Map<String, List<String>> dupes) {
		boolean offline = Boolean.FALSE.equals(m.online());
		boolean isMe = m.name().equalsIgnoreCase(me());
		g.fill(x + 1, y + 6, x + 6, y + 11, m.online() == null ? Theme.EDGE : offline ? Theme.BAD : Theme.GOOD);
		int buttons = leader && !isMe ? ROW_BTN_W[0] + ROW_BTN_W[1] + ROW_BTN_W[2] + 3 * 2 + 6 : 0;
		String cls = classOf.getOrDefault(m.name(), "");
		int classX = x + rw - (leader ? ROW_BTN_W[0] + ROW_BTN_W[1] + ROW_BTN_W[2] + 3 * 2 + 6 : 0) - CLASS_W;
		if (!cls.isEmpty()) Ui.text(g, cls, classX, y + 5, dupes.containsKey(cls) ? Theme.WARN : offline ? Theme.FAINT : Theme.MUTED);

		int tx = x + 12, end = cls.isEmpty() ? x + rw - buttons - 4 : classX - 4;
		tx = word(g, m.rank().isEmpty() ? "" : "[" + m.rank() + "]", tx, y, end, Theme.FAINT);
		tx = word(g, m.name(), tx, y, end, offline ? Theme.FAINT : Theme.TEXT);
		if (isMe) tx = word(g, "(you)", tx, y, end, Theme.FAINT);
		if (m.role() == Party.Role.LEADER) word(g, "Leader", tx, y, end, Theme.GOLD);
		else if (m.role() == Party.Role.MODERATOR) word(g, "Mod", tx, y, end, Theme.MUTED);

		// member actions only make sense for the leader; everyone else gets a clean list
		if (!leader || isMe) return;
		boolean mod = m.role() == Party.Role.MODERATOR;
		int bx = x + rw - buttons + 6, by = y + (ROW - ROW_BTN_H) / 2;
		pills.add(new Pill(new int[]{bx, by, ROW_BTN_W[0], ROW_BTN_H}, "Transfer", Ui.Kind.NEUTRAL, true,
				() -> run("party transfer " + m.name(), "Transferred the party to " + m.name())));
		bx += ROW_BTN_W[0] + 3;
		pills.add(new Pill(new int[]{bx, by, ROW_BTN_W[1], ROW_BTN_H}, mod ? "Demote" : "Promote", Ui.Kind.NEUTRAL, m.role() != Party.Role.LEADER,
				() -> run("party " + (mod ? "demote " : "promote ") + m.name(), (mod ? "Demoted " : "Promoted ") + m.name())));
		bx += ROW_BTN_W[1] + 3;
		pills.add(new Pill(new int[]{bx, by, ROW_BTN_W[2], ROW_BTN_H}, "Kick", Ui.Kind.DANGER, true,
				() -> run("party kick " + m.name(), "Kicked " + m.name())));
	}

	/** Writes a word if there's room for it; returns where the next one starts. */
	private int word(GuiGraphicsExtractor g, String word, int x, int y, int end, int color) {
		if (word.isEmpty() || x + 12 > end) return x;
		String shown = Ui.fit(word, end - x);
		Ui.text(g, shown, x, y + 5, color);
		return x + font.width(shown) + 5;
	}

	/** "Same class: 2 Mage" when classes double up, otherwise "Missing: Healer, Tank" once everyone's class is known. */
	private static String classSummary(Map<String, String> classOf, Map<String, List<String>> dupes) {
		if (classOf.size() < 2) return "";
		if (!dupes.isEmpty()) {
			List<String> parts = new ArrayList<>();
			for (var e : dupes.entrySet()) parts.add(e.getValue().size() + " " + e.getKey());
			return "Same class: " + String.join(", ", parts);
		}
		if (classOf.containsValue("")) return "";
		List<String> missing = PartyClasses.missing(classOf.values());
		return missing.isEmpty() ? "" : "Missing: " + String.join(", ", missing);
	}

	/** A button in one of the four columns under the list; the last one takes the rounding. */
	private void action(int col, int y, String label, Ui.Kind kind, boolean enabled, Runnable action) {
		int x = col == 3 ? x0 + w - PAD - cell() : x0 + PAD + col * (cell() + GAP);
		pills.add(new Pill(new int[]{x, y, cell(), BTN_H}, label, kind, enabled, action));
	}

	private void draw(GuiGraphicsExtractor g, Pill p, int mx, int my) {
		boolean hov = p.enabled() && Ui.in(p.rect(), mx, my) && !hiddenPart(p.rect(), my);
		if (p.label().isEmpty()) Ui.button(g, p.rect(), Icon.CLOSE, p.kind(), p.enabled(), hov);
		else Ui.button(g, p.rect(), p.label(), p.kind(), p.enabled(), hov);
	}

	/** Whether a button belongs to a member's row (those scroll) rather than the header or the bottom. */
	private static boolean inList(int[] r) {
		return r[3] == ROW_BTN_H;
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
		scroll = Math.max(0, Math.min(maxScroll(), scroll - dy * ROW));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (invite.isFocused() && (event.key() == Keys.KEY_RETURN || event.key() == Keys.KEY_NUMPADENTER)) {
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
