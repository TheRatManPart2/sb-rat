package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hover the name of an item you got in chat to see its tooltip: drops, slayer and dungeon loot, reward lists, pests,
 * shards, gemstones... ({@link LootLine} finds the names; fishing is in CatchTooltips).
 * The tooltip is worked out when you hover: if the item is in your inventory you get its real tooltip (the
 * newest one if you have several); otherwise its name, rarity and prices from the item list.
 */
public final class DropTooltips {
	public static final Pattern DROP = Pattern.compile("^(?:RARE DROP!|VERY RARE DROP!|CRAZY RARE DROP!|INSANE DROP!|PRAY TO RNGESUS DROP!"
			+ "|RNGESUS INCARNATE DROP!|PET DROP!|SPECIAL DROP!) (.+?)(?: \\(\\+[\\d,.]+%? ?(?:✯ ?)?Magic Find\\))?$");
	private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
	/** "Couture Rune I", "Smite VI" */
	private static final Pattern LEVELED = Pattern.compile("^(?:◆ )?(.+?)( Rune)?(?: ([IVX]+))?$");
	private static final Pattern ESSENCE = Pattern.compile("^(\\w+) Essence$");
	/** What drop lines also give that isn't an item. */
	private static final Pattern NOT_ITEMS = Pattern.compile("(?i)(?:.* )?(?:coins?|xp|exp|experience|bits|loot|(?:mithril|gemstone|glacite) powder)");
	private static final Pattern DUG = Pattern.compile("^You dug out (?:an? )?(.+?)!?$");
	/** Marks the chat tooltip's stand-in item, so the tooltip hook knows to look for the real one. */
	private static final String MARKER = "sbrat_drop";
	/** The name from the chat line, kept on the stand-in so the real item can be found by name too. */
	private static final String NAME_KEY = "sbrat_drop_name";

	private DropTooltips() {}

