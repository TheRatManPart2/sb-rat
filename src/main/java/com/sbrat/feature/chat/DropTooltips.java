package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hover the item's name in a RARE DROP! (or VERY RARE, CRAZY RARE, RNGesus, PET…) chat line to see its tooltip.
 * The tooltip is worked out when you hover: if the item is in your inventory you get its real tooltip (the
 * newest one if you have several); otherwise its name, rarity and prices from the item list.
 */
public final class DropTooltips {
	public static final Pattern DROP = Pattern.compile("^(?:RARE DROP!|VERY RARE DROP!|CRAZY RARE DROP!|INSANE DROP!|PRAY TO RNGESUS DROP!"
			+ "|RNGESUS INCARNATE DROP!|PET DROP!|SPECIAL DROP!) (.+?)(?: \\(\\+[\\d,.]+%? ?(?:✯ ?)?Magic Find\\))?$");
	private static final Pattern BOOK = Pattern.compile("^Enchanted Book \\((.+)\\)$");
	private static final Pattern DUG = Pattern.compile("^You dug out (?:an? )?(.+?)!?$");
	/** Marks the chat tooltip's stand-in item, so the tooltip hook knows to look for the real one. */
	private static final String MARKER = "sbrat_drop";

	private DropTooltips() {}

	/** Registered after the price tooltip so it can swap the whole tooltip for the real item's. */
	public static void init() {
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.dropTooltips || !SkyblockState.onHypixel()) return message;
			String name = dropName(plain);
			if (name == null) return message;
			String id = idFor(name);
			HoverEvent hover = id.isEmpty() ? unknownHover(name) : hoverFor(id);
			if (hover == null) return message;
			String raw = Text.raw(message);
			int at = raw.indexOf(name, Math.max(0, raw.indexOf("DROP!")));
			if (at < 0) return message.copy().withStyle(s -> s.getHoverEvent() == null ? s.withHoverEvent(hover) : s);
			return Text.restyle(message, at, at + name.length(), s -> s.withHoverEvent(hover));
		});
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			if (!SkyblockItems.customData(stack).contains(MARKER)) return;
			ItemStack real = newestInInventory(SkyblockItems.skyblockId(stack));
			if (real.isEmpty()) return;
			Minecraft mc = Minecraft.getInstance();
			List<Component> realLines = real.getTooltipLines(context, mc.player, flag);
			lines.clear();
			lines.addAll(realLines);
		});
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
		for (String n : nameVariants(name)) {
			String id = ItemRepo.idByName(n);
			if (id.isEmpty() && n.endsWith(" Shard")) id = shardId(n);
			if (!id.isEmpty()) return id;
		}
		return "";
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

	/** Hunting shards ("Revenant Shard") may be listed under their bare name or as SHARD_<NAME>; empty if neither. */
	private static String shardId(String name) {
		String bare = name.substring(0, name.length() - " Shard".length()).trim();
		if (bare.isEmpty()) return "";
		String guess = "SHARD_" + bare.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
		if (ItemRepo.get(guess) != null) return guess;
		String id = ItemRepo.idByName(bare);
		return id.startsWith("SHARD_") ? id : "";
	}

	/** The chat hover for a dropped item, or null. Public for the self-test. */
	public static HoverEvent hoverFor(String id) {
		try {
			ItemStack stand = standIn(id);
			return stand.isEmpty() ? null : new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(stand));
		} catch (RuntimeException e) {
			return null; // items can't be built yet (no world loaded): leave the chat line as it is
		}
	}

	/** For a drop SB-Rat can't find in the item list: still show its name, so hovering it always does something. */
	private static HoverEvent unknownHover(String name) {
		return new HoverEvent.ShowText(Component.literal(name).withStyle(ChatFormatting.WHITE)
				.append(Component.literal("\nSB-Rat has no item info for this drop yet.").withStyle(ChatFormatting.DARK_GRAY)));
	}

	/** What the tooltip shows until the real item is in your inventory: name, rarity line, and SB-Rat's prices. */
	private static ItemStack standIn(String id) {
		ItemStack s = LegacyItems.icon(id).copy();
		ItemRepo.Info info = ItemRepo.get(id);
		CompoundTag data = SkyblockItems.customData(s).copy();
		data.putString("id", id);
		data.putBoolean(MARKER, true);
		CustomData.set(DataComponents.CUSTOM_DATA, s, data);
		if (info != null && !info.tier().isEmpty()) {
			String kind = (info.tier() + " " + (info.category() == null ? "" : info.category().replace('_', ' '))).trim().toUpperCase(Locale.ROOT);
			int color = SkyblockItems.rarityColor(info.tier());
			s.set(DataComponents.LORE, new ItemLore(List.of(
					Component.literal("Not in your inventory right now").withStyle(st -> st.withItalic(false).withColor(ChatFormatting.DARK_GRAY)),
					Component.empty(),
					Component.literal(kind).withStyle(st -> st.withItalic(false).withBold(true).withColor(color)))));
		}
		return s;
	}

	/** The item with this id in your inventory, the newest if there are several (by Hypixel's timestamp). */
	private static ItemStack newestInInventory(String id) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || id.isEmpty()) return ItemStack.EMPTY;
		var inv = mc.player.getInventory();
		ItemStack best = ItemStack.EMPTY;
		long bestAt = Long.MIN_VALUE;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || !id.equals(SkyblockItems.skyblockId(s))) continue;
			long at = SkyblockItems.customData(s).getLongOr("timestamp", 0L);
			if (best.isEmpty() || at > bestAt) {
				best = s;
				bestAt = at;
			}
		}
		return best;
	}
}
