package com.sbrat.feature.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Recipes;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Museum helper: SB-Rat reads your museum pages as you look through them (a grey dye = not donated yet), puts
 * "Not in your museum yet" on those items wherever you see them, and Tools › Museum donations lists the cheapest ones to donate.
 * Armor sets come from the NotEnoughUpdates repo's museum list.
 */
public final class Museum {
	private static final String DATA = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/museum.json";
	/** NEU's museum list: set id -> pieces, piece -> set id, renamed sets, and the museum XP of each item or set. */
	public record Data(Map<String, List<String>> sets, Map<String, String> pieceToSet, Map<String, String> setExceptions,
					   Map<String, Integer> xp) {}

	private static volatile Data data = new Data(Map.of(), Map.of(), Map.of(), Map.of());
	private static volatile boolean loading;

	private Museum() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || !isMuseum(Text.strip(screen.getTitle()))) return;
			load();
			ScreenEvents.afterTick(screen).register(s -> read(container));
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!SkyToolsConfig.get().items.museumTooltip || !SkyblockState.inSkyblock()) return;
			if (notDonated(SkyblockItems.skyblockId(stack))) {
				lines.add(Component.literal("Not in your museum yet").withStyle(ChatFormatting.DARK_AQUA));
			}
			if (SkyToolsConfig.get().items.museumPrices && inMuseumScreen()) priceLines(stack, lines);
		});
	}

	/** One of your own museum's pages ("Museum ➜ Weapons", "Your Museum"…), not someone else's. Public for the self-test. */
	public static boolean isMuseum(String title) {
		return title.contains("Museum") && !title.contains("'s Museum");
	}

	private static boolean inMuseumScreen() {
		var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
		return screen instanceof AbstractContainerScreen<?> && isMuseum(Text.strip(screen.getTitle()));
	}

	/** On a museum page: what the hovered item (or whole armor set) costs to buy, its museum XP and coins per XP. */
	private static void priceLines(ItemStack stack, List<Component> lines) {
		if (stack.isEmpty()) return;
		load();
		String id = idFor(stack, SkyblockItems.name(stack).trim());
		if (id.isEmpty()) return;
		double cost = price(id);
		int xp = data.xp().getOrDefault(id, 0);
		lines.addAll(estimateLines(cost, xp, data.sets().containsKey(id) ? data.sets().get(id).size() : 0));
	}

	/** The tooltip lines for a museum item's estimate; empty if it has no price. Public for the self-test. */
	public static List<Component> estimateLines(double cost, int xp, int setPieces) {
		if (Double.isNaN(cost) || cost <= 0) return List.of();
		List<Component> out = new ArrayList<>();
		out.add(Component.empty());
		out.add(Component.literal("Museum estimate: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(cost)).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(setPieces > 0 ? " (" + setPieces + " pieces)" : "").withStyle(ChatFormatting.DARK_GRAY)));
		if (xp > 0) {
			out.add(Component.literal("Museum XP: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.valueOf(xp)).withStyle(ChatFormatting.AQUA))
					.append(Component.literal(" (" + Numbers.coins(cost / xp) + " per XP)").withStyle(ChatFormatting.DARK_GRAY)));
		}
		return out;
	}

	private static void load() {
		if (!data.sets().isEmpty() || loading) return;
		loading = true;
		Http.get(URI.create(DATA)).thenAccept(body -> data = parse(body)).exceptionally(e -> {
			SkyTools.LOGGER.warn("Couldn't load the museum list: {}", e.toString());
			return null;
		}).whenComplete((a, b) -> loading = false);
	}

	/** Reads the armor sets out of NEU's museum.json. Public for the self-test. */
	public static Data parse(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		Map<String, List<String>> s = new HashMap<>();
		Map<String, String> p = new HashMap<>();
		if (o.has("sets_to_items")) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("sets_to_items").entrySet()) {
				List<String> pieces = new ArrayList<>();
				for (JsonElement piece : e.getValue().getAsJsonArray()) {
					pieces.add(piece.getAsString());
					p.put(piece.getAsString(), e.getKey());
				}
				s.put(e.getKey(), List.copyOf(pieces));
			}
		}
		Map<String, String> ex = new HashMap<>();
		if (o.has("set_exceptions")) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("set_exceptions").entrySet()) ex.put(e.getKey(), e.getValue().getAsString());
		}
		Map<String, Integer> xp = new HashMap<>();
		if (o.has("itemToXp")) {
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("itemToXp").entrySet()) {
				if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) xp.put(e.getKey(), e.getValue().getAsInt());
			}
		}
		return new Data(Map.copyOf(s), Map.copyOf(p), Map.copyOf(ex), Map.copyOf(xp));
	}

	/** The set id for an armor set's name on the museum page ("Superior Dragon Armor" -> SUPERIOR_DRAGON_ARMOR), or "". Public for the self-test. */
	public static String setId(String displayName, Data d) {
		String key = displayName.replace("'s", "").replace("- ", "").toLowerCase(Locale.ROOT).trim();
		for (String suffix : new String[]{" armor", " equipment", " set"}) {
			if (key.endsWith(suffix)) key = key.substring(0, key.length() - suffix.length());
		}
		key = key.replace(' ', '_').toUpperCase(Locale.ROOT);
		key = d.setExceptions().getOrDefault(key, key);
		if (d.sets().containsKey(key)) return key;
		if (d.sets().containsKey(key + "_ARMOR")) return key + "_ARMOR";
		return "";
	}

	/** The museum id for what a slot shows: an item id, a set id, or "". */
	private static String idFor(ItemStack stack, String name) {
		Data d = data;
		String id = SkyblockItems.skyblockId(stack);
		if (!id.isEmpty()) return d.pieceToSet().getOrDefault(id, id);
		String byName = ItemRepo.idByName(name);
		if (!byName.isEmpty()) return d.pieceToSet().getOrDefault(byName, byName);
		return setId(name, d);
	}

	private static void read(AbstractContainerScreen<?> container) {
		List<String> missing = SkyToolsConfig.get().items.museumMissing;
		boolean changed = false;
		for (Slot slot : container.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			if (!validSlot(slot.index)) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			String id = idFor(stack, SkyblockItems.name(stack).trim());
			if (id.isEmpty()) continue;
			boolean isMissing = path.equals("gray_dye");
			if (isMissing && !missing.contains(id)) {
				missing.add(id);
				changed = true;
			} else if (!isMissing && missing.remove(id)) {
				changed = true; // donated now (the item itself, or a lime dye while it's lent out)
			}
		}
		if (changed) SkyToolsConfig.save();
	}

	/** Item slots on a museum page (the border holds the menu buttons). Public for the self-test. */
	public static boolean validSlot(int slot) {
		int col = slot % 9;
		return slot >= 9 && slot <= 44 && col >= 1 && col <= 7;
	}

	/** Whether you've seen this item (or the set it belongs to) as not donated. */
	public static boolean notDonated(String id) {
		if (id.isEmpty()) return false;
		List<String> missing = SkyToolsConfig.get().items.museumMissing;
		if (missing.isEmpty()) return false;
		if (data.sets().isEmpty()) load();
		return missing.contains(id) || missing.contains(data.pieceToSet().getOrDefault(id, ""));
	}

	private static double price(String id) {
		List<String> pieces = data.sets().get(id);
		if (pieces == null) return Recipes.buyPrice(id);
		double total = 0;
		for (String piece : pieces) {
			double p = Recipes.buyPrice(piece);
			if (Double.isNaN(p)) return Double.NaN;
			total += p;
		}
		return total;
	}

	private static String nameOf(String id) {
		if (!data.sets().containsKey(id)) return ItemRepo.displayName(id);
		StringBuilder out = new StringBuilder();
		for (String w : id.split("_")) {
			if (!out.isEmpty()) out.append(' ');
			out.append(w.charAt(0)).append(w.substring(1).toLowerCase(Locale.ROOT));
		}
		return out.toString();
	}

	/** Tools › Museum donations: the cheapest things you haven't donated. */
	public static void show() {
		List<String> missing = SkyToolsConfig.get().items.museumMissing;
		if (missing.isEmpty()) {
			Notify.chat(Component.literal("Look through your museum's pages once so SB-Rat knows what's missing.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		load();
		record Priced(String id, double price) {}
		List<Priced> priced = new ArrayList<>();
		for (String id : missing) {
			double p = price(id);
			if (!Double.isNaN(p)) priced.add(new Priced(id, p));
		}
		priced.sort((a, b) -> Double.compare(a.price(), b.price()));
		Notify.chat(Component.literal("Cheapest museum donations you're missing").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("  (" + missing.size() + " seen missing)").withStyle(ChatFormatting.DARK_GRAY)));
		for (int i = 0; i < Math.min(12, priced.size()); i++) {
			Priced p = priced.get(i);
			int xp = data.xp().getOrDefault(p.id(), 0);
			Notify.chat(Component.literal("  " + nameOf(p.id())).withStyle(ChatFormatting.WHITE)
					.append(Component.literal("  " + Numbers.coins(p.price())).withStyle(ChatFormatting.GOLD))
					.append(Component.literal(xp > 0 ? "  " + xp + " XP" : "").withStyle(ChatFormatting.AQUA)));
		}
		if (priced.isEmpty()) Notify.chat(Component.literal("  None of them are for sale right now.").withStyle(ChatFormatting.GRAY));
	}

	public static void reset() {
		SkyToolsConfig.get().items.museumMissing.clear();
		SkyToolsConfig.save();
		Notify.chat("Okay, SB-Rat forgot your museum. Flip through its pages again to fill it back in.");
	}
}
