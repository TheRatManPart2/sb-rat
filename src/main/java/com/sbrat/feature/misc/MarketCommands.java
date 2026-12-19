package com.sbrat.feature.misc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.CommandNode;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * Item-name autofill for Hypixel's /bz and /ahs: start typing an item and press Tab. /bz only suggests
 * things sold on the bazaar (and a reforge name offers its reforge stone); /ahs only suggests things listed on
 * the auction house. The command itself still goes to Hypixel (with a short name or reforge swapped for the item).
 */
public final class MarketCommands {
	private static final int LIMIT = 40;
	/** SB-Rat's argument name for /bz and /ahs (what the Tab list comes from). */
	static final String ARG = "item name";

	private static List<String> bazaarNames = List.of();
	private static List<String> auctionNames = List.of();
	private static volatile Set<String> BAZAAR_LOWER = Set.of();
	private static int builtFromBazaar = -1, builtFromBins = -1, builtFromItems = -1;
	/** SB-Rat's own argument nodes for /bz and /ahs, re-attached if the server's command tree loses them. */
	private static final Map<String, CommandNode<FabricClientCommandSource>> OURS = new java.util.HashMap<>();

	private MarketCommands() {}

	public static void register(CommandDispatcher<FabricClientCommandSource> d) {
		var bz = argument(ARG, StringArgumentType.greedyString()).suggests(suggest(true))
				.executes(c -> forward("bz " + bazaarSearch(StringArgumentType.getString(c, ARG)))).build();
		var ahs = argument(ARG, StringArgumentType.greedyString()).suggests(suggest(false))
				.executes(c -> forward("ahs " + SearchAbbreviations.expandCommand(StringArgumentType.getString(c, ARG)))).build();
		OURS.put("bz", bz);
		OURS.put("ahs", ahs);
		d.register(literal("bz").executes(c -> forward("bz")).then(bz));
		d.register(literal("ahs").executes(c -> forward("ahs")).then(ahs));
	}

	/**
	 * Hypixel's own /bz and /ahs come with their own Tab completion (player names). Fabric merges them with
	 * SB-Rat's, so the list fills with names. Each tick (the server resends its commands on every server
	 * switch), drop Hypixel's suggestion branch from those two so only SB-Rat's items are offered. Typing and
	 * sending the command still go to Hypixel unchanged.
	 */
	public static void tick(Minecraft mc) {
		if (!SkyToolsConfig.get().misc.marketAutofill || mc.getConnection() == null) return;
		CommandNode<?> root = mc.getConnection().getCommands().getRoot();
		for (String name : new String[]{"bz", "ahs"}) {
			CommandNode<?> node = root.getChild(name);
			if (node == null) continue;
			// Hypixel's /bz may be a redirect to /bazaar, whose Tab list is player names: Tab would follow it
			if (node.getRedirect() != null) clearRedirect(node);
			if (node.getChild(ARG) == null && OURS.containsKey(name)) addChild(node, OURS.get(name));
			if (node.getChildren().size() > 1) keepOnly(node, ARG);
		}
	}

	/** Makes a command node stop redirecting elsewhere (so Tab uses its own arguments). Public for the self-test. */
	public static void clearRedirect(CommandNode<?> node) {
		try {
			Field f = CommandNode.class.getDeclaredField("redirect");
			f.setAccessible(true);
			f.set(node, null);
		} catch (ReflectiveOperationException | RuntimeException e) {
			if (!warned) {
				warned = true;
				SkyTools.LOGGER.warn("Could not tidy /bz and /ahs suggestions: {}", e.toString());
			}
		}
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void addChild(CommandNode node, CommandNode child) {
		node.addChild(child);
	}

	/** Removes every child of {@code node} except the one called {@code keep} (if it's there). Public for the self-test. */
	public static boolean keepOnly(CommandNode<?> node, String keep) {
		if (node.getChild(keep) == null) return false;
		boolean changed = false;
		try {
			for (String field : new String[]{"children", "literals", "arguments"}) {
				Field f = CommandNode.class.getDeclaredField(field);
				f.setAccessible(true);
				@SuppressWarnings("unchecked")
				Map<String, ?> map = (Map<String, ?>) f.get(node);
				changed |= map.keySet().removeIf(k -> !k.equals(keep));
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			if (!warned) {
				warned = true;
				SkyTools.LOGGER.warn("Could not tidy /bz and /ahs suggestions: {}", e.toString());
			}
		}
		return changed;
	}

	private static boolean warned;

	/**
	 * Sends the command straight to the server. (Going through sendCommand would hand it right back to this
	 * client command — an endless loop — because Fabric checks client commands first.)
	 */
	private static int forward(String command) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection != null) connection.send(new ServerboundChatCommandPacket(command.trim()));
		return 1;
	}

	/** What a /bz search sends: a short name or a reforge name ("Ancient") swapped for the item ("Precursor Gear"). */
	static String bazaarSearch(String search) {
		String full = SearchAbbreviations.expandCommand(search);
		if (!full.equals(search)) return full;
		String stone = SkyToolsConfig.get().misc.searchAbbreviations ? bazaarStoneFor(search) : null;
		return stone != null ? stone : search;
	}

