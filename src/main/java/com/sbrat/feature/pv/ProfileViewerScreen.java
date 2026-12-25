package com.sbrat.feature.pv;

import com.sbrat.compat.Keys;
import com.sbrat.SkyTools;
import com.sbrat.core.Icon;
import com.sbrat.core.Shapes;
import com.sbrat.core.Skins;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** In-game profile viewer: /pv [player]. */
public class ProfileViewerScreen extends Screen {
	private enum Tab {
		OVERVIEW("Overview", Icon.PERSON), SKILLS("Skills", Icon.BARS), DUNGEONS("Dungeons", Icon.GATE), SLAYERS("Slayers", Icon.SWORDS),
		INVENTORY("Inventory", Icon.SLOT), ENDER_CHEST("Ender Chest", Icon.CHEST), BACKPACKS("Backpacks", Icon.SACK),
		WARDROBE("Wardrobe", Icon.HELMET), ACCESSORIES("Accessories", Icon.RING), PETS("Pets", Icon.PAW), VAULT("Vault", Icon.LOCK);

		final String label;
		final Icon icon;

		Tab(String label, Icon icon) {
			this.label = label;
			this.icon = icon;
		}
	}

	private static final int HEADER = 32, PAD = 12, GAP = 4, SLOT = 18;
	/** The two columns of page tiles, and the card with the player's skin next to them. */
	private static final int NAV_W = 52, NAV = NAV_W * 2 + GAP, CARD = 100;
	/** Pets on a page. */
	private static final int PETS = 32;
	private static final Map<String, String> SLAYER_NAMES = Map.of("zombie", "Revenant Horror", "spider", "Tarantula Broodfather",
			"wolf", "Sven Packmaster", "enderman", "Voidgloom Seraph", "blaze", "Inferno Demonlord", "vampire", "Riftstalker Bloodfiend");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ROOT);

	private final String requestedName;
	private ProfileApi.Result result;
	private String error;
	private int profileIndex;
	private Tab tab = Tab.OVERVIEW;
	private int page;
	private int backpack = -1;
	private final Map<List<CompoundTag>, List<ItemStack>> stackCache = new IdentityHashMap<>();

	private int x0, y0, w, h;
	/** Where the buttons in the header start. */
	private int headerEnd;

	/** Self-test only: show already-parsed data without any network request. */
	public static ProfileViewerScreen preloaded(ProfileApi.Result r) {
		ProfileViewerScreen s = new ProfileViewerScreen(r.name(), false);
		s.result = r;
		return s;
	}

	/** Self-test only. */
	public void showTab(int index) {
		tab = Tab.values()[index % Tab.values().length];
		page = 0;
		rebuildWidgets();
	}

	public static int tabCount() {
		return Tab.values().length;
	}

	public ProfileViewerScreen(String playerName) {
		this(playerName, true);
	}

	private ProfileViewerScreen(String playerName, boolean fetch) {
		super(Minecraft.getInstance(), Ui.FONT, Component.literal("Profile viewer"));
		this.requestedName = playerName;
		if (!fetch) return;
		ProfileApi.load(playerName).whenComplete((r, e) -> Minecraft.getInstance().execute(() -> {
			if (e != null) {
				Throwable cause = e.getCause() != null ? e.getCause() : e;
				error = cause.getMessage() == null ? cause.toString() : cause.getMessage();
				SkyTools.LOGGER.info("Profile viewer: {}", error.startsWith("NO_BACKEND") ? "backend not configured" : error);
			} else {
				result = r;
				profileIndex = 0;
				for (int i = 0; i < r.profiles().size(); i++) if (r.profiles().get(i).selected) profileIndex = i;
				if (r.profiles().isEmpty()) error = r.name() + " has no SkyBlock profiles.";
			}
			rebuildWidgets();
		}));
	}

	private ProfileData profile() {
		return result == null || result.profiles().isEmpty() ? null : result.profiles().get(profileIndex);
	}

	private static String pathPart(String s) {
		return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
	}

	private String displayName() {
		return result != null ? result.name() : requestedName;
	}

	@Override
	protected void init() {
		w = Math.min(width - 16, 576);
		h = Math.min(height - 16, 290);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		stackCache.clear();

		int right = x0 + w - PAD;
		headerEnd = right - 20 - 56;
		addRenderableWidget(Ui.button(Component.literal("✕"), right - 16, y0 + 8, 16, 16, Ui.Kind.PLAIN, b -> onClose()));
		addRenderableWidget(Ui.button(Component.literal("SkyCrypt"), right - 20 - 56, y0 + 8, 56, 16, Ui.Kind.NEUTRAL, b -> {
			// Both parts come from outside (what you typed, Hypixel's profile name), so encode them for the URL.
			String url = "https://sky.shiiyu.moe/stats/" + pathPart(displayName())
					+ (profile() != null ? "/" + pathPart(profile().cuteName) : "");
			ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url));
		}));

		ProfileData p = profile();
		if (p == null) return;

		if (result.profiles().size() > 1) {
			String label = "Profile: " + p.cuteName;
			int bw = Ui.BOLD.width(label) + 14;
			headerEnd = right - 80 - bw;
			addRenderableWidget(Ui.button(Component.literal(label), right - 80 - bw, y0 + 8, bw, 16, Ui.Kind.NEUTRAL, b -> {
				profileIndex = (profileIndex + 1) % result.profiles().size();
				page = 0;
				backpack = -1;
				rebuildWidgets();
			}));
		}

		int pages = pageCount(p);
		if (pages > 1) {
			int by = y0 + 8 + HEADER, bx = right - 9;
			addRenderableWidget(Ui.button(Component.literal("‹"), bx - 76, by, 14, 14, Ui.Kind.NEUTRAL, b -> {
				page = (page + pages - 1) % pages;
				rebuildWidgets();
			}));
			addRenderableWidget(Ui.button(Component.literal("›"), bx - 14, by, 14, 14, Ui.Kind.NEUTRAL, b -> {
				page = (page + 1) % pages;
				rebuildWidgets();
			}));
		}
	}

	/** A page's tile on the left; the last one is as wide as both columns. */
	private int[] tabRect(int i) {
		int n = Tab.values().length, lines = (n + 1) / 2;
		int th = (h - HEADER - PAD + GAP) / lines - GAP;
		return new int[]{x0 + PAD + (i % 2) * (NAV_W + GAP), y0 + HEADER + (i / 2) * (th + GAP), i == n - 1 && n % 2 == 1 ? NAV : NAV_W, th};
	}

	/** The card with the skin is left out on a small window. */
	private boolean showCard() {
		return w >= 430;
	}

	private int pageCount(ProfileData p) {
		return switch (tab) {
			case ENDER_CHEST -> Math.max(1, (p.enderChest.size() + 44) / 45);
			case WARDROBE -> Math.max(1, (p.wardrobe.size() + 35) / 36);
			case ACCESSORIES -> Math.max(1, (p.accessories.size() + 44) / 45);
			case VAULT -> Math.max(1, (p.vault.size() + 44) / 45);
			case PETS -> Math.max(1, (p.pets.size() + PETS - 1) / PETS);
			default -> 1;
		};
	}

	// ---- drawing ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);
		Theme.window(g, x0, y0, w, h);
		if (profile() != null && error == null) { // under the page buttons, which are widgets
			int cx = contentX();
			if (!ownTiles()) Ui.tile(g, cx, y0 + HEADER, contentW(), contentH());
		}
	}

	/** Pages that lay out several tiles themselves; the others get one big one. */
	private boolean ownTiles() {
		return tab == Tab.OVERVIEW || tab == Tab.DUNGEONS || tab == Tab.SKILLS || tab == Tab.SLAYERS;
	}

	private int contentX() { return x0 + PAD + NAV + 10 + (showCard() ? CARD + GAP : 0); }
	private int contentW() { return x0 + w - PAD - contentX(); }
	private int contentH() { return h - HEADER - PAD; }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		Ui.header(g, displayName(), x0 + PAD, y0, headerEnd - x0 - PAD - 8);
		if (error != null) {
			drawError(g);
			return;
		}
		ProfileData p = profile();
		if (p == null) {
			Ui.tile(g, x0 + PAD, y0 + HEADER, w - PAD * 2, contentH());
			Ui.center(g, Ui.BOLD, "Loading " + requestedName + "…", x0, w, y0 + HEADER + contentH() / 2 - 4, Theme.TEXT);
			return;
		}
		for (Tab t : Tab.values()) {
			int[] r = tabRect(t.ordinal());
			boolean on = t == tab;
			Theme.soft(g, r[0], r[1], r[2], r[3], on ? Theme.ACCENT : Ui.in(r, mouseX, mouseY) ? Theme.BUTTON : Theme.TILE);
			Font f = (on ? Ui.BOLD : Ui.FONT).width(t.label) > r[2] - 4 ? Ui.SMALL : on ? Ui.BOLD : Ui.FONT;
			Ui.nav(g, t.icon, f, t.label, r, on);
		}
		if (showCard()) card(g, p, x0 + PAD + NAV + 10, y0 + HEADER, CARD, contentH());
		int cx = contentX(), cy = y0 + HEADER, cw = contentW(), ch = contentH();
		if (pageCount(p) > 1) Ui.center(g, font, (page + 1) + " / " + pageCount(p), x0 + w - PAD - 9 - 62, 48, cy + 11, Theme.MUTED);
		switch (tab) {
			case OVERVIEW -> overview(g, p, cx, cy, cw, ch, mouseX, mouseY);
			case SKILLS -> skills(g, p, cx, cy, cw, ch);
			case DUNGEONS -> dungeons(g, p, cx, cy, cw, ch);
			case SLAYERS -> slayers(g, p, cx, cy, cw, ch);
			case INVENTORY -> inventory(g, p, cx + 10, cy + 9, mouseX, mouseY);
			case ENDER_CHEST -> paged(g, p.enderChest, 45, cx + 10, cy + 9, mouseX, mouseY, "Ender chest");
			case BACKPACKS -> backpacks(g, p, cx + 10, cy + 9, mouseX, mouseY);
			case WARDROBE -> wardrobe(g, p, cx + 10, cy + 9, mouseX, mouseY);
			case ACCESSORIES -> {
				String mp = p.magicalPower >= 0 ? " · " + Numbers.full(p.magicalPower) + " power" : "";
				paged(g, p.accessories, 45, cx + 10, cy + 9, mouseX, mouseY, "Accessory bag" + mp);
			}
			case PETS -> pets(g, p, cx + 10, cy + 9, cw - 20);
			case VAULT -> paged(g, p.vault, 45, cx + 10, cy + 9, mouseX, mouseY, "Personal vault");
		}
	}

	private void drawError(GuiGraphicsExtractor g) {
		int x = x0 + PAD + 10, y = y0 + HEADER + 10, tw = w - PAD * 2 - 20;
		Ui.tile(g, x0 + PAD, y0 + HEADER, w - PAD * 2, contentH());
		if (error.startsWith("NO_BACKEND")) {
			g.text(Ui.BOLD, "The profile viewer isn't set up on this build yet", x, y, Theme.GOLD, false);
			String[] lines = {
					"It reads profiles through SB-Rat's own server so that no API key ever ships inside the mod (Hypixel's rules).",
					"Mod owner: deploy the backend in backend/ (see its README), then put its URL into Backend.DEFAULT_URL before building, or run /sbrat pvbackend <url> to test it now.",
					"Until then, the SkyCrypt button opens the website version."};
			y += 15;
			for (String l : lines) {
				for (String part : Ui.wrap(font, l, tw, 6)) {
					g.text(font, part, x, y, Theme.MUTED, false);
					y += 11;
				}
				y += 5;
			}
			return;
		}
		g.text(Ui.BOLD, "Couldn't show this profile", x, y, Theme.BAD, false);
		y += 15;
		for (String l : Ui.wrap(font, error, tw, 10)) {
			g.text(font, l, x, y, Theme.MUTED, false);
			y += 11;
		}
	}

	/** The player's skin with the numbers people look for first. */
	private void card(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int ch) {
		Ui.tile(g, x, y, cw, ch);
		int lines = 6, room = ch - 18 - lines * 13;
		int scale = Math.max(1, Math.min(4, room / 32));
		Skins.front(g, Skins.of(displayName()), x + (cw - 16 * scale) / 2, y + 9 + Math.max(0, (room - 32 * scale) / 2), scale, 0xFFFFFFFF);
		int ty = y + ch - 6 - lines * 13;
		int lw = cw - 20;
		Ui.pair(g, "Level", String.valueOf((int) (p.skyblockXp / 100)), x + 10, lw, ty, Theme.TEXT);
		Ui.pair(g, "Skills", String.format(Locale.ROOT, "%.1f", p.skillAverage()), x + 10, lw, ty += 13, Theme.TEXT);
		Ui.pair(g, "Catacombs", String.valueOf(Leveling.catacombs(p.catacombsXp).level()), x + 10, lw, ty += 13, Theme.TEXT);
		Ui.pair(g, "Class", p.selectedClass.isEmpty() ? "–" : ProfileData.prettyName(p.selectedClass), x + 10, lw, ty += 13, Theme.TEXT);
		Ui.pair(g, "Purse", Numbers.coins(p.purse), x + 10, lw, ty += 13, Theme.GOLD);
		Ui.pair(g, "Bank", Double.isNaN(p.bank) ? "hidden" : Numbers.coins(p.bank), x + 10, lw, ty + 13, Double.isNaN(p.bank) ? Theme.FAINT : Theme.GOLD);
	}

	private void overview(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int ch, int mx, int my) {
		String mode = switch (p.gameMode) {
			case "ironman" -> "Ironman";
			case "island" -> "Stranded";
			case "bingo" -> "Bingo";
			default -> "";
		};
		// net worth across the top
		int topH = 50;
		Ui.tile(g, x, y, cw, topH);
		g.text(Ui.BOLD, "Net worth", x + 10, y + 8, Theme.TEXT, false);
		if (p.apiInventoryEnabled) {
			Ui.title(g, Numbers.coins(p.estimatedNetWorth()), x + 10, y + 23, Theme.GOLD);
			int px = x + cw - 10, lw = Math.min(110, cw / 2 - 14);
			Ui.pair(g, "Items", Numbers.coins(p.itemsValue()), px - lw, lw, y + 8, Theme.TEXT);
			Ui.pair(g, "Sacks", Numbers.coins(p.sacksValue()), px - lw, lw, y + 21, Theme.TEXT);
			Ui.pair(g, "Pets", Numbers.coins(p.petsValue()), px - lw, lw, y + 34, Theme.TEXT);
		} else {
			g.text(font, Ui.fit(font, "Their inventory API is turned off, so it can't be worked out.", cw - 20), x + 10, y + 24, Theme.MUTED, false);
		}
		// what they're wearing on the right, everything else on the left
		int ay = y + topH + GAP, ah = ch - topH - GAP;
		int wearW = SLOT * 2 - 1 + 20, infoW = cw - wearW - GAP;
		int glance = 3 * 17 + 13, factsH = ah - glance - GAP;
		boolean room = factsH >= 100;
		if (room) levels(g, p, x, ay + factsH + GAP, infoW, glance, mx, my);
		else factsH = ah;
		Ui.tile(g, x, ay, infoW, factsH);
		int lx = x + 10, lw = infoW - 20, ly = ay + 9, step = Math.min(15, (factsH - 24) / (p.memberCount > 1 ? 7 : 6));
		Ui.pair(g, "Profile", p.cuteName + (mode.isEmpty() ? "" : " · " + mode), lx, lw, ly, Theme.TEXT);
		if (p.memberCount > 1) Ui.pair(g, "Members", String.valueOf(p.memberCount), lx, lw, ly += step, Theme.TEXT);
		ly += step;
		g.text(font, "Level " + (int) (p.skyblockXp / 100), lx, ly, Theme.MUTED, false);
		Ui.right(g, Ui.BOLD, (int) (p.skyblockXp % 100) + " / 100", lx + lw, ly, Theme.TEXT);
		Ui.bar(g, lx, ly + 11, lw, 4, (p.skyblockXp % 100) / 100, Theme.ACCENT);
		ly += 7;
		if (p.magicalPower >= 0) Ui.pair(g, "Magical power", Numbers.full(p.magicalPower)
				+ (p.selectedPower.isEmpty() ? "" : " · " + ProfileData.prettyName(p.selectedPower)), lx, lw, ly += step, Theme.TEXT);
		Ui.pair(g, "Fairy souls", String.valueOf(p.fairySouls), lx, lw, ly += step, Theme.TEXT);
		if (p.secrets >= 0) Ui.pair(g, "Dungeon secrets", Numbers.full(p.secrets), lx, lw, ly += step, Theme.TEXT);
		if (p.firstJoin > 0) Ui.pair(g, "Joined", DATE.format(Instant.ofEpochMilli(p.firstJoin).atZone(ZoneId.systemDefault())), lx, lw, ly + step, Theme.TEXT);

		int wx = x + infoW + GAP;
		Ui.tile(g, wx, ay, wearW, ah);
		Ui.center(g, Ui.BOLD, "Wearing", wx, wearW, ay + 8, Theme.TEXT);
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor); // API order is boots → helmet
		slots(g, armor, wx + 10, ay + 21, 1, 4, mx, my, -1);
		slots(g, stacks(p.equipment), wx + 10 + SLOT, ay + 21, 1, 4, mx, my, -1);
	}

	/** Every skill and slayer level at a glance; hover one for its name. */
	private void levels(GuiGraphicsExtractor g, ProfileData p, int x, int y, int tw, int th, int mx, int my) {
		Ui.tile(g, x, y, tw, th);
		int label = 48, cell = (tw - 20 - label) / 6, ry = y + (th - 3 * 17) / 2;
		Ui.left(g, Ui.BOLD, "Skills", x + 10, ry, 17, Theme.TEXT);
		Ui.left(g, Ui.BOLD, "Slayers", x + 10, ry + 34, 17, Theme.TEXT);
		int i = 0;
		for (String key : ProfileData.SKILL_ORDER) {
			if (i == 12) break;
			level(g, Icon.skill(key), ProfileData.prettyName(key), Leveling.skill(key, p.skillXp.getOrDefault(key, 0.0)),
					x + 10 + label + i % 6 * cell, ry + i / 6 * 17, cell, mx, my);
			i++;
		}
		i = 0;
		for (String boss : ProfileData.SLAYERS) {
			level(g, slayerIcon(boss), SLAYER_NAMES.getOrDefault(boss, boss), Leveling.slayer(boss, p.slayerXp.getOrDefault(boss, 0.0)),
					x + 10 + label + i++ * cell, ry + 34, cell, mx, my);
		}
	}

	private void level(GuiGraphicsExtractor g, Icon icon, String name, Leveling.Level l, int x, int y, int cell, int mx, int my) {
		icon.draw(g, x, y + 3, 11);
		Ui.left(g, Ui.BOLD, String.valueOf(l.level()), x + 14, y, 17, l.maxed() ? Theme.GOLD : Theme.TEXT);
		if (mx >= x && mx < x + cell && my >= y && my < y + 17) {
			g.setTooltipForNextFrame(font, Component.literal(name + " " + l.level() + (l.maxed() ? " (max)" : "")), mx, my);
		}
	}

	/** Icon, name, level, bar and XP on one line. */
	private void levelRow(GuiGraphicsExtractor g, int x, int y, int rw, Icon icon, String name, Leveling.Level l) {
		icon.draw(g, x, y, 16);
		String xp = l.maxed() ? "MAX" : Numbers.coins(l.xpIntoLevel()) + " / " + Numbers.coins(l.xpForNext());
		int nameW = Math.min(76, rw / 3), xpW = Math.min(78, rw / 3), bx = x + 22 + nameW + 20, bw = x + rw - xpW - bx;
		g.text(Ui.BOLD, Ui.fit(Ui.BOLD, name, nameW), x + 22, y + 4, Theme.TEXT, false);
		Ui.right(g, font, String.valueOf(l.level()), bx - 5, y + 4, l.maxed() ? Theme.GOLD : Theme.TEXT);
		if (bw > 10) Ui.bar(g, bx, y + 6, bw, 5, l.maxed() ? 1 : l.progress(), l.maxed() ? Theme.GOLD : Theme.ACCENT);
		Ui.right(g, font, xp, x + rw, y + 4, l.maxed() ? Theme.GOLD : Theme.MUTED);
	}

	private void skills(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int ch) {
		Ui.tile(g, x, y, cw, 23);
		Ui.pair(g, "Skill average", String.format(Locale.ROOT, "%.2f", p.skillAverage()), x + 10, cw - 20, y + 8, Theme.GOLD);
		y += 23 + GAP;
		ch -= 23 + GAP;
		Ui.tile(g, x, y, cw, ch);
		int n = ProfileData.SKILL_ORDER.size(), step = Math.min(20, (ch - 8) / n);
		int ry = y + (ch - step * n) / 2 + (step - 16) / 2;
		for (String key : ProfileData.SKILL_ORDER) {
			levelRow(g, x + 10, ry, cw - 20, Icon.skill(key), ProfileData.prettyName(key), Leveling.skill(key, p.skillXp.getOrDefault(key, 0.0)));
			ry += step;
		}
	}

	private static Icon classIcon(String c) {
		return switch (c) {
			case "healer" -> Icon.HEART;
			case "mage" -> Icon.WAND;
			case "berserk" -> Icon.SWORDS;
			case "archer" -> Icon.ARROW;
			default -> Icon.SHIELD;
		};
	}

	private void dungeons(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int ch) {
		int floorsH = 58, classesH = ch - floorsH - GAP;
		Ui.tile(g, x, y, cw, classesH);
		Leveling.Level cata = Leveling.catacombs(p.catacombsXp);
		g.text(Ui.BOLD, "Catacombs " + cata.level(), x + 10, y + 8, Theme.TEXT, false);
		Ui.right(g, font, cata.maxed() ? "MAX" : Numbers.coins(cata.xpIntoLevel()) + " / " + Numbers.coins(cata.xpForNext()), x + cw - 10, y + 8, Theme.MUTED);
		Ui.bar(g, x + 10, y + 20, cw - 20, 6, cata.maxed() ? 1 : cata.progress(), cata.maxed() ? Theme.GOLD : Theme.ACCENT);
		int n = ProfileData.CLASSES.size(), step = Math.min(24, (classesH - 34) / n);
		int ry = y + 31 + (classesH - 34 - step * n) / 2 + (step - 16) / 2;
		for (String c : ProfileData.CLASSES) {
			levelRow(g, x + 10, ry, cw - 20, classIcon(c), ProfileData.prettyName(c), Leveling.catacombs(p.classXp.getOrDefault(c, 0.0)));
			ry += step;
		}
		int fy = y + classesH + GAP;
		Ui.tile(g, x, fy, cw, floorsH);
		int labelW = 40, colW = (cw - 20 - labelW) / 8;
		g.text(Ui.BOLD, "Floors", x + 10, fy + 8, Theme.TEXT, false);
		g.text(font, "Normal", x + 10, fy + 25, Theme.MUTED, false);
		g.text(font, "Master", x + 10, fy + 42, Theme.MUTED, false);
		for (int f = 0; f <= 7; f++) {
			int right = x + 10 + labelW + colW * (f + 1);
			String key = String.valueOf(f);
			Ui.right(g, font, f == 0 ? "E" : key, right, fy + 8, Theme.MUTED);
			Ui.right(g, Ui.BOLD, String.valueOf(p.floorCompletions.getOrDefault(key, 0)), right, fy + 25, Theme.TEXT);
			if (f > 0) Ui.right(g, Ui.BOLD, String.valueOf(p.masterCompletions.getOrDefault(key, 0)), right, fy + 42, Theme.TEXT);
		}
	}

	private static Icon slayerIcon(String boss) {
		return switch (boss) {
			case "zombie" -> Icon.SKULL;
			case "spider" -> Icon.BUG;
			case "wolf" -> Icon.PAW;
			case "enderman" -> Icon.WARP;
			case "blaze" -> Icon.FIRE;
			default -> Icon.DROP;
		};
	}

	private void slayers(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int ch) {
		int n = ProfileData.SLAYERS.size(), th = (ch + GAP) / n - GAP;
		for (String boss : ProfileData.SLAYERS) {
			Leveling.Level l = Leveling.slayer(boss, p.slayerXp.getOrDefault(boss, 0.0));
			Ui.tile(g, x, y, cw, th);
			int in = Math.max(1, (th - 24) / 2);
			slayerIcon(boss).draw(g, x + 9, y + (th - 16) / 2, 16);
			int tx = x + 32, right = x + cw - 10;
			String xp = l.maxed() ? "MAX" : Numbers.coins(l.xpIntoLevel()) + " / " + Numbers.coins(l.xpForNext());
			Ui.right(g, font, xp, right, y + in, l.maxed() ? Theme.GOLD : Theme.MUTED);
			g.text(Ui.BOLD, Ui.fit(Ui.BOLD, SLAYER_NAMES.getOrDefault(boss, boss) + " " + l.level(), right - tx - font.width(xp) - 6), tx, y + in, Theme.TEXT, false);
			Ui.bar(g, tx, y + in + 10, right - tx, 3, l.maxed() ? 1 : l.progress(), l.maxed() ? Theme.GOLD : Theme.ACCENT);
			int[] kills = p.slayerKills.get(boss);
			StringBuilder k = new StringBuilder();
			for (int t = 0; t < kills.length; t++) {
				if (kills[t] > 0) k.append(k.isEmpty() ? "" : "   ").append("T").append(t + 1).append(" ×").append(Numbers.full(kills[t]));
			}
			g.text(Ui.SMALL, k.isEmpty() ? "No kills yet" : k.toString(), tx, y + in + 15, Theme.MUTED, false);
			y += th + GAP;
		}
	}

	/** The line where items would be when this player hides them. */
	private boolean hidden(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		if (p.apiInventoryEnabled) return false;
		g.text(Ui.BOLD, "Nothing to show", x, y, Theme.TEXT, false);
		g.text(font, "This player's inventory API is turned off.", x, y + 13, Theme.MUTED, false);
		return true;
	}

	private void inventory(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		g.text(Ui.BOLD, "Inventory", x, y, Theme.TEXT, false);
		y += 14;
		List<ItemStack> inv = stacks(p.inventory);
		List<ItemStack> main = inv.size() > 9 ? inv.subList(9, Math.min(36, inv.size())) : List.of();
		slots(g, main, x, y, 9, 3, mx, my, -1);
		slots(g, inv.subList(0, Math.min(9, inv.size())), x, y + 3 * SLOT + 5, 9, 1, mx, my, -1);
		y += 4 * SLOT + 14;
		g.text(Ui.BOLD, "Wearing", x, y, Theme.TEXT, false);
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor);
		slots(g, armor, x, y + 14, 4, 1, mx, my, -1);
		slots(g, stacks(p.equipment), x + 5 * SLOT, y + 14, 4, 1, mx, my, -1);
	}

	private void paged(GuiGraphicsExtractor g, List<CompoundTag> data, int perPage, int x, int y, int mx, int my, String title) {
		ProfileData p = profile();
		if (hidden(g, p, x, y)) return;
		g.text(Ui.BOLD, title, x, y, Theme.TEXT, false);
		List<ItemStack> all = stacks(data);
		int from = page * perPage;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + perPage)) : List.of();
		slots(g, shown, x, y + 14, 9, perPage / 9, mx, my, -1);
		if (all.isEmpty()) g.text(font, "Empty", x, y + 18 + perPage / 9 * SLOT, Theme.MUTED, false);
	}

	private void backpacks(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		if (p.backpacks.isEmpty()) {
			g.text(font, "No backpacks.", x, y, Theme.MUTED, false);
			return;
		}
		if (backpack < 0 || !p.backpacks.containsKey(backpack)) backpack = p.backpacks.keySet().iterator().next();
		List<ItemStack> icons = new ArrayList<>();
		for (int i = 0; i < 18; i++) {
			CompoundTag icon = p.backpackIcons.get(i);
			icons.add(icon != null ? stack(icon) : ItemStack.EMPTY);
		}
		slots(g, icons, x, y, 9, 2, mx, my, backpack);
		g.text(Ui.BOLD, "Backpack " + (backpack + 1), x, y + 2 * SLOT + 7, Theme.TEXT, false);
		List<ItemStack> contents = stacks(p.backpacks.get(backpack));
		int rows = Math.max(1, (contents.size() + 8) / 9);
		slots(g, contents, x, y + 2 * SLOT + 20, 9, Math.min(rows, 6), mx, my, -1);
	}

	private void wardrobe(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		g.text(Ui.BOLD, "Wardrobe", x, y, Theme.TEXT, false);
		List<ItemStack> all = stacks(p.wardrobe);
		int from = page * 36;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + 36)) : List.of();
		int equippedColumn = p.wardrobeEquipped > 0 && (p.wardrobeEquipped - 1) / 9 == page ? (p.wardrobeEquipped - 1) % 9 : -1;
		if (equippedColumn >= 0) {
			int ex = x + equippedColumn * SLOT;
			Shapes.box(g, ex - 1, y + 13, SLOT + 1, 4 * SLOT + 1, 5, Theme.ACCENT);
		}
		slots(g, shown, x, y + 14, 9, 4, mx, my, -1);
		g.text(font, equippedColumn >= 0 ? "Each column is a set. The marked one is on now." : "Each column is a set.", x, y + 14 + 4 * SLOT + 6, Theme.MUTED, false);
	}

	private void pets(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw) {
		g.text(Ui.BOLD, p.pets.isEmpty() ? "No pets" : p.pets.size() + " pets", x, y, Theme.TEXT, false);
		int from = page * PETS, colW = (cw - 12) / 2, step = Math.min(14, (contentH() - 36) / (PETS / 2));
		for (int i = from; i < Math.min(p.pets.size(), from + PETS); i++) {
			ProfileData.Pet pet = p.pets.get(i);
			int px = x + (i - from) / (PETS / 2) * (colW + 12), py = y + 18 + (i - from) % (PETS / 2) * step;
			Leveling.Level l = Leveling.pet(pet.type(), pet.tier(), pet.exp());
			int color = Ui.calm(SkyblockItems.rarityColor(pet.tier()));
			if (pet.active()) Theme.panel(g, px - 4, py - 2, colW + 8, step, Theme.BUTTON);
			g.text(pet.active() ? Ui.BOLD : font, Ui.fit(font, ProfileData.prettyName(pet.type()) + (pet.active() ? " (out)" : ""), colW - 26), px, py,
					color < 0 ? Theme.TEXT : 0xFF000000 | color, false);
			Ui.right(g, font, String.valueOf(l.level()), px + colW, py, Theme.MUTED);
		}
	}

	// ---- item grids ----

	private List<ItemStack> stacks(List<CompoundTag> data) {
		return stackCache.computeIfAbsent(data, d -> {
			List<ItemStack> out = new ArrayList<>(d.size());
			for (CompoundTag t : d) out.add(stack(t));
			return out;
		});
	}

	private boolean warnedItem;

	private ItemStack stack(CompoundTag t) {
		try {
			return LegacyItems.toStack(t);
		} catch (RuntimeException e) {
			if (!warnedItem) SkyTools.LOGGER.warn("Could not build item: {}", e.toString());
			warnedItem = true;
			return ItemStack.EMPTY;
		}
	}

	/** Draws a grid of slots. {@code highlight} marks one slot index (or -1). */
	private void slots(GuiGraphicsExtractor g, List<ItemStack> items, int x, int y, int cols, int rows,
					   int mx, int my, int highlight) {
		Font f = font;
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int i = r * cols + c;
				int sx = x + c * SLOT;
				int sy = y + r * SLOT;
				boolean over = i < items.size() && !items.get(i).isEmpty() && mx >= sx && mx < sx + SLOT && my >= sy && my < sy + SLOT;
				Shapes.slot(g, sx, sy, i == highlight || over ? Theme.ACCENT : Theme.WINDOW);
				if (i >= items.size()) continue;
				ItemStack stack = items.get(i);
				if (stack.isEmpty()) continue;
				g.item(stack, sx, sy);
				g.itemDecorations(f, stack, sx, sy, null);
				if (over) g.setTooltipForNextFrame(f, stack, mx, my);
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		ProfileData p = profile();
		if (p != null && error == null && event.button() == Keys.MOUSE_BUTTON_LEFT) {
			for (Tab t : Tab.values()) {
				if (t == tab || !Ui.in(tabRect(t.ordinal()), event.x(), event.y())) continue;
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
				tab = t;
				page = 0;
				rebuildWidgets();
				return true;
			}
			int x = contentX() + 10, y = y0 + HEADER + 9;
			if (tab == Tab.BACKPACKS && Ui.in(new int[]{x, y, 9 * SLOT, 2 * SLOT}, event.x(), event.y())) {
				int idx = (int) ((event.y() - y) / SLOT) * 9 + (int) ((event.x() - x) / SLOT);
				if (p.backpacks.containsKey(idx)) {
					backpack = idx;
					return true;
				}
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
