package com.sbrat.feature.party;

import com.sbrat.compat.Keys;
import com.sbrat.core.Icon;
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
 * transfer to, promote/demote or kick each one; under them an invite box and the party-wide buttons — warp, kick
 * offline, party / all chat, leave, disband (click twice). Every button just runs the normal /party command.
 * Anyone sharing a class is flagged (see {@link PartyClasses}).
 */
public final class PartyPanelScreen extends Screen {
	private static final int PAD = 10, GAP = 4;
	private static final int BTN_H = 16, CARD_BTN_H = 13;
	/** Height of the invite box and the buttons under the cards. */
	private static final int ACTIONS = 8 + BTN_H * 2 + GAP + PAD;
	/** Height of a card, what the leader's buttons add to it, and the narrowest one its texts and buttons fit in. */
	private static final int CARD = 116, CARD_BUTTONS = 32, CARD_MIN_W = 85;
	/** Skin pixels are drawn this big; a skin is 16×32 of them. */
	private static final int SKIN_SCALE = 2;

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
	 * card is half scrolled away; that hidden part must not take clicks meant for the close button or Warp.
	 */
	private int listClipTop, listClipBottom;

	public PartyPanelScreen(Screen parent) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Party"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 500);
		h = wantedHeight();
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		boolean first = invite == null;
		String typed = first ? "" : invite.getValue();
		int[] f = inviteRect();
		invite = new EditBox(font, f[0] + 5, f[1] + 4, f[2] - 10, 10, Component.literal("Invite"));
		invite.setMaxLength(16);
		Ui.style(invite, "Player name");
		invite.setValue(typed);
		addRenderableWidget(invite);
		if (!first) return;
		seenChange = Party.changedAt();
		Party.requestList();
	}

	/** Room for one line of cards, two for a party that doesn't fit on one. */
	private int wantedHeight() {
		int lines = Math.max(1, Math.min(2, lines()));
		return Math.min(height - 16, Ui.HEADER + 6 + lines * (cardH() + GAP) - GAP + 6 + ACTIONS);
	}

	private int actionsTop() { return y0 + h - ACTIONS + 8; }
	private int[] inviteRect() { return new int[]{x0 + PAD, actionsTop(), column(2, 5)[0] - GAP - x0 - PAD, BTN_H}; }
	private int listTop() { return y0 + Ui.HEADER + 6; }
	private int listBottom() { return y0 + h - ACTIONS - 6; }
	/** Left and width of one of {@code of} equal columns. The cards and, on five, the invite box and buttons use them. */
	private int[] column(int i, int of) {
		int all = w - PAD * 2 + GAP, left = i * all / of;
		return new int[]{x0 + PAD + left, (i + 1) * all / of - left - GAP};
	}

	private int cardH() { return CARD + (iAmLeader() ? CARD_BUTTONS : 0); }
	/** Five cards next to each other, fewer on a narrow window. */
	private int perLine() { return Math.max(1, Math.min(5, (w - PAD * 2 + GAP) / (CARD_MIN_W + GAP))); }
	private int lines() { return (Party.members().size() + perLine() - 1) / perLine(); }

	private int maxScroll() {
		return Math.max(0, lines() * (cardH() + GAP) - GAP - (listBottom() - listTop()));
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
		// next to the title: what just happened, else how the classes look, else how many are here
		String head = message;
		int headColor = messageColor;
		if (head.isEmpty()) {
			head = classSummary(classOf, dupes);
			headColor = !head.isEmpty() && !dupes.isEmpty() ? Theme.WARN : Theme.MUTED;
			if (head.isEmpty() && Party.inParty()) head = members.size() + (members.size() == 1 ? " player" : " players");
		}
		Ui.text(g, Ui.fit(head, refresh[0] - 8 - titleEnd - 8), titleEnd + 8, y0 + 9, headColor);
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
		int rx = x0 + PAD, rw = w - PAD * 2, per = perLine(), ch = cardH();
		if (!Party.inParty()) {
			if (Party.updatedAt() == 0) Ui.text(g, "Loading your party…", rx, listClipTop + 6, Theme.MUTED);
			else Ui.empty(g, "You're not in a party", "Type a name below to invite someone.", rx, listClipTop + 6, rw);
		}
		g.enableScissor(x0 + 1, listClipTop, x0 + w - 1, listClipBottom);
		for (int i = 0; i < members.size(); i++) {
			int col = i % per, y = listClipTop + i / per * (ch + GAP) - (int) scroll;
			if (y + ch <= listClipTop || y >= listClipBottom) continue;
			int[] c = column(col, per);
			card(g, members.get(i), c[0], y, c[1], ch, leader, classOf, dupes);
			// the rank, and the whole name if it was cut, when you point at the skin or the name
			Party.Member m = members.get(i);
			if (mx >= c[0] && mx < c[0] + c[1] && my >= Math.max(y, listClipTop) && my < Math.min(y + 90, listClipBottom))
				g.setTooltipForNextFrame(font, Component.literal(m.rank().isEmpty() ? m.name() : "[" + m.rank() + "] " + m.name()), mx, my);
		}
		for (Pill p : pills) if (inList(p.rect())) draw(g, p, mx, my);
		g.disableScissor();
		Ui.scrollbar(g, x0 + w - Ui.SCROLLBAR - 1, listClipTop, listClipBottom - listClipTop, scroll, maxScroll());

		// the invite box and the party-wide buttons
		g.fill(x0 + 1, y0 + h - ACTIONS, x0 + w - 1, y0 + h - ACTIONS + 1, Theme.LINE);
		int[] f = inviteRect();
		Ui.field(g, f[0], f[1], f[2], f[3], invite.isFocused());
		boolean in = Party.inParty(), armed = now < disbandArmedUntil;
		int r1 = actionsTop(), r2 = r1 + BTN_H + GAP;
		action(2, r1, "Invite", in ? Ui.Kind.NEUTRAL : Ui.Kind.PRIMARY, true, this::inviteTyped);
		action(3, r1, "Warp", in ? Ui.Kind.PRIMARY : Ui.Kind.NEUTRAL, in, () -> run("party warp", "Warping the party"));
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
		Theme.panel(g, x, y, cw, ch, Theme.SIDE);
		Theme.panel(g, x, y, cw, 76, Theme.ROW_HOVER); // lighter behind the skin, so dark skins show up too
		Theme.outline(g, x, y, cw, ch, Theme.LINE);
		Skins.front(g, Skins.of(m.name()), x + (cw - 16 * SKIN_SCALE) / 2, y + 7, SKIN_SCALE, offline ? 0xFF777777 : 0xFFFFFFFF);

		int ty = y + 81;
		line(g, m.name(), x, ty, cw, offline ? Theme.FAINT : Theme.TEXT);
		String role = switch (m.role()) {
			case LEADER -> "Leader";
			case MODERATOR -> "Mod";
			case MEMBER -> "Member";
		};
		if (offline) role = m.role() == Party.Role.MEMBER ? "Offline" : role + ", offline";
		else if (isMe) role += " (you)";
		line(g, role, x, ty + 11, cw, offline ? Theme.BAD : m.role() == Party.Role.LEADER ? Theme.GOLD : Theme.MUTED);
		String cls = classOf.getOrDefault(m.name(), "");
		line(g, cls, x, ty + 21, cw, dupes.containsKey(cls) ? Theme.WARN : offline ? Theme.FAINT : Theme.MUTED);

		// member actions only make sense for the leader; everyone else gets a clean card
		if (!leader || isMe) return;
		boolean mod = m.role() == Party.Role.MODERATOR;
		int bx = x + 4, bw = cw - 8, by = y + ch - 4 - CARD_BTN_H * 2 - 3, kick = 26;
		pills.add(new Pill(new int[]{bx, by, bw, CARD_BTN_H}, "Transfer", Ui.Kind.NEUTRAL, true,
				() -> run("party transfer " + m.name(), "Transferred the party to " + m.name())));
		by += CARD_BTN_H + 3;
		pills.add(new Pill(new int[]{bx, by, bw - kick - 3, CARD_BTN_H}, mod ? "Demote" : "Promote", Ui.Kind.NEUTRAL, m.role() != Party.Role.LEADER,
				() -> run("party " + (mod ? "demote " : "promote ") + m.name(), (mod ? "Demoted " : "Promoted ") + m.name())));
		pills.add(new Pill(new int[]{bx + bw - kick, by, kick, CARD_BTN_H}, "Kick", Ui.Kind.DANGER, true,
				() -> run("party kick " + m.name(), "Kicked " + m.name())));
	}

	/** A line of text in the middle of a card. */
	private void line(GuiGraphicsExtractor g, String text, int x, int y, int cw, int color) {
		String shown = Ui.fit(text, cw - 6);
		Ui.text(g, shown, x + (cw - font.width(shown) + 1) / 2, y, color);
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

	/** A button in one of the five columns under the cards. */
	private void action(int col, int y, String label, Ui.Kind kind, boolean enabled, Runnable action) {
		int[] c = column(col, 5);
		pills.add(new Pill(new int[]{c[0], y, c[1], BTN_H}, label, kind, enabled, action));
	}

	private void draw(GuiGraphicsExtractor g, Pill p, int mx, int my) {
		boolean hov = p.enabled() && Ui.in(p.rect(), mx, my) && !hiddenPart(p.rect(), my);
		if (p.label().isEmpty()) Ui.button(g, p.rect(), Icon.CLOSE, p.kind(), p.enabled(), hov);
		else Ui.button(g, p.rect(), p.label(), p.kind(), p.enabled(), hov);
	}

	/** Whether a button belongs to a member's card (those scroll) rather than the header or the bottom. */
	private static boolean inList(int[] r) {
		return r[3] == CARD_BTN_H;
	}

	/** Whether a click lands on a part of a member button that the list has scrolled out of view. */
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
