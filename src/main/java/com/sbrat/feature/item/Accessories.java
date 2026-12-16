package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Accessory helper: SB-Rat remembers the accessories it sees in your Accessory Bag, and Tools › Missing accessories lists the
 * cheapest ones you don't have yet (skipping lower tiers of a family you already own, e.g. Talisman when you have
 * the Ring).
 */
public final class Accessories {
	private static final Pattern BAG = Pattern.compile("^(?:\\(\\d+/\\d+\\) )?Accessory Bag$");
	private static final String[] TIERS = {"_TALISMAN", "_RING", "_ARTIFACT", "_RELIC"};

	private Accessories() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || !BAG.matcher(Text.strip(screen.getTitle()).trim()).matches()) return;
			ScreenEvents.afterTick(screen).register(s -> {
				List<String> owned = SkyToolsConfig.get().items.ownedAccessories;
				boolean changed = false;
				for (Slot slot : container.getMenu().slots) {
					if (slot.container instanceof Inventory) break;
					String id = SkyblockItems.skyblockId(slot.getItem());
					if (!id.isEmpty() && !owned.contains(id)) {
						owned.add(id);
						changed = true;
					}
				}
				if (changed) SkyToolsConfig.save();
			});
		});
	}

	/** The family an accessory belongs to ("SPEED_RING" -> "SPEED"). Public for the self-test. */
	public static String family(String id) {
		for (String t : TIERS) if (id.endsWith(t)) return id.substring(0, id.length() - t.length());
		return id;
	}

	/** 0 talisman .. 3 relic, -1 if the ID has no tier suffix. */
	static int tier(String id) {
		for (int i = 0; i < TIERS.length; i++) if (id.endsWith(TIERS[i])) return i;
		return -1;
	}

	/**
	 * Accessories you don't have, from the candidates: a lower or equal tier of a family you own is skipped, a
	 * higher tier is kept (it's an upgrade). Public for the self-test.
	 */
	public static List<String> missing(Collection<String> all, Collection<String> owned) {
		java.util.Map<String, Integer> bestOwned = new java.util.HashMap<>();
		for (String o : owned) bestOwned.merge(family(o), tier(o), Math::max);
		List<String> out = new ArrayList<>();
		for (String id : all) {
			if (owned.contains(id)) continue;
			Integer have = bestOwned.get(family(id));
			if (have != null && (tier(id) < 0 || tier(id) <= have)) continue;
			out.add(id);
		}
		return out;
	}

	/** Tools › Missing accessories: the cheapest accessories you're missing. */
	public static void show() {
		List<String> owned = SkyToolsConfig.get().items.ownedAccessories;
		if (owned.isEmpty()) {
			Notify.chat(Component.literal("Open your Accessory Bag (every page) once so SB-Rat knows what you have.").withStyle(ChatFormatting.YELLOW));
			return;
		}
		List<String> all = new ArrayList<>();
		for (ItemRepo.Info info : ItemRepo.all()) if ("ACCESSORY".equals(info.category())) all.add(info.id());
		record Priced(String id, double price) {}
		List<Priced> priced = new ArrayList<>();
		for (String id : missing(all, owned)) {
			double p = Prices.lowestBin(id);
			if (Double.isNaN(p)) {
				var bz = Prices.bazaar(id);
				p = bz != null && bz.instaBuy() > 0 ? bz.instaBuy() : Double.NaN;
			}
			if (!Double.isNaN(p)) priced.add(new Priced(id, p));
		}
		priced.sort((a, b) -> Double.compare(a.price(), b.price()));
		Notify.chat(Component.literal("Cheapest accessories you're missing").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
				.append(Component.literal("  (" + owned.size() + " known in your bag)").withStyle(ChatFormatting.DARK_GRAY)));
		for (int i = 0; i < Math.min(12, priced.size()); i++) {
			Priced p = priced.get(i);
			Notify.chat(Component.literal("  " + ItemRepo.displayName(p.id())).withStyle(ChatFormatting.WHITE)
					.append(Component.literal("  " + Numbers.coins(p.price())).withStyle(ChatFormatting.GOLD)));
		}
		if (priced.isEmpty()) Notify.chat(Component.literal("  Nothing missing that's for sale.").withStyle(ChatFormatting.GREEN));
	}

	public static void reset() {
		SkyToolsConfig.get().items.ownedAccessories.clear();
		SkyToolsConfig.save();
		Notify.chat("Okay, SB-Rat forgot your accessories. Open your Accessory Bag again to fill it back in.");
	}
}