	/** Registered after the price tooltip so it can swap the whole tooltip for the real item's. */
	public static void init() {
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.dropTooltips || !SkyblockState.onHypixel()) return message;
			return withHovers(message);
		});
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyblockItems.customData(stack).contains(MARKER)) return;
			CompoundTag data = SkyblockItems.customData(stack);
			ItemStack real = newestInInventory(SkyblockItems.priceId(stack), data.getStringOr(NAME_KEY, ""));
			if (real.isEmpty()) return;
			Minecraft mc = Minecraft.getInstance();
			List<Component> realLines = real.getTooltipLines(context, mc.player, flag);
			lines.clear();
			lines.addAll(realLines);
		});
	}

	/** The message with a hover on each item its lines say you got. Public for the self-test. */
	public static Component withHovers(Component message) {
		String raw = Text.raw(message);
		Component out = message;
		int start = 0, added = 0; // each hover put on can add color codes, which moves what comes after it
		for (String line : raw.split("\n", -1)) {
			LootLine.Found found = LootLine.find(Text.strip(line));
			if (found != null) {
				for (String name : found.names()) {
					HoverEvent hover = hoverFor(name, message, found.pet(), found.sure());
					if (hover == null) continue;
					int at = line.indexOf(name), from = start + added + Math.max(0, at), to = at < 0 ? from + line.length() : from + name.length();
					int before = Text.raw(out).length();
					// Keep a hover Hypixel put there itself, unless it's a drop line, where ours says more.
					out = Text.restyle(out, from, to, s -> s.getHoverEvent() == null || found.sure() ? s.withHoverEvent(hover) : s);
					added += Text.raw(out).length() - before;
					break;
				}
			}
			start += line.length() + 1;
		}
		return out;
	}

	/** The item's name in a drop line, or null if it isn't one. Public for the self-test. */
	public static String dropName(String plain) {
		Matcher m = DROP.matcher(plain.trim());
		if (!m.matches()) return null;
		String s = m.group(1).trim();
		Matcher dug = DUG.matcher(s);
		if (dug.matches()) s = dug.group(1).trim();
		if (s.startsWith("(") && s.endsWith(")")) s = s.substring(1, s.length() - 1).trim();
		s = s.replaceFirst("^\\d+x ", "").replaceFirst(" x\\d+$", "").trim();
		return s.isEmpty() ? null : s;
	}

	/** The SkyBlock id for a dropped item's name ("◆ Ice Rune I" is tried with and without the ◆), or empty. */
	public static String idFor(String name) {
		List<String> variants = nameVariants(name);
		for (String n : variants) {
			String id = ItemRepo.idByName(n);
			if (id.isEmpty() && n.endsWith(" Shard")) id = shardId(n);
			if (!id.isEmpty()) return id;
		}
		// Hypixel's IDs are mostly the name in capitals ("Fel Pearl" -> FEL_PEARL), even when the name in the
		// item list is written differently.
		for (String n : variants) {
			String guess = guessId(n);
			if (!guess.isEmpty() && ItemRepo.get(guess) != null) return guess;
		}
		return "";
	}

	/** "Fel Pearl" -> "FEL_PEARL". Public for the tests. */
	public static String guessId(String name) {
		return name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
	}

	/**
	 * The ways a drop's name may be written in the item list, best first: as it is, without the "◆ " of runes,
	 * without a pet's "[Lvl 1] ", the book inside "Enchanted Book (...)", and without a trailing " Pet". Public for
	 * the tests.
	 */
	public static List<String> nameVariants(String name) {
		java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
		String n = name.trim();
		out.add(n);
		if (n.startsWith("◆ ")) out.add(n = n.substring(2).trim());
		String noLevel = n.replaceFirst("^\\[Lvl \\d+] ", "");
		if (!noLevel.equals(n)) out.add(n = noLevel);
		Matcher book = BOOK.matcher(n);
		if (book.matches()) out.add(book.group(1).trim());
		if (n.endsWith(" Pet")) out.add(n.substring(0, n.length() - 4).trim());
		out.remove("");
		return List.copyOf(out);
	}

	/** Hunting shards ("Revenant Shard") by their bazaar ID, or listed under their bare name; empty if neither. */
	private static String shardId(String name) {
		String bare = name.substring(0, name.length() - " Shard".length()).trim();
		if (bare.isEmpty()) return "";
		String known = com.sbrat.feature.hunting.Shards.bazaarId(bare);
		if (ItemRepo.get(known) != null || com.sbrat.data.Prices.bazaar(known) != null) return known;
		String id = ItemRepo.idByName(bare);
		return id.startsWith("SHARD_") ? id : "";
	}

	/** The chat hover for a dropped item, or null. Public for the self-test. */
	public static HoverEvent hoverFor(String id) {
		return hoverFor(id, "");
	}

	/**
	 * The chat hover for a dropped item. With no known id (an item missing from Hypixel's item list, like some
	 * dungeon drops) it still shows the item: named as in chat, and swapped for the real one once it's in your
	 * inventory, matched by its guessed id or its name.
	 */
	public static HoverEvent hoverFor(String id, String name) {
		try {
			ItemStack stand = standIn(id.isEmpty() ? guessId(name) : id, name);
			return stand.isEmpty() ? null : new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(stand));
		} catch (RuntimeException e) {
			return null; // items can't be built yet (no world loaded): leave the chat line as it is
		}
	}

	/**
	 * The chat hover for an item named in a chat line, which also tells its color and, for pets, its rarity. Null when
	 * no such item is known, unless the line is {@code sure} to name one: then it's shown by its name.
	 */
	private static HoverEvent hoverFor(String name, Component message, boolean pet, boolean sure) {
		if (NOT_ITEMS.matcher(name).matches()) return null;
		try {
			ItemStack stand = ItemStack.EMPTY;
			if (pet || name.startsWith("[Lvl ")) {
				String bare = nameVariants(name).getLast();
				stand = petStandIn(com.sbrat.feature.profit.ProfitTracker.petId(bare, message), bare);
				if (!sure && !priced(stand)) stand = ItemStack.EMPTY;
			}
			if (stand.isEmpty()) {
				String id = idFor(name);
				Matcher essence = ESSENCE.matcher(name);
				if (id.isEmpty() && essence.matches()) {
					String known = "ESSENCE_" + essence.group(1).toUpperCase(Locale.ROOT);
					if (com.sbrat.data.Prices.bazaar(known) != null) id = known;
				}
				if (!id.isEmpty()) stand = standIn(id, name);
				else {
					stand = standIn(guessId(name), name);
					// A reward list may say only "Smite VI" for the book.
					if (!priced(stand)) {
						ItemStack book = standIn(guessId(name), "Enchanted Book (" + name + ")");
						if (priced(book)) stand = book;
						else if (!sure) return null;
					}
				}
				if (id.isEmpty()) {
					int color = nameColor(name, message);
					stand.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false).withColor(color)));
				}
			}
			return stand.isEmpty() ? null : new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(stand));
		} catch (RuntimeException e) {
			return null; // same as above
		}
	}

	private static boolean priced(ItemStack stand) {
		if (stand.isEmpty()) return false;
		String id = SkyblockItems.priceId(stand);
		return com.sbrat.data.Prices.bazaar(id) != null || !Double.isNaN(com.sbrat.data.Prices.lowestBin(id));
	}

	/** A pet by its price ID ("BABY_YETI;3"), stored like Hypixel stores pets so the price lines work. Public for the self-test. */
	public static ItemStack petStandIn(String petId, String name) {
		int semi = petId.indexOf(';');
		if (semi < 0) return ItemStack.EMPTY;
		String tier = SkyblockItems.RARITIES.get(Integer.parseInt(petId.substring(semi + 1)));
		int color = SkyblockItems.rarityColor(tier);
		ItemStack s = new ItemStack(Items.PAPER);
		CompoundTag data = new CompoundTag();
		data.putString("id", "PET");
		data.putString("petInfo", "{\"type\":\"" + petId.substring(0, semi) + "\",\"tier\":\"" + tier + "\"}");
		data.putBoolean(MARKER, true);
		CustomData.set(DataComponents.CUSTOM_DATA, s, data);
		s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false).withColor(color)));
		s.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Not in your inventory right now").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.DARK_GRAY)),
				Component.empty(),
				Component.literal(tier + " PET").withStyle(st -> st.withItalic(false).withBold(true).withColor(color)))));
		return s;
	}

	/** The color a name has in a chat line, white if it can't be told. Public for the self-test. */
	public static int nameColor(String name, Component message) {
		java.util.Optional<Integer> color = message.visit((style, text) -> {
			int i = text.indexOf(name);
			if (i < 0) return java.util.Optional.empty();
			String codes = Text.legacyCodesBefore(text, i);
			ChatFormatting code = codes.isEmpty() ? null : ChatFormatting.getByCode(codes.charAt(1));
			var legacy = code == null ? null : net.minecraft.network.chat.TextColor.fromLegacyFormat(code);
			if (legacy != null) return java.util.Optional.of(legacy.getValue());
			return java.util.Optional.of(style.getColor() == null ? 0xFFFFFF : style.getColor().getValue());
		}, net.minecraft.network.chat.Style.EMPTY);
		return color.orElse(0xFFFFFF);
	}

	/** A rune's or enchanted book's data the way Hypixel stores it, so its price is found; null for anything else. */
	private static CompoundTag runeOrBook(String name) {
		Matcher book = BOOK.matcher(name);
		boolean isBook = book.matches();
		Matcher m = LEVELED.matcher(isBook ? book.group(1) : name);
		if (!m.matches() || isBook == (m.group(2) != null)) return null;
		String type = guessId(m.group(1).replace("'", "")).toLowerCase(Locale.ROOT);
		if (isBook && type.equals("duplex")) type = "reiterate"; // its old name, still used by the bazaar
		int level = m.group(3) == null ? 1 : com.sbrat.util.Numbers.roman(m.group(3));
		if (type.isEmpty() || level <= 0) return null;
		if (isBook && com.sbrat.data.Prices.bazaar("ENCHANTMENT_ULTIMATE_" + type.toUpperCase(Locale.ROOT) + "_" + level) != null) type = "ultimate_" + type;
		CompoundTag levels = new CompoundTag(), data = new CompoundTag();
		levels.putInt(type, level);
		data.putString("id", isBook ? "ENCHANTED_BOOK" : "RUNE");
		data.put(isBook ? "enchantments" : "runes", levels);
		return data;
	}

	/** What the tooltip shows until the real item is in your inventory: name, rarity line, and SB-Rat's prices. */
	private static ItemStack standIn(String id, String name) {
		if (id.isEmpty()) return ItemStack.EMPTY;
		ItemRepo.Info info = ItemRepo.get(id);
		ItemStack s = (info != null ? LegacyItems.icon(id) : new ItemStack(Items.PAPER)).copy();
		CompoundTag data = info == null ? runeOrBook(name) : null;
		if (data == null) {
			data = SkyblockItems.customData(s).copy();
			data.putString("id", id);
		}
		data.putBoolean(MARKER, true);
		if (!name.isEmpty()) data.putString(NAME_KEY, name);
		CustomData.set(DataComponents.CUSTOM_DATA, s, data);
		if (info == null) {
			s.set(DataComponents.CUSTOM_NAME, Component.literal(name.isEmpty() ? id : name)
					.withStyle(st -> st.withItalic(false).withColor(ChatFormatting.WHITE)));
			s.set(DataComponents.LORE, new ItemLore(List.of(
					Component.literal("Not in your inventory right now").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.DARK_GRAY)))));
		} else if (!info.tier().isEmpty()) {
			String kind = (info.tier() + " " + (info.category() == null ? "" : info.category().replace('_', ' '))).trim().toUpperCase(Locale.ROOT);
			int color = SkyblockItems.rarityColor(info.tier());
			s.set(DataComponents.LORE, new ItemLore(List.of(
					Component.literal("Not in your inventory right now").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.DARK_GRAY)),
					Component.empty(),
					Component.literal(kind).withStyle(st -> st.withItalic(false).withBold(true).withColor(color)))));
		}
		return s;
	}

	/**
	 * The item with this price ID (or, failing that, this name) in your inventory, the newest if there are several (by
	 * Hypixel's timestamp).
	 */
	private static ItemStack newestInInventory(String id, String name) {
		ItemStack byId = newestInInventory(s -> !id.isEmpty() && id.equals(SkyblockItems.priceId(s)));
		if (!byId.isEmpty() || name.isEmpty()) return byId;
		return newestInInventory(s -> name.equalsIgnoreCase(Text.strip(s.getHoverName())));
	}

	private static ItemStack newestInInventory(java.util.function.Predicate<ItemStack> wanted) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return ItemStack.EMPTY;
		var inv = mc.player.getInventory();
		ItemStack best = ItemStack.EMPTY;
		long bestAt = Long.MIN_VALUE;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || !wanted.test(s)) continue;
			long at = SkyblockItems.customData(s).getLongOr("timestamp", 0L);
			if (best.isEmpty() || at > bestAt) {
				best = s;
				bestAt = at;
			}
		}
		return best;
	}
}
