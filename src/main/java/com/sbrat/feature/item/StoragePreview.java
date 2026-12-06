package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Theme;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Storage memory: every backpack and ender chest page you open is remembered, per SkyBlock profile, and kept
 * in config/sbrat/storage.json so it's still there after a restart. Hovering a page in /storage shows what's
 * inside without opening it, and the storage overview shows every page at once. Only stored on your computer.
 */
public final class StoragePreview {
	private static final Pattern BACKPACK_SCREEN = Pattern.compile("^.*Backpack.*\\(Slot #(\\d+)\\)$");
	private static final Pattern ENDER_SCREEN = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)$");
	private static final Pattern BACKPACK_ITEM = Pattern.compile("^Backpack Slot (\\d+)$");
	private static final Pattern ENDER_ITEM = Pattern.compile("^Ender Chest Page (\\d+)$");

	private static final java.nio.file.Path FILE = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
			.resolve("sbrat").resolve("storage.json");
	private static final com.google.gson.Gson GSON = new com.google.gson.Gson();
	private static final long SAVE_AFTER_MS = 3000;

	private static final Map<String, List<ItemStack>> pages = new ConcurrentHashMap<>();
	/** Profile name -> page key -> items, as saved on disk. Read once, the first time it's needed. */
	private static com.google.gson.JsonObject saved;
	/** The profile whose pages are in {@link #pages} ("" = not known yet: pages are kept until it is). */
	private static String loadedFor = "";
	private static long dirtySince;

	private StoragePreview() {}

	/** Key for an opened backpack / ender chest screen title ("bp3", "ec1"), or null. Public for the self-test. */
	public static String keyForScreen(String title) {
		Matcher b = BACKPACK_SCREEN.matcher(title);
		if (b.matches()) return "bp" + b.group(1);
		Matcher e = ENDER_SCREEN.matcher(title);
		return e.matches() ? "ec" + e.group(1) : null;
	}

	/** Key for a page's item in the /storage menu ("Backpack Slot 3" → "bp3"), or null. Public for the self-test. */
	public static String keyForItem(String name) {
		Matcher b = BACKPACK_ITEM.matcher(name);
		if (b.matches()) return "bp" + b.group(1);
		Matcher e = ENDER_ITEM.matcher(name);
		return e.matches() ? "ec" + e.group(1) : null;
	}

	public static void init() {
		// Leaving (or quitting): save straight away so the last page you opened isn't lost.
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (dirtySince != 0 && !loadedFor.isEmpty()) save(handler.registryAccess(), loadedFor, true);
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			String title = Text.strip(screen.getTitle()).trim();
			String key = keyForScreen(title);
			if (key != null) {
				// Remember the page's contents while it's open (they arrive a moment after the screen opens).
				ScreenEvents.afterTick(screen).register(s -> remember(container, key));
			} else if (title.equals("Storage")) {
				// drawn after the tooltips on purpose: the preview is the page's tooltip
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
					if (SkyToolsConfig.get().items.storagePreview && SkyblockState.inSkyblock()) drawPreview(container, g, mx, my);
				});
			}
		});
	}

	private static void remember(AbstractContainerScreen<?> screen, String key) {
		List<ItemStack> items = new ArrayList<>();
		boolean loaded = false;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			ItemStack s = slot.getItem();
			if (!s.isEmpty()) loaded = true;
			// Skip the menu row (glass panes, arrows, the close button) Hypixel puts around the page.
			if (s.isEmpty() || SkyblockItems.skyblockId(s).isEmpty() && SkyblockItems.name(s).isBlank()) {
				items.add(ItemStack.EMPTY);
			} else {
				items.add(s.copy());
			}
		}
		// The contents arrive a moment after the screen opens: wait until something's there (Hypixel's own
		// buttons count, so a page you've emptied is remembered as empty).
		if (!loaded) return;
		List<ItemStack> old = pages.get(key);
		if (old != null && sameItems(old, items)) return;
		pages.put(key, items);
		if (dirtySince == 0) dirtySince = System.currentTimeMillis();
	}

	private static boolean sameItems(List<ItemStack> a, List<ItemStack> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
		return true;
	}

	/** Loads your profile's saved pages once it's known, and saves changes a few seconds after they happen. */
	public static void tick(Minecraft mc) {
		if (mc.getConnection() == null) return;
		String profile = com.sbrat.util.Profile.name();
		if (!profile.isEmpty() && !profile.equals(loadedFor)) {
			if (!loadedFor.isEmpty() && dirtySince != 0) save(mc.getConnection().registryAccess(), loadedFor, false);
			switchTo(mc, profile);
		}
		if (dirtySince != 0 && !loadedFor.isEmpty() && System.currentTimeMillis() - dirtySince > SAVE_AFTER_MS) {
			save(mc.getConnection().registryAccess(), loadedFor, false);
		}
	}

	/** Shows this profile's saved pages, plus any opened before the profile was known (those are newer). */
	private static void switchTo(Minecraft mc, String profile) {
		Map<String, List<ItemStack>> unsaved = loadedFor.isEmpty() ? new java.util.HashMap<>(pages) : Map.of();
		pages.clear();
		com.google.gson.JsonObject mine = file().has(profile) && file().get(profile).isJsonObject() ? file().getAsJsonObject(profile) : null;
		if (mine != null) {
			for (Map.Entry<String, com.google.gson.JsonElement> page : mine.entrySet()) {
				if (page.getValue().isJsonArray()) pages.put(page.getKey(), decodePage(page.getValue().getAsJsonArray(), mc.getConnection().registryAccess()));
			}
		}
		pages.putAll(unsaved);
		loadedFor = profile;
		dirtySince = unsaved.isEmpty() ? 0 : System.currentTimeMillis();
	}

	/** A page's items as JSON (null for an empty slot). Public for the self-test. */
	public static com.google.gson.JsonArray encodePage(List<ItemStack> items, net.minecraft.core.HolderLookup.Provider registries) {
		var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registries);
		com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
		for (ItemStack s : items) {
			arr.add(s.isEmpty() ? com.google.gson.JsonNull.INSTANCE
					: ItemStack.OPTIONAL_CODEC.encodeStart(ops, s).result().orElse(com.google.gson.JsonNull.INSTANCE));
		}
		return arr;
	}

	/** Reads a page back; an item that can't be read (another Minecraft version) becomes an empty slot. Public for the self-test. */
	public static List<ItemStack> decodePage(com.google.gson.JsonArray arr, net.minecraft.core.HolderLookup.Provider registries) {
		var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registries);
		List<ItemStack> items = new ArrayList<>();
		for (com.google.gson.JsonElement item : arr) {
			ItemStack s = ItemStack.EMPTY;
			if (!item.isJsonNull()) {
				try {
					s = ItemStack.OPTIONAL_CODEC.parse(ops, item).result().orElse(ItemStack.EMPTY);
				} catch (RuntimeException e) {
					// leave the slot empty
				}
			}
			items.add(s);
		}
		return items;
	}

	private static com.google.gson.JsonObject file() {
		if (saved == null) {
			saved = new com.google.gson.JsonObject();
			try {
				if (java.nio.file.Files.exists(FILE)) {
					com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(FILE));
					if (root.isJsonObject() && root.getAsJsonObject().has("profiles")) saved = root.getAsJsonObject().getAsJsonObject("profiles");
				}
			} catch (Exception e) {
				com.sbrat.SkyTools.LOGGER.warn("Could not read the storage memory: {}", e.toString());
			}
		}
		return saved;
	}

	/** Writes this profile's pages to disk: encoded now, written in the background unless {@code now}. */
	private static void save(net.minecraft.core.HolderLookup.Provider registries, String profile, boolean now) {
		dirtySince = 0;
		com.google.gson.JsonObject mine = new com.google.gson.JsonObject();
		for (Map.Entry<String, List<ItemStack>> page : pages.entrySet()) mine.add(page.getKey(), encodePage(page.getValue(), registries));
		file().add(profile, mine);
		com.google.gson.JsonObject root = new com.google.gson.JsonObject();
		root.addProperty("version", 1);
		root.add("profiles", file().deepCopy());
		String json = GSON.toJson(root);
		Runnable write = () -> {
			try {
				java.nio.file.Files.createDirectories(FILE.getParent());
				java.nio.file.Path tmp = FILE.resolveSibling("storage.json.tmp");
				java.nio.file.Files.writeString(tmp, json);
				java.nio.file.Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
			} catch (Exception e) {
				com.sbrat.SkyTools.LOGGER.warn("Could not save the storage memory: {}", e.toString());
			}
		};
		if (now) write.run();
		else java.util.concurrent.CompletableFuture.runAsync(write);
	}

	private static void drawPreview(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			if (mx < x || mx >= x + 16 || my < y || my >= y + 16 || !slot.hasItem()) continue;
			String key = keyForItem(SkyblockItems.name(slot.getItem()).trim());
			List<ItemStack> items = key == null ? null : pages.get(key);
			if (items == null) return;
			List<ItemStack> shown = new ArrayList<>();
			for (ItemStack s : items) {
				String id = SkyblockItems.skyblockId(s);
				// Hypixel's own controls (glass panes, arrows) have no SkyBlock ID and a pane/arrow look; keep real items.
				if (!s.isEmpty() && !(id.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("stained_glass_pane"))) shown.add(s);
				else shown.add(ItemStack.EMPTY);
			}
			// Drop trailing empties and the first row if it's just controls.
			int cols = 9, rows = (int) Math.ceil(shown.size() / 9.0);
			int pw = cols * 18 + 8, ph = rows * 18 + 8;
			int px = Math.min(mx + 12, screen.width - pw - 2), py = Math.max(2, Math.min(my - ph / 2, screen.height - ph - 2));
			g.nextStratum();
			Theme.panel(g, px, py, pw, ph, 0xF0101018);
			Theme.outline(g, px, py, pw, ph, Theme.withAlpha(Theme.ACCENT, 0xAA));
			for (int i = 0; i < shown.size(); i++) {
				ItemStack s = shown.get(i);
				int sx = px + 4 + (i % cols) * 18, sy = py + 4 + (i / cols) * 18;
				g.fill(sx, sy, sx + 16, sy + 16, 0x30FFFFFF);
				if (!s.isEmpty()) {
					g.item(s, sx, sy);
					g.itemDecorations(Minecraft.getInstance().font, s, sx, sy);
				}
			}
			return;
		}
	}

	/** Every remembered page, ender chest pages first then backpacks, in number order ("ec1", "bp3"…). */
	public static java.util.SortedMap<String, List<ItemStack>> pages() {
		java.util.TreeMap<String, List<ItemStack>> out = new java.util.TreeMap<>(java.util.Comparator
				.comparing((String k) -> k.startsWith("ec") ? 0 : 1).thenComparingInt(k -> Integer.parseInt(k.substring(2))));
		out.putAll(pages);
		return out;
	}

	/** For the self-test. */
	public static void rememberForTest(String key, List<ItemStack> items) {
		pages.put(key, items);
	}

	/** For the self-test. */
	public static int remembered() {
		return pages.size();
	}
}