	/**
	 * The reforge stone a Bazaar search stands for ("Ancient" -> "Precursor Gear"), only if that stone is really
	 * sold on the bazaar (or the bazaar list isn't loaded yet). Null if the search isn't a reforge name.
	 */
	public static String bazaarStoneFor(String search) {
		String stone = ReforgeStones.stoneFor(search);
		if (stone == null) return null;
		rebuildIfNeeded();
		return bazaarNames.isEmpty() || BAZAAR_LOWER.contains(stone.toLowerCase(Locale.ROOT)) ? stone : null;
	}

	private static SuggestionProvider<FabricClientCommandSource> suggest(boolean bazaar) {
		return (ctx, builder) -> {
			if (!SkyToolsConfig.get().misc.marketAutofill) return builder.buildFuture();
			rebuildIfNeeded();
			String typed = builder.getRemaining();
			// A short name ("aotv") offers the item it stands for first.
			String full = SkyToolsConfig.get().misc.searchAbbreviations ? SearchAbbreviations.expandOrNull(typed) : null;
			if (full != null) builder.suggest(full);
			if (bazaar) {
				// A reforge name ("anc", "Ancient") offers its reforge stone ("Precursor Gear").
				for (String stone : ReforgeStones.stonesStartingWith(typed)) {
					if (BAZAAR_LOWER.contains(stone.toLowerCase(Locale.ROOT))) builder.suggest(stone);
				}
			}
			for (String name : matching(typed, bazaar ? bazaarNames : auctionNames, LIMIT)) builder.suggest(name);
			return builder.buildFuture();
		};
	}

	private static synchronized void rebuildIfNeeded() {
		int bz = Prices.bazaarCount(), bins = Prices.binCount(), items = ItemRepo.count();
		if (bz == builtFromBazaar && bins == builtFromBins && items == builtFromItems) return;
		Set<String> b = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (String id : Prices.allBazaar().keySet()) {
			if (id.startsWith("ENCHANTMENT_")) continue; // books are listed by enchant name below
			String name = ItemRepo.displayName(id);
			if (!name.equals(id)) b.add(name);
		}
		for (String id : Prices.allBazaar().keySet()) {
			if (!id.startsWith("ENCHANTMENT_")) continue;
			String n = id.substring("ENCHANTMENT_".length()).replaceAll("_\\d+$", "");
			b.add(titleCase(n));
		}
		bazaarNames = List.copyOf(b);
		Set<String> lower = new java.util.HashSet<>();
		for (String n : b) lower.add(n.toLowerCase(Locale.ROOT));
		BAZAAR_LOWER = Set.copyOf(lower);
		auctionNames = auctionNames(Prices.allBins().keySet(), Prices.allBazaar().keySet());
		builtFromBazaar = bz;
		builtFromBins = bins;
		builtFromItems = items;
	}

	/**
	 * Names for /ahs: only items that are listed on the auction house right now (they have a lowest BIN), not the
	 * whole item list (NPC shop items, menu icons, bazaar goods…). Pets ("ENDER_DRAGON;4") show as their name.
	 * Falls back to every item while the BIN list hasn't loaded. Public for the self-test.
	 */
	public static List<String> auctionNames(Collection<String> binIds, Collection<String> bazaarIds) {
		Set<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		if (binIds.isEmpty()) {
			out.addAll(ItemRepo.allNames());
			return List.copyOf(out);
		}
		Set<String> bazaar = new java.util.HashSet<>(bazaarIds);
		for (String key : binIds) {
			if (bazaar.contains(key)) continue; // bought on the bazaar, not the auction house
			int semi = key.indexOf(';');
			String id = semi >= 0 ? key.substring(0, semi) : key;
			String name = ItemRepo.displayName(id);
			if (!name.equals(id)) out.add(name);
			else if (semi >= 0 && id.matches("[A-Z_]+")) out.add(titleCase(id)); // pets aren't in the item list
		}
		return List.copyOf(out);
	}

	/**
	 * Names matching what's typed: ones that start with it first, then ones with a word starting with it. Ones
	 * that only contain it mid-word ("ender" in "Bartender…") come only when nothing else matches, because
	 * Minecraft sorts the Tab list A–Z and they'd crowd out the real matches. Public for the self-test.
	 */
	public static List<String> matching(String typed, Collection<String> names, int limit) {
		String t = typed.toLowerCase(Locale.ROOT).trim();
		Set<String> starts = new LinkedHashSet<>(), words = new LinkedHashSet<>(), contains = new LinkedHashSet<>();
		for (String n : names) {
			String l = n.toLowerCase(Locale.ROOT);
			if (t.isEmpty() || l.startsWith(t)) starts.add(n);
			else if (l.contains(" " + t)) words.add(n);
			else if (l.contains(t)) contains.add(n);
		}
		List<String> out = new ArrayList<>();
		for (Set<String> group : starts.isEmpty() && words.isEmpty() ? List.of(contains) : List.of(starts, words)) {
			for (String n : group) {
				if (out.size() >= limit) return out;
				out.add(n);
			}
		}
		return out;
	}

	private static String titleCase(String id) {
		StringBuilder sb = new StringBuilder();
		for (String w : id.toLowerCase(Locale.ROOT).split("_")) {
			if (w.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return sb.toString();
	}
}
