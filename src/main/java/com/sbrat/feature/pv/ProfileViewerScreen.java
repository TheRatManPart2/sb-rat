package com.sbrat.feature.pv;

import com.sbrat.compat.Keys;
import com.sbrat.SkyTools;
import com.sbrat.core.Icon;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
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
		OVERVIEW("Overview"), SKILLS("Skills"), DUNGEONS("Dungeons"), SLAYERS("Slayers"), INVENTORY("Inventory"),
		ENDER_CHEST("Ender Chest"), BACKPACKS("Backpacks"), WARDROBE("Wardrobe"), ACCESSORIES("Accessories"),
		PETS("Pets"), VAULT("Vault");

		final String label;

		Tab(String label) { this.label = label; }
	}

	private static final int SIDEBAR = 92, PAD = 10, SLOT = 18, TAB_H = 18;
	/** Pets on a page, in two columns. */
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
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Profile viewer"));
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
		w = Math.min(width - 16, 460);
		h = Math.min(height - 16, 270);
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		stackCache.clear();

		int right = x0 + w - 21;
		addRenderableWidget(Ui.button(Icon.CLOSE, "Close", right, y0 + 5, 16, 16, Ui.Kind.PLAIN, b -> onClose()));
		headerEnd = right - 4 - 56;
		addRenderableWidget(Ui.button("SkyCrypt", headerEnd, y0 + 5, 56, 16, Ui.Kind.NEUTRAL, b -> {
			// Both parts come from outside (what you typed, Hypixel's profile name), so encode them for the URL.
			String url = "https://sky.shiiyu.moe/stats/" + pathPart(displayName())
					+ (profile() != null ? "/" + pathPart(profile().cuteName) : "");
			ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url));
		}));

		ProfileData p = profile();
		if (p == null) return;

		if (result.profiles().size() > 1) {
			String label = "Profile: " + p.cuteName;
			int bw = font.width(label) + 14;
			headerEnd -= 4 + bw;
			addRenderableWidget(Ui.button(label, headerEnd, y0 + 5, bw, 16, Ui.Kind.NEUTRAL, b -> {
				profileIndex = (profileIndex + 1) % result.profiles().size();
				page = 0;
				backpack = -1;
				rebuildWidgets();
			}));
		}

		int pages = pageCount(p);
		if (pages > 1) {
			addRenderableWidget(Ui.button(Icon.LEFT, "Previous page", contentX(), y0 + h - PAD - 14, 16, 14, Ui.Kind.NEUTRAL, b -> {
				page = (page + pages - 1) % pages;
				rebuildWidgets();
			}));
			addRenderableWidget(Ui.button(Icon.RIGHT, "Next page", contentX() + PAGER - 16, y0 + h - PAD - 14, 16, 14, Ui.Kind.NEUTRAL, b -> {
				page = (page + 1) % pages;
				rebuildWidgets();
			}));
		}
	}

	/** Width of the page buttons with the page number between them. */
	private static final int PAGER = 84;

	/** A page's entry in the sidebar. */
	private int[] tabRect(int i) {
		int step = Math.min(TAB_H, (h - Ui.HEADER - 10) / Tab.values().length);
		return new int[]{x0 + 5, y0 + Ui.HEADER + 5 + i * step, SIDEBAR - 10, step - 1};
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
		g.fill(x0 + 1, y0 + Ui.HEADER, x0 + SIDEBAR, y0 + h - 1, Theme.SIDE);
		g.fill(x0 + SIDEBAR, y0 + Ui.HEADER, x0 + SIDEBAR + 1, y0 + h - 1, Theme.LINE);
	}

	private int contentX() { return x0 + SIDEBAR + PAD + 1; }
	private int contentY() { return y0 + Ui.HEADER + PAD; }
	private int contentW() { return x0 + w - PAD - contentX(); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		Ui.header(g, Ui.fit(displayName(), headerEnd - x0 - PAD - 40), x0 + PAD, y0);
		int cx = contentX(), cy = contentY(), cw = contentW();
		if (error != null) {
			drawError(g, cx, cy, cw);
			return;
		}
		ProfileData p = profile();
		if (p == null) {
			Ui.text(g, "Loading " + requestedName + "…", cx, cy, Theme.MUTED);
			return;
		}
		for (Tab t : Tab.values()) {
			int[] r = tabRect(t.ordinal());
			boolean on = t == tab, hov = Ui.in(r, mouseX, mouseY);
			if (on || hov) Theme.panel(g, r[0], r[1], r[2], r[3], on ? Theme.ROW_HOVER : Theme.ROW);
			Ui.left(g, t.label, r[0] + 7, r[1], r[3], on ? Theme.ACCENT : hov ? Theme.TEXT : Theme.MUTED);
		}
		if (pageCount(p) > 1) Ui.middle(g, (page + 1) + " / " + pageCount(p), cx + 16, y0 + h - PAD - 14, PAGER - 32, 14, Theme.MUTED);
		switch (tab) {
			case OVERVIEW -> overview(g, p, cx, cy, cw, mouseX, mouseY);
			case SKILLS -> skills(g, p, cx, cy, cw);
			case DUNGEONS -> dungeons(g, p, cx, cy, cw);
			case SLAYERS -> slayers(g, p, cx, cy, cw);
			case INVENTORY -> inventory(g, p, cx, cy, mouseX, mouseY);
			case ENDER_CHEST -> paged(g, p.enderChest, 45, cx, cy, mouseX, mouseY, "Ender chest", "");
			case BACKPACKS -> backpacks(g, p, cx, cy, mouseX, mouseY);
			case WARDROBE -> wardrobe(g, p, cx, cy, mouseX, mouseY);
			case ACCESSORIES -> paged(g, p.accessories, 45, cx, cy, mouseX, mouseY, "Accessory bag",
					p.magicalPower >= 0 ? Numbers.full(p.magicalPower) + " magical power" : "");
			case PETS -> pets(g, p, cx, cy, cw);
			case VAULT -> paged(g, p.vault, 45, cx, cy, mouseX, mouseY, "Personal vault", "");
		}
	}

	private void drawError(GuiGraphicsExtractor g, int x, int y, int tw) {
		if (error.startsWith("NO_BACKEND")) {
			y = heading(g, "Not set up on this build yet", x, y);
			String[] lines = {
					"It reads profiles through SB-Rat's own server so that no API key ever ships inside the mod (Hypixel's rules).",
					"Mod owner: deploy the backend in backend/ (see its README), then put its URL into Backend.DEFAULT_URL before building, or run /sbrat pvbackend <url> to test it now.",
					"Until then, the SkyCrypt button opens the website version."};
			for (String l : lines) y = paragraph(g, l, x, y, tw) + 5;
			return;
		}
		paragraph(g, error, x, heading(g, "Couldn't show this profile", x, y), tw);
	}

	private int paragraph(GuiGraphicsExtractor g, String text, int x, int y, int tw) {
		for (String part : Ui.wrap(text, tw, 10)) {
			Ui.text(g, part, x, y, Theme.MUTED);
			y += 10;
		}
		return y;
	}

	/** A page's or part's heading. Returns the y below it. */
	private int heading(GuiGraphicsExtractor g, String title, int x, int y) {
		Ui.bold(g, title, x, y, Theme.TEXT);
		return y + 14;
	}

	/** A line of the overview: what it is, and its value in a column next to it. Returns the y below it. */
	private int fact(GuiGraphicsExtractor g, String label, String value, int x, int y, int color) {
		Ui.text(g, label, x, y, Theme.MUTED);
		Ui.text(g, value, x + 96, y, color);
		return y + 12;
	}

	private void overview(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw, int mx, int my) {
		int wx = x + cw - Math.max(2 * SLOT, Ui.boldWidth("Wearing")), wy = heading(g, "Wearing", wx, y);
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor); // API order is boots → helmet
		slots(g, armor, wx, wy, 1, 4, mx, my, -1);
		slots(g, stacks(p.equipment), wx + SLOT, wy, 1, 4, mx, my, -1);

		String mode = switch (p.gameMode) {
			case "ironman" -> " (Ironman)";
			case "island" -> " (Stranded)";
			case "bingo" -> " (Bingo)";
			default -> "";
		};
		y = heading(g, p.cuteName + mode, x, y);
		if (p.memberCount > 1) y = fact(g, "Members", String.valueOf(p.memberCount), x, y, Theme.TEXT);
		if (p.firstJoin > 0) y = fact(g, "Joined", DATE.format(Instant.ofEpochMilli(p.firstJoin).atZone(ZoneId.systemDefault())), x, y, Theme.TEXT);
		y += 5;
		y = fact(g, "SkyBlock level", (int) (p.skyblockXp / 100) + " (" + (int) (p.skyblockXp % 100) + " / 100 XP)", x, y, Theme.TEXT);
		y = fact(g, "Skill average", String.format(Locale.ROOT, "%.2f", p.skillAverage()), x, y, Theme.TEXT);
		y = fact(g, "Catacombs", String.format(Locale.ROOT, "%.2f", Leveling.catacombs(p.catacombsXp).precise())
				+ (p.selectedClass.isEmpty() ? "" : ", " + ProfileData.prettyName(p.selectedClass)), x, y, Theme.TEXT);
		StringBuilder slayers = new StringBuilder();
		for (String boss : ProfileData.SLAYERS) slayers.append(slayers.isEmpty() ? "" : "/").append(Leveling.slayer(boss, p.slayerXp.getOrDefault(boss, 0.0)).level());
		y = fact(g, "Slayers", slayers.toString(), x, y, Theme.TEXT);
		y += 5;
		if (p.apiInventoryEnabled) {
			y = fact(g, "Net worth", Numbers.coins(p.estimatedNetWorth()), x, y, Theme.GOLD);
			Ui.text(g, "Items " + Numbers.coins(p.itemsValue()) + ", sacks " + Numbers.coins(p.sacksValue()) + ", pets " + Numbers.coins(p.petsValue()),
					x + 96, y - 1, Theme.FAINT);
			y += 12;
		} else {
			y = fact(g, "Net worth", "Their inventory API is off", x, y, Theme.FAINT);
		}
		y = fact(g, "Purse", Numbers.coins(p.purse), x, y, Theme.GOLD);
		y = fact(g, "Bank", Double.isNaN(p.bank) ? "Hidden" : Numbers.coins(p.bank), x, y, Double.isNaN(p.bank) ? Theme.FAINT : Theme.GOLD);
		y += 5;
		if (p.magicalPower >= 0) y = fact(g, "Magical power", Numbers.full(p.magicalPower)
				+ (p.selectedPower.isEmpty() ? "" : " (" + ProfileData.prettyName(p.selectedPower) + ")"), x, y, Theme.TEXT);
		fact(g, "Fairy souls", String.valueOf(p.fairySouls), x, y, Theme.TEXT);
	}

	/** Name, level, bar and XP on one line. */
	private void levelRow(GuiGraphicsExtractor g, int x, int y, int rw, String name, int nameColor, Leveling.Level l) {
		String xp = l.maxed() ? "MAX" : Numbers.coins(l.xpIntoLevel()) + " / " + Numbers.coins(l.xpForNext());
		int bx = x + 118, bw = rw - 118 - 82;
		Ui.text(g, Ui.fit(name, 96), x, y, nameColor);
		Ui.right(g, String.valueOf(l.level()), bx - 6, y, l.maxed() ? Theme.GOLD : Theme.TEXT);
		if (bw > 10) Ui.bar(g, bx, y + 2, bw, 4, l.maxed() ? 1 : l.progress(), l.maxed() ? Theme.GOLD : Theme.ACCENT);
		Ui.right(g, xp, x + rw, y, l.maxed() ? Theme.GOLD : Theme.MUTED);
	}

	private void skills(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw) {
		Ui.right(g, String.format(Locale.ROOT, "%.2f average", p.skillAverage()), x + cw, y, Theme.MUTED);
		y = heading(g, "Skills", x, y) + 2;
		int step = Math.min(15, (y0 + h - PAD - y) / ProfileData.SKILL_ORDER.size());
		for (String key : ProfileData.SKILL_ORDER) {
			levelRow(g, x, y, cw, ProfileData.prettyName(key), Theme.TEXT, Leveling.skill(key, p.skillXp.getOrDefault(key, 0.0)));
			y += step;
		}
	}

	private void dungeons(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw) {
		if (p.secrets >= 0) Ui.right(g, Numbers.full(p.secrets) + " secrets found", x + cw, y, Theme.MUTED);
		y = heading(g, "Dungeons", x, y) + 2;
		levelRow(g, x, y, cw, "Catacombs", Theme.TEXT, Leveling.catacombs(p.catacombsXp));
		y += 20;
		for (String c : ProfileData.CLASSES) {
			boolean picked = c.equals(p.selectedClass);
			levelRow(g, x, y, cw, ProfileData.prettyName(c) + (picked ? " (playing)" : ""), Theme.TEXT, Leveling.catacombs(p.classXp.getOrDefault(c, 0.0)));
			y += 14;
		}
		y = heading(g, "Floors cleared", x, y + 8) + 1;
		int labelW = 40, colW = Math.min(34, (cw - labelW) / 8);
		Ui.text(g, "Normal", x, y + 13, Theme.MUTED);
		Ui.text(g, "Master", x, y + 26, Theme.MUTED);
		for (int f = 0; f <= 7; f++) {
			int right = x + labelW + colW * (f + 1);
			String key = String.valueOf(f);
			Ui.right(g, f == 0 ? "E" : key, right, y, Theme.MUTED);
			Ui.right(g, Numbers.full(p.floorCompletions.getOrDefault(key, 0)), right, y + 13, Theme.TEXT);
			if (f > 0) Ui.right(g, Numbers.full(p.masterCompletions.getOrDefault(key, 0)), right, y + 26, Theme.TEXT);
		}
	}

	private void slayers(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw) {
		y = heading(g, "Slayers", x, y) + 2;
		for (String boss : ProfileData.SLAYERS) {
			levelRow(g, x, y, cw, SLAYER_NAMES.getOrDefault(boss, boss), Theme.TEXT, Leveling.slayer(boss, p.slayerXp.getOrDefault(boss, 0.0)));
			int[] kills = p.slayerKills.get(boss);
			StringBuilder k = new StringBuilder();
			for (int t = 0; t < kills.length; t++) {
				if (kills[t] > 0) k.append(k.isEmpty() ? "" : ", ").append(Numbers.full(kills[t])).append(" T").append(t + 1);
			}
			Ui.text(g, k.isEmpty() ? "No kills yet" : k.toString(), x, y + 11, Theme.FAINT);
			y += 30;
		}
	}

	/** The line where items would be when this player hides them. */
	private boolean hidden(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		if (p.apiInventoryEnabled) return false;
		Ui.empty(g, "Nothing to show", "This player's inventory API is turned off.", x, y, contentW());
		return true;
	}

	private void inventory(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		y = heading(g, "Inventory", x, y);
		List<ItemStack> inv = stacks(p.inventory);
		List<ItemStack> main = inv.size() > 9 ? inv.subList(9, Math.min(36, inv.size())) : List.of();
		slots(g, main, x, y, 9, 3, mx, my, -1);
		slots(g, inv.subList(0, Math.min(9, inv.size())), x, y + 3 * SLOT + 4, 9, 1, mx, my, -1);
		y = heading(g, "Wearing", x, y + 4 * SLOT + 14);
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor);
		slots(g, armor, x, y, 4, 1, mx, my, -1);
		slots(g, stacks(p.equipment), x + 5 * SLOT, y, 4, 1, mx, my, -1);
	}

	private void paged(GuiGraphicsExtractor g, List<CompoundTag> data, int perPage, int x, int y, int mx, int my, String title, String about) {
		if (hidden(g, profile(), x, y)) return;
		Ui.text(g, about, x + Ui.boldWidth(title) + 8, y, Theme.MUTED);
		y = heading(g, title, x, y);
		List<ItemStack> all = stacks(data);
		if (all.isEmpty()) {
			Ui.text(g, "Empty", x, y, Theme.MUTED);
			return;
		}
		int from = page * perPage;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + perPage)) : List.of();
		slots(g, shown, x, y, 9, perPage / 9, mx, my, -1);
	}

	private void backpacks(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		y = heading(g, "Backpacks", x, y);
		if (p.backpacks.isEmpty()) {
			Ui.text(g, "None yet", x, y, Theme.MUTED);
			return;
		}
		if (backpack < 0 || !p.backpacks.containsKey(backpack)) backpack = p.backpacks.keySet().iterator().next();
		List<ItemStack> icons = new ArrayList<>();
		for (int i = 0; i < 18; i++) {
			CompoundTag icon = p.backpackIcons.get(i);
			icons.add(icon != null ? stack(icon) : ItemStack.EMPTY);
		}
		slots(g, icons, x, y, 9, 2, mx, my, backpack);
		y = heading(g, "Backpack " + (backpack + 1), x, y + 2 * SLOT + 8);
		List<ItemStack> contents = stacks(p.backpacks.get(backpack));
		int rows = Math.max(1, (contents.size() + 8) / 9);
		slots(g, contents, x, y, 9, Math.min(rows, 6), mx, my, -1);
	}

	private void wardrobe(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (hidden(g, p, x, y)) return;
		y = heading(g, "Wardrobe", x, y);
		List<ItemStack> all = stacks(p.wardrobe);
		int from = page * 36;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + 36)) : List.of();
		int equippedColumn = p.wardrobeEquipped > 0 && (p.wardrobeEquipped - 1) / 9 == page ? (p.wardrobeEquipped - 1) % 9 : -1;
		slots(g, shown, x, y, 9, 4, mx, my, -1);
		if (equippedColumn >= 0) Theme.outline(g, x + equippedColumn * SLOT, y, SLOT, 4 * SLOT, Theme.ACCENT);
		Ui.text(g, equippedColumn >= 0 ? "Each column is a set. The marked one is on now." : "Each column is a set.", x, y + 4 * SLOT + 6, Theme.MUTED);
	}

	private void pets(GuiGraphicsExtractor g, ProfileData p, int x, int y, int cw) {
		if (!p.pets.isEmpty()) Ui.text(g, p.pets.size() + " in total", x + Ui.boldWidth("Pets") + 8, y, Theme.MUTED);
		y = heading(g, "Pets", x, y);
		if (p.pets.isEmpty()) Ui.text(g, "None yet", x, y, Theme.MUTED);
		int from = page * PETS, half = PETS / 2, colW = (cw - 14) / 2, step = Math.min(12, (y0 + h - PAD - 18 - y) / half);
		for (int i = from; i < Math.min(p.pets.size(), from + PETS); i++) {
			ProfileData.Pet pet = p.pets.get(i);
			int px = x + (i - from) / half * (colW + 14), py = y + (i - from) % half * step;
			int level = Leveling.pet(pet.type(), pet.tier(), pet.exp()).level(), color = SkyblockItems.rarityColor(pet.tier());
			Ui.right(g, String.valueOf(level), px + 18, py, Theme.MUTED);
			String name = Ui.fit(ProfileData.prettyName(pet.type()), colW - 60);
			Ui.text(g, name, px + 24, py, color < 0 ? Theme.TEXT : 0xFF000000 | color);
			if (pet.active()) Ui.text(g, "(out)", px + 28 + font.width(name), py, Theme.MUTED);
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
		for (int i = 0; i < cols * rows; i++) {
			int sx = x + i % cols * SLOT + 1, sy = y + i / cols * SLOT + 1;
			Ui.slot(g, sx, sy);
			if (i == highlight) Theme.outline(g, sx - 1, sy - 1, SLOT, SLOT, Theme.ACCENT);
			if (i >= items.size() || items.get(i).isEmpty()) continue;
			Ui.item(g, items.get(i), sx, sy);
			if (mx >= sx - 1 && mx < sx + 17 && my >= sy - 1 && my < sy + 17) {
				Ui.slotHover(g, sx, sy);
				g.setTooltipForNextFrame(font, items.get(i), mx, my);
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
			int x = contentX(), y = contentY() + 14; // under the heading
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
