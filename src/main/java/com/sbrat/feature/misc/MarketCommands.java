package com.sbrat.feature.misc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * Item-name autofill for Hypixel's /bz and /ahs: start typing an item and press Tab. /bz only suggests
 * things sold on the bazaar; /ahs suggests any item. The command itself still goes to Hypixel unchanged.
 */
public final class MarketCommands {
	private static final int LIMIT = 40;

	private static List<String> bazaarNames = List.of();
	private static List<String> auctionNames = List.of();
	private static int builtFromBazaar = -1, builtFromItems = -1;

	private MarketCommands() {}

	public static void register(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("bz")
				.executes(c -> forward("bz"))
				.then(argument("item", StringArgumentType.greedyString()).suggests(suggest(true))
						.executes(c -> forward("bz " + StringArgumentType.getString(c, "item")))));
		d.register(literal("ahs")
				.executes(c -> forward("ahs"))
				.then(argument("item", StringArgumentType.greedyString()).suggests(suggest(false))
						.executes(c -> forward("ahs " + StringArgumentType.getString(c, "item")))));
	}

	/**
	 * Sends the command straight to the server. (Going through sendCommand would hand it right back to this
	 * client command — an endless loop — because Fabric checks client commands first.)
	 */
	private static int forward(String command) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection != null) connection.send(new ServerboundChatCommandPacket(command.trim()));
		return 1;
	}

	private static SuggestionProvider<FabricClientCommandSource> suggest(boolean bazaar) {
		return (ctx, builder) -> {
			if (!SkyToolsConfig.get().misc.marketAutofill) return builder.buildFuture();
			rebuildIfNeeded();
			for (String name : matching(builder.getRemaining(), bazaar ? bazaarNames : auctionNames, LIMIT)) builder.suggest(name);
			return builder.buildFuture();
		};
	}

	private static void rebuildIfNeeded() {
		int bz = Prices.bazaarCount(), items = ItemRepo.count();
		if (bz == builtFromBazaar && items == builtFromItems) return;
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
		auctionNames = List.copyOf(new TreeSet<>(ItemRepo.allNames()));
		builtFromBazaar = bz;
		builtFromItems = items;
	}

	/**
	 * Names matching what's typed: ones that start with it first, then ones with a word starting with it, then
	 * ones containing it anywhere. Public for the self-test.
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
		for (Set<String> group : List.of(starts, words, contains)) {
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
