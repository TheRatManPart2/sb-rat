package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.AccessoryBook;
import com.sbrat.data.ItemRepo;
import com.sbrat.util.Profile;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers what's in your Accessory Bag, page by page and per profile, for the missing accessories list and the
 * upgrade advisor (Tools › Money).
 */
public final class Accessories {
	private static final Pattern BAG = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\) )?Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$");
	private static final Pattern POWER = Pattern.compile("(?:Accessory|Magical) Power: \\+(\\d+)");
	private static final String[] TIERS = {"_TALISMAN", "_RING", "_ARTIFACT", "_RELIC"};

	/** An accessory in your bag. {@code rarity} is what it is now, with the Recombobulator. */
	public record Owned(String id, String rarity, boolean recombobulated, int power) {
		/** The line it's saved as: "SPEED_RING RARE 8 r". */
		public String save() {
			return id + " " + rarity.replace(' ', '_') + " " + power + (recombobulated ? " r" : "");
		}

		/** Reads {@link #save}, or null. */
		public static Owned read(String line) {
			String[] p = line == null ? new String[0] : line.split(" ");
			if (p.length < 3 || !p[2].matches("\\d{1,4}")) return null;
			return new Owned(p[0], p[1].replace('_', ' '), p.length > 3, Integer.parseInt(p[2]));
		}

		/** An accessory SB-Rat only knows the ID of, and maybe whether it's recombobulated. */
		public static Owned plain(String id, boolean recombobulated) {
			AccessoryBook.Accessory a = info(id);
			String rarity = a == null ? "" : recombobulated ? AccessoryBook.recombobulated(a.rarity()) : a.rarity();
			return new Owned(id, rarity, recombobulated, recombobulated || a == null ? AccessoryBook.power(id, rarity) : a.power());
		}
	}

	private Accessories() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			Matcher m = BAG.matcher(Text.strip(screen.getTitle()).trim());
			if (!m.matches()) return;
			int at = m.group(1) != null ? 1 : 3; // the page number is in front, or behind like in Hypixel's other menus
			int page = m.group(at) == null ? 1 : Integer.parseInt(m.group(at)), pages = m.group(at) == null ? 1 : Integer.parseInt(m.group(at + 1));
			ScreenEvents.afterTick(screen).register(s -> readPage(container, page, pages));
		});
	}

	private static void readPage(AbstractContainerScreen<?> container, int page, int pages) {
		if (com.sbrat.util.Locraw.mode().equalsIgnoreCase("rift")) return; // it only shows the ones that work there
		List<String> found = new ArrayList<>();
		boolean loaded = false;
		for (Slot slot : container.getMenu().slots) {
			if (slot.container instanceof Inventory) break;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			loaded = true;
			String id = SkyblockItems.skyblockId(stack);
			if (!id.isEmpty()) found.add(read(stack, id).save());
		}
		if (!loaded) return; // the items arrive a moment after the menu opens
		SkyToolsConfig.AccessoryBag bag = SkyToolsConfig.get().items.accessoryBags.computeIfAbsent(Profile.name(), k -> new SkyToolsConfig.AccessoryBag());
		boolean changed = bag.count != pages | bag.pages.keySet().removeIf(p -> p > pages);
		bag.count = pages;
		if (!found.equals(bag.pages.put(page, found)) || changed) SkyToolsConfig.save();
	}

	private static Owned read(ItemStack stack, String id) {
		String rarity = SkyblockItems.rarity(stack);
		int power = AccessoryBook.power(id, rarity);
		for (String line : SkyblockItems.lore(stack)) {
			Matcher m = POWER.matcher(line);
			if (m.find()) {
				power = Integer.parseInt(m.group(1));
				break;
			}
		}
		return new Owned(id, rarity, SkyblockItems.customData(stack).getIntOr("rarity_upgrades", 0) > 0, power);
	}

	private static SkyToolsConfig.AccessoryBag bag() {
		return SkyToolsConfig.get().items.accessoryBags.get(Profile.name());
	}

	/** What's in your bag on this profile, from the pages you've opened; empty if you haven't opened any. */
	public static List<Owned> owned() {
		SkyToolsConfig.AccessoryBag bag = bag();
		List<Owned> out = new ArrayList<>();
		if (bag != null) {
			for (List<String> page : bag.pages.values()) {
				for (String line : page) {
					Owned o = Owned.read(line);
					if (o != null) out.add(o);
				}
			}
		}
		return out;
	}

	/** {pages seen, pages there are} on this profile. */
	public static int[] pages() {
		SkyToolsConfig.AccessoryBag bag = bag();
		return bag == null ? new int[]{0, 0} : new int[]{bag.pages.size(), bag.count};
	}

	/** The accessory, also when it's newer than SB-Rat's list and only in Hypixel's; null if it isn't one. */
	public static AccessoryBook.Accessory info(String id) {
		AccessoryBook.Accessory a = AccessoryBook.get(id);
		if (a != null) return a;
		ItemRepo.Info i = ItemRepo.get(id);
		if (i == null || !"ACCESSORY".equals(i.category())) return null;
		String tier = i.tier().isEmpty() ? "COMMON" : i.tier();
		String family = family(id);
		for (AccessoryBook.Accessory other : AccessoryBook.all().values()) { // a new tier of a family that's already there
			if (tier(id) >= 0 && tier(other.id()) >= 0 && family(other.id()).equals(family)) {
				family = other.family();
				break;
			}
		}
		return new AccessoryBook.Accessory(id, tier, AccessoryBook.power(id, tier), family, Math.max(0, tier(id)), false);
	}

	/** The family an accessory belongs to, going by its ID ("SPEED_RING" -> "SPEED"). Public for the self-test. */
	public static String family(String id) {
		for (String t : TIERS) if (id.endsWith(t)) return id.substring(0, id.length() - t.length());
		return id;
	}

	private static int tier(String id) {
		for (int i = 0; i < TIERS.length; i++) if (id.endsWith(TIERS[i])) return i;
		return -1;
	}

	/** The best one you own of each family. Public for the tests. */
	public static Map<String, Owned> best(Collection<Owned> owned) {
		Map<String, Owned> best = new HashMap<>();
		for (Owned o : owned) {
			AccessoryBook.Accessory a = info(o.id());
			best.merge(a == null ? o.id() : a.family(), o, (x, y) -> y.power() > x.power() ? y : x);
		}
		return best;
	}

	/** The accessories you don't have: whole families, and better ones of a family you do have. Public for the self-test. */
	public static List<AccessoryBook.Accessory> missing(Collection<AccessoryBook.Accessory> all, Collection<Owned> owned) {
		Map<String, Integer> highest = new HashMap<>();
		for (Owned o : owned) {
			AccessoryBook.Accessory a = info(o.id());
			if (a != null) highest.merge(a.family(), a.tier(), Math::max);
		}
		List<AccessoryBook.Accessory> out = new ArrayList<>();
		for (AccessoryBook.Accessory a : all) {
			Integer have = highest.get(a.family());
			if (have == null || a.tier() > have) out.add(a);
		}
		return out;
	}

	public static void reset() {
		SkyToolsConfig.get().items.accessoryBags.clear();
		SkyToolsConfig.save();
		Notify.chat("Okay, SB-Rat forgot your accessories. Open your Accessory Bag again to fill it back in.");
	}
}
