package com.sbrat.feature.pv;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.SkyTools;
import com.sbrat.data.ApiKey;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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

	private static final int W = 384, H = 238, SIDEBAR = 80, SLOT = 18;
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

	private int left, top;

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
		super(Component.literal("Profile viewer"));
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
		left = (width - W) / 2;
		top = (height - H) / 2;
		stackCache.clear();

		addRenderableWidget(Button.builder(Component.literal("SkyCrypt ↗"), b -> {
			// Both parts come from outside (what you typed, Hypixel's profile name), so encode them for the URL.
			String url = "https://sky.shiiyu.moe/stats/" + pathPart(displayName())
					+ (profile() != null ? "/" + pathPart(profile().cuteName) : "");
			ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url));
		}).bounds(left + W - 68, top + 4, 64, 14).build());

		ProfileData p = profile();
		if (p == null) return;

		if (result.profiles().size() > 1) {
			addRenderableWidget(Button.builder(Component.literal("Profile: " + p.cuteName + " ⟳"), b -> {
				profileIndex = (profileIndex + 1) % result.profiles().size();
				page = 0;
				backpack = -1;
				rebuildWidgets();
			}).bounds(left + W - 68 - 104, top + 4, 100, 14).build());
		}

		int y = top + 24;
		for (Tab t : Tab.values()) {
			Button b = Button.builder(Component.literal(t.label), btn -> {
				tab = t;
				page = 0;
				rebuildWidgets();
			}).bounds(left + 4, y, SIDEBAR - 8, 16).build();
			b.active = t != tab;
			addRenderableWidget(b);
			y += 19;
		}

		int pages = pageCount(p);
		if (pages > 1) {
			int bx = left + SIDEBAR + 4;
			int by = top + H - 20;
			addRenderableWidget(Button.builder(Component.literal("<"), b -> {
				page = (page + pages - 1) % pages;
				rebuildWidgets();
			}).bounds(bx, by, 16, 14).build());
			addRenderableWidget(Button.builder(Component.literal(">"), b -> {
				page = (page + 1) % pages;
				rebuildWidgets();
			}).bounds(bx + 76, by, 16, 14).build());
		}
	}

	private int pageCount(ProfileData p) {
		return switch (tab) {
			case ENDER_CHEST -> Math.max(1, (p.enderChest.size() + 44) / 45);
			case WARDROBE -> Math.max(1, (p.wardrobe.size() + 35) / 36);
			case ACCESSORIES -> Math.max(1, (p.accessories.size() + 44) / 45);
			case VAULT -> Math.max(1, (p.vault.size() + 44) / 45);
			case PETS -> Math.max(1, (p.pets.size() + 31) / 32);
			default -> 1;
		};
	}

	// ---- drawing ----

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);
		g.fill(left, top, left + W, top + H, 0xF0101018);
		g.fill(left, top, left + W, top + 1, 0xFF55FFFF);
		g.fill(left, top + H - 1, left + W, top + H, 0xFF3A3A4A);
		g.fill(left + SIDEBAR - 2, top + 22, left + SIDEBAR - 1, top + H - 4, 0xFF3A3A4A);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.text(font, "§b§l" + displayName(), left + 6, top + 7, 0xFFFFFFFF, true);

		int cx = left + SIDEBAR + 4;
		int cy = top + 26;
		if (error != null) {
			drawError(g, cx, cy);
			return;
		}
		ProfileData p = profile();
		if (p == null) {
			g.text(font, "§7Loading " + requestedName + "...", cx, cy, 0xFFFFFFFF, true);
			return;
		}
		if (pageCount(p) > 1) {
			String label = "Page " + (page + 1) + "/" + pageCount(p);
			g.text(font, label, cx + 22 + (50 - font.width(label)) / 2, top + H - 17, 0xFFAAAAAA, true);
		}
		switch (tab) {
			case OVERVIEW -> overview(g, p, cx, cy, mouseX, mouseY);
			case SKILLS -> skills(g, p, cx, cy);
			case DUNGEONS -> dungeons(g, p, cx, cy);
			case SLAYERS -> slayers(g, p, cx, cy);
			case INVENTORY -> inventory(g, p, cx, cy, mouseX, mouseY);
			case ENDER_CHEST -> paged(g, p.enderChest, 45, cx, cy, mouseX, mouseY, "Ender chest");
			case BACKPACKS -> backpacks(g, p, cx, cy, mouseX, mouseY);
			case WARDROBE -> wardrobe(g, p, cx, cy, mouseX, mouseY);
			case ACCESSORIES -> {
				String mp = p.magicalPower >= 0 ? " §7· Magical Power §6" + Numbers.full(p.magicalPower) : "";
				paged(g, p.accessories, 45, cx, cy, mouseX, mouseY, "Accessory bag" + mp);
			}
			case PETS -> pets(g, p, cx, cy);
			case VAULT -> paged(g, p.vault, 45, cx, cy, mouseX, mouseY, "Personal vault");
		}
	}

	private void drawError(GuiGraphicsExtractor g, int x, int y) {
		if (error.startsWith("NO_BACKEND")) {
			String[] lines = {
					"§eThe profile viewer isn't set up on this build yet.",
					"",
					"§7It reads profiles through SB-Rat's own server so that no",
					"§7API key ever ships inside the mod (Hypixel's rules).",
					"",
					"§fMod owner:",
					"§7 • deploy the backend in §8backend/§7 (see its README), then",
					"§7 • bake its URL into §8Backend.DEFAULT_URL§7 before building, or",
					"§7 • run §f/sbrat pvbackend <url>§7 to test it now.",
					"",
					"§7Meanwhile, the §bSkyCrypt§7 button opens the website version."};
			for (String l : lines) {
				g.text(font, l, x, y, 0xFFFFFFFF, true);
				y += 11;
			}
			return;
		}
		for (String l : wrap(error, W - SIDEBAR - 12)) {
			g.text(font, "§c" + l, x, y, 0xFFFFFFFF, true);
			y += 11;
		}
	}

	private List<String> wrap(String text, int width) {
		List<String> out = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (font.width(line + " " + word) > width && !line.isEmpty()) {
				out.add(line.toString());
				line = new StringBuilder();
			}
			if (!line.isEmpty()) line.append(' ');
			line.append(word);
		}
		if (!line.isEmpty()) out.add(line.toString());
		return out;
	}

	private int kv(GuiGraphicsExtractor g, int x, int y, String key, String value) {
		g.text(font, "§7" + key + ": §f" + value, x, y, 0xFFFFFFFF, true);
		return y + 11;
	}

	private void overview(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		String mode = switch (p.gameMode) {
			case "ironman" -> " §7♲ Ironman";
			case "island" -> " §a☀ Stranded";
			case "bingo" -> " §6Ⓑ Bingo";
			default -> "";
		};
		y = kv(g, x, y, "Profile", p.cuteName + mode + (p.memberCount > 1 ? " §7(" + p.memberCount + " members)" : ""));
		y = kv(g, x, y, "SkyBlock Level", "§b" + (int) (p.skyblockXp / 100) + " §7(" + (int) (p.skyblockXp % 100) + "/100)");
		y = kv(g, x, y, "Skill Average", String.format(Locale.ROOT, "§e%.2f", p.skillAverage()));
		y = kv(g, x, y, "Catacombs", String.format(Locale.ROOT, "§c%.2f", Leveling.catacombs(p.catacombsXp).precise()));
		y += 4;
		y = kv(g, x, y, "Purse", "§6" + Numbers.coins(p.purse));
		y = kv(g, x, y, "Bank", Double.isNaN(p.bank) ? "§8API off" : "§6" + Numbers.coins(p.bank));
		if (p.apiInventoryEnabled) {
			y = kv(g, x, y, "Est. Net Worth", "§6" + Numbers.coins(p.estimatedNetWorth()));
			g.text(font, "§8 items " + Numbers.coins(p.itemsValue()) + " · sacks " + Numbers.coins(p.sacksValue())
					+ " · pets " + Numbers.coins(p.petsValue()), x, y, 0xFFFFFFFF, false);
			y += 11;
		} else {
			y = kv(g, x, y, "Est. Net Worth", "§8needs inventory API");
		}
		y += 4;
		if (p.magicalPower >= 0) {
			y = kv(g, x, y, "Magical Power", "§6" + Numbers.full(p.magicalPower)
					+ (p.selectedPower.isEmpty() ? "" : " §7(" + ProfileData.prettyName(p.selectedPower) + ")"));
		}
		y = kv(g, x, y, "Fairy Souls", "§d" + p.fairySouls);
		if (p.firstJoin > 0) {
			y = kv(g, x, y, "Joined", DATE.format(Instant.ofEpochMilli(p.firstJoin).atZone(ZoneId.systemDefault())));
		}
		if (!p.apiInventoryEnabled) {
			y += 6;
			g.text(font, "§cThis player has their inventory API turned off.", x, y, 0xFFFFFFFF, true);
		}

		// Armor and equipment on the right, like the in-game menu.
		int ax = left + W - 2 * SLOT - 10;
		int ay = top + 26;
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor); // API order is boots → helmet
		slots(g, armor, ax, ay, 1, 4, mx, my, -1);
		slots(g, stacks(p.equipment), ax + SLOT, ay, 1, 4, mx, my, -1);
	}

	private void bar(GuiGraphicsExtractor g, int x, int y, int w, double frac, int color) {
		g.fill(x, y, x + w, y + 5, 0xFF2A2A2A);
		g.fill(x, y, x + (int) (w * Math.max(0, Math.min(1, frac))), y + 5, color);
	}

	private void levelRow(GuiGraphicsExtractor g, int x, int y, String name, Leveling.Level l, int color) {
		g.text(font, "§f" + name, x, y, 0xFFFFFFFF, true);
		String lvl = l.maxed() ? "§6" + l.level() : "§e" + l.level();
		g.text(font, lvl, x + 92, y, 0xFFFFFFFF, true);
		bar(g, x + 112, y + 2, 100, l.maxed() ? 1 : l.progress(), l.maxed() ? 0xFFFFAA00 : color);
		String xp = l.maxed() ? "§6MAX §8" + Numbers.coins(l.totalXp())
				: "§7" + Numbers.coins(l.xpIntoLevel()) + "/" + Numbers.coins(l.xpForNext());
		g.text(font, xp, x + 218, y, 0xFFFFFFFF, false);
	}

	private void skills(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		for (String key : ProfileData.SKILL_ORDER) {
			Leveling.Level l = Leveling.skill(key, p.skillXp.getOrDefault(key, 0.0));
			levelRow(g, x, y, ProfileData.prettyName(key), l, 0xFF55FF55);
			y += 15;
		}
		y += 2;
		g.text(font, String.format(Locale.ROOT, "§7Skill average: §e%.2f", p.skillAverage()), x, y, 0xFFFFFFFF, true);
	}

	private void dungeons(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		levelRow(g, x, y, "Catacombs", Leveling.catacombs(p.catacombsXp), 0xFFFF5555);
		y += 17;
		for (String c : ProfileData.CLASSES) {
			String label = ProfileData.prettyName(c) + (c.equals(p.selectedClass) ? " §a●" : "");
			levelRow(g, x, y, label, Leveling.catacombs(p.classXp.getOrDefault(c, 0.0)), 0xFF55FFFF);
			y += 14;
		}
		y += 4;
		if (p.secrets >= 0) y = kv(g, x, y, "Secrets found", Numbers.full(p.secrets));
		y += 2;
		g.text(font, "§7Completions", x, y, 0xFFFFFFFF, true);
		y += 11;
		StringBuilder normal = new StringBuilder("§fF ");
		StringBuilder master = new StringBuilder("§cM ");
		for (int f = 1; f <= 7; f++) {
			normal.append("§7").append(f).append(":§f").append(p.floorCompletions.getOrDefault(String.valueOf(f), 0)).append("  ");
			master.append("§7").append(f).append(":§f").append(p.masterCompletions.getOrDefault(String.valueOf(f), 0)).append("  ");
		}
		g.text(font, "§fEntrance: " + p.floorCompletions.getOrDefault("0", 0), x, y, 0xFFFFFFFF, true);
		g.text(font, normal.toString(), x, y + 11, 0xFFFFFFFF, true);
		g.text(font, master.toString(), x, y + 22, 0xFFFFFFFF, true);
	}

	private void slayers(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		for (String boss : ProfileData.SLAYERS) {
			Leveling.Level l = Leveling.slayer(boss, p.slayerXp.getOrDefault(boss, 0.0));
			levelRow(g, x, y, SLAYER_NAMES.getOrDefault(boss, boss), l, 0xFFAA00AA);
			int[] kills = p.slayerKills.get(boss);
			StringBuilder k = new StringBuilder("§8kills ");
			for (int t = 0; t < kills.length; t++) {
				if (kills[t] > 0) k.append("§7T").append(t + 1).append(" §f").append(Numbers.full(kills[t])).append("  ");
			}
			g.text(font, k.toString(), x + 6, y + 11, 0xFFFFFFFF, false);
			y += 28;
		}
	}

	private void inventory(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (!p.apiInventoryEnabled) {
			g.text(font, "§cInventory API is turned off for this player.", x, y, 0xFFFFFFFF, true);
			return;
		}
		List<ItemStack> armor = new ArrayList<>(stacks(p.armor));
		java.util.Collections.reverse(armor);
		slots(g, armor, x, y, 1, 4, mx, my, -1);
		slots(g, stacks(p.equipment), x + SLOT, y, 1, 4, mx, my, -1);

		List<ItemStack> inv = stacks(p.inventory);
		int gx = x + 2 * SLOT + 8;
		List<ItemStack> main = inv.size() > 9 ? inv.subList(9, Math.min(36, inv.size())) : List.of();
		List<ItemStack> hotbar = inv.subList(0, Math.min(9, inv.size()));
		slots(g, main, gx, y, 9, 3, mx, my, -1);
		slots(g, hotbar, gx, y + 3 * SLOT + 6, 9, 1, mx, my, -1);
	}

	private void paged(GuiGraphicsExtractor g, List<CompoundTag> data, int perPage, int x, int y, int mx, int my, String title) {
		ProfileData p = profile();
		if (!p.apiInventoryEnabled) {
			g.text(font, "§cInventory API is turned off for this player.", x, y, 0xFFFFFFFF, true);
			return;
		}
		g.text(font, "§7" + title, x, y, 0xFFFFFFFF, true);
		List<ItemStack> all = stacks(data);
		int from = page * perPage;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + perPage)) : List.of();
		slots(g, shown, x, y + 12, 9, perPage / 9, mx, my, -1);
		if (all.isEmpty()) g.text(font, "§8Empty", x, y + 12 + 2, 0xFFFFFFFF, false);
	}

	private void backpacks(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (!p.apiInventoryEnabled || p.backpacks.isEmpty()) {
			g.text(font, p.apiInventoryEnabled ? "§8No backpacks." : "§cInventory API is turned off for this player.", x, y, 0xFFFFFFFF, true);
			return;
		}
		if (backpack < 0 || !p.backpacks.containsKey(backpack)) backpack = p.backpacks.keySet().iterator().next();
		List<ItemStack> icons = new ArrayList<>();
		for (int i = 0; i < 18; i++) {
			CompoundTag icon = p.backpackIcons.get(i);
			icons.add(icon != null ? stack(icon) : ItemStack.EMPTY);
		}
		slots(g, icons, x, y, 9, 2, mx, my, backpack);
		g.text(font, "§7Backpack " + (backpack + 1), x, y + 2 * SLOT + 4, 0xFFFFFFFF, true);
		List<ItemStack> contents = stacks(p.backpacks.get(backpack));
		int rows = Math.max(1, (contents.size() + 8) / 9);
		slots(g, contents, x, y + 2 * SLOT + 15, 9, Math.min(rows, 6), mx, my, -1);
	}

	private void wardrobe(GuiGraphicsExtractor g, ProfileData p, int x, int y, int mx, int my) {
		if (!p.apiInventoryEnabled) {
			g.text(font, "§cInventory API is turned off for this player.", x, y, 0xFFFFFFFF, true);
			return;
		}
		g.text(font, "§7Wardrobe §8(columns are armor sets)", x, y, 0xFFFFFFFF, true);
		List<ItemStack> all = stacks(p.wardrobe);
		int from = page * 36;
		List<ItemStack> shown = from < all.size() ? all.subList(from, Math.min(all.size(), from + 36)) : List.of();
		int equippedColumn = p.wardrobeEquipped > 0 && (p.wardrobeEquipped - 1) / 9 == page ? (p.wardrobeEquipped - 1) % 9 : -1;
		if (equippedColumn >= 0) {
			int ex = x + equippedColumn * SLOT;
			g.fill(ex - 1, y + 11, ex + SLOT + 1, y + 12 + 4 * SLOT + 1, 0xFF55FF55);
		}
		slots(g, shown, x, y + 12, 9, 4, mx, my, -1);
		if (equippedColumn >= 0) g.text(font, "§a● equipped (shown in Inventory)", x, y + 12 + 4 * SLOT + 4, 0xFFFFFFFF, false);
	}

	private void pets(GuiGraphicsExtractor g, ProfileData p, int x, int y) {
		if (p.pets.isEmpty()) {
			g.text(font, "§8No pets.", x, y, 0xFFFFFFFF, true);
			return;
		}
		int from = page * 32;
		for (int i = from; i < Math.min(p.pets.size(), from + 32); i++) {
			ProfileData.Pet pet = p.pets.get(i);
			int col = (i - from) / 16;
			int row = (i - from) % 16;
			Leveling.Level l = Leveling.pet(pet.type(), pet.tier(), pet.exp());
			int color = SkyblockItems.rarityColor(pet.tier());
			String name = (pet.active() ? "§a★ " : "") + "§7[Lvl " + l.level() + "] ";
			int px = x + col * 150;
			int py = y + row * 11;
			g.text(font, name, px, py, 0xFFFFFFFF, true);
			g.text(font, ProfileData.prettyName(pet.type()), px + font.width(name), py, 0xFF000000 | (color < 0 ? 0xFFFFFF : color), true);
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
				g.fill(sx, sy, sx + SLOT - 1, sy + SLOT - 1, i == highlight ? 0xFF3F7F3F : 0xFF373737);
				g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, i == highlight ? 0xFF5FAF5F : 0xFF8B8B8B);
				if (i >= items.size()) continue;
				ItemStack stack = items.get(i);
				if (stack.isEmpty()) continue;
				g.item(stack, sx + 1, sy + 1);
				g.itemDecorations(f, stack, sx + 1, sy + 1, null);
				if (mx >= sx && mx < sx + SLOT - 1 && my >= sy && my < sy + SLOT - 1) {
					g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0x80FFFFFF);
					g.setTooltipForNextFrame(f, stack, mx, my);
				}
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		ProfileData p = profile();
		if (p != null && tab == Tab.BACKPACKS && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int x = left + SIDEBAR + 4;
			int y = top + 26;
			int col = (int) ((event.x() - x) / SLOT);
			int row = (int) ((event.y() - y) / SLOT);
			if (event.x() >= x && col < 9 && event.y() >= y && row < 2) {
				int idx = row * 9 + col;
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

	/** True when a key is saved; used by /pv to explain setup before opening. */
	public static boolean hasKey() {
		return ApiKey.isSet();
	}
}
