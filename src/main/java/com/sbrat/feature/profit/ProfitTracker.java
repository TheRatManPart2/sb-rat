package com.sbrat.feature.profit;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Icon;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.feature.chat.DropTooltips;
import com.sbrat.feature.events.Diana;
import com.sbrat.feature.farming.Garden;
import com.sbrat.feature.fishing.Fishing;
import com.sbrat.feature.hunting.Shards;
import com.sbrat.feature.slayer.Slayers;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Profit tracker: what slayer, fishing, Diana and pests bring in, and coins per hour. Items are counted when they reach
 * your inventory or sacks (pests: from chat, which names every drop) and only if that activity can drop them, so moving
 * things around or buying something doesn't count. They're worth what the bazaar pays right now, else the lowest BIN.
 */
public final class ProfitTracker extends HudWidget {
	/** What you can make money with. {@code counted} is what one "try" is called. */
	public enum Activity {
		SLAYER("Slayer", "Bosses", Icon.SWORDS), FISHING("Fishing", "Catches", Icon.FISH),
		DIANA("Diana", "Burrows", Icon.SHOVEL), PESTS("Pests", "Pests", Icon.BUG);

		public final String label, counted;
		final Icon icon;

		Activity(String label, String counted, Icon icon) {
			this.label = label;
			this.counted = counted;
			this.icon = icon;
		}
	}

	private record Pending(String id, int amount, long at) {}

	/** "Moved 10 Wheat from your Sacks to your inventory." */
	private static final Pattern FROM_SACK = Pattern.compile("^Moved [\\d,]+ (.+) from your Sacks to your inventory\\.$");
	private static final Pattern FROM_STASH = Pattern.compile("(?i)^(?:From stash: |You picked up .+ from your (?:item |material )?stash)");
	private static final Pattern AUTO_SLAYER = Pattern.compile("^Took ([\\d,.]+[kKmM]?) coins from your bank for auto-slayer");

	private static final long FISHING_MS = 90_000, DIANA_MS = 3 * 60_000, SLAYER_MS = 30_000, SHOW_MS = 5 * 60_000;
	/** Items wait this long before they count: the line saying they came from a sack can arrive after them. */
	private static final long SETTLE_MS = 1000;
	private static final long AFTER_MENU_MS = 1000, AFTER_WORLD_MS = 3000, PURSE_AFTER_MENU_MS = 2000;
	private static final double MOST_MOB_COINS = 100_000, MOST_PEST_COINS = 1000, MOST_QUEST_COST = 350_000;

	private static final Map<Activity, ProfitSession> sessions = new EnumMap<>(Activity.class);

	static {
		for (Activity a : Activity.values()) sessions.put(a, new ProfitSession());
	}

	private static Activity current;
	private static long fishedAt, dugAt, pestAt, questSeenAt, killedAt;
	private static String family = "";

	private static final ItemGains gains = new ItemGains();
	private static final List<Pending> pending = new ArrayList<>();
	private static final Map<String, Long> announced = new HashMap<>();
	private static ClientLevel level;
	private static long levelAt, menuAt, sackMenuAt, ignoreAllUntil;

	private static double purse = Double.NaN, paid;
	private static long paidAt, questAt;

	public ProfitTracker() {
		super("profit", "Profit tracker", 171, 90);
	}

	public static void init() {
		HudManager.add(new ProfitTracker());
		ChatBus.onChat((message, plain) -> onChat(message, plain.trim(), System.currentTimeMillis()));
	}

	public static ProfitSession session(Activity a) {
		return sessions.get(a);
	}

	/** /sbr reset profit: every activity starts over. */
	public static void reset() {
		sessions.values().forEach(ProfitSession::clear);
		pending.clear();
		current = null;
	}

	/** You reeled something in. */
	public static void onCatch() {
		long now = System.currentTimeMillis();
		fishedAt = now;
		at(Activity.FISHING).addCount(now);
	}

	/** The session to add to, which also makes it the one on screen. */
	private static ProfitSession at(Activity a) {
		current = a;
		return sessions.get(a);
	}

	// ---------------------------------------------------------------- chat

	/** Public for the self-test. */
	public static void onChat(Component message, String plain, long now) {
		if (!SkyblockState.inSkyblock()) return;
		if (plain.startsWith("[Sacks]")) {
			if (now - sackMenuAt > 10_000) onSacks(message, now);
			return;
		}
		if (plain.contains(": ") && !plain.startsWith("From stash: ")) return; // a player's message
		switch (plain) {
			case "SLAYER QUEST STARTED!" -> {
				questAt = now;
				matchQuestCost();
				return;
			}
			case "NICE! SLAYER BOSS SLAIN!", "SLAYER QUEST COMPLETE!" -> {
				// Hypixel can send both for one boss
				if (now - killedAt > 5000) at(Activity.SLAYER).addCount(now);
				killedAt = now;
				return;
			}
			default -> { }
		}
		Matcher m = AUTO_SLAYER.matcher(plain);
		if (m.find()) {
			double cost = Numbers.parse(m.group(1));
			if (cost > 0) at(Activity.SLAYER).addCost(cost, now);
			return;
		}
		m = FROM_SACK.matcher(plain);
		if (m.matches() || FROM_STASH.matcher(plain).find()) {
			pending.clear();
			ignoreAllUntil = now + SETTLE_MS;
			return;
		}
		m = Diana.COINS.matcher(plain);
		if (m.matches()) {
			dugAt = now;
			at(Activity.DIANA).addCoins(Numbers.parse(m.group(1)), now);
			return;
		}
		if (Diana.BURROW.matcher(plain).find()) {
			dugAt = now;
			at(Activity.DIANA).addCount(now);
			return;
		}
		if (Diana.DUG.matcher(plain).matches()) dugAt = now;
		if (Garden.inGarden()) {
			onPest(message, plain, now);
			return;
		}
		ProfitDrops.Got shard = ProfitDrops.shard(plain);
		if (shard != null) {
			if (plain.contains(" CATCH! ")) fishedAt = now;
			Activity a = activity(now);
			if (a != null) at(a).addItem(Shards.bazaarId(shard.name()), shard.amount(), now);
			return;
		}
		m = Fishing.TREASURE.matcher(plain);
		if (m.matches()) {
			fishedAt = now;
			if (m.group(2).endsWith(" Coins")) {
				double coins = Numbers.parse(m.group(2).substring(0, m.group(2).length() - 6));
				if (coins > 0) at(Activity.FISHING).addCoins(coins, now);
			}
			return;
		}
		// Announced drops count even when they're too new to be on a list.
		String drop = DropTooltips.dropName(plain);
		if (drop != null) {
			String id = DropTooltips.idFor(drop);
			if (!id.isEmpty()) announced.put(id, now);
		}
	}

	private static void onPest(Component message, String plain, long now) {
		Matcher m = ProfitDrops.PEST_KILL.matcher(plain);
		if (m.matches()) {
			pestAt = now;
			ProfitSession s = at(Activity.PESTS);
			s.addCount(now);
			String id = DropTooltips.idFor(m.group(2));
			if (!id.isEmpty()) s.addItem(id, ProfitDrops.number(m.group(1)), now);
			return;
		}
		m = ProfitDrops.PEST_DROP.matcher(plain);
		if (!m.matches()) return;
		String name = m.group(2);
		String id = m.group(1).equals("PET") ? petId(name, message) : DropTooltips.idFor(name);
		if (!id.isEmpty()) at(Activity.PESTS).addItem(id, 1, now);
	}

	/** "SLUG;4" for a pet named in chat: its color is its rarity. Public for the self-test. */
	public static String petId(String name, Component message) {
		Optional<Integer> rarity = message.visit((style, text) -> {
			int i = text.indexOf(name);
			if (i < 0) return Optional.empty();
			String codes = Text.legacyCodesBefore(text, i);
			if (!codes.isEmpty()) return Optional.of("fa956d".indexOf(codes.charAt(1)));
			int color = style.getColor() == null ? -1 : style.getColor().getValue();
			for (int r = 0; r <= 5; r++) if (Fishing.rarityRgb(r) == color) return Optional.of(r);
			return Optional.empty();
		}, Style.EMPTY);
		return rarity.orElse(-1) < 0 ? "" : DropTooltips.guessId(name) + ";" + rarity.get();
	}

	private static void onSacks(Component message, long now) {
		// Every part of the line can carry the same hover text: read each one once.
		Set<String> hovers = new LinkedHashSet<>();
		message.visit((style, text) -> {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText t) hovers.add(Text.strip(t.value()));
			return Optional.empty();
		}, Style.EMPTY);
		for (String hover : hovers) {
			for (Map.Entry<String, Integer> e : ProfitDrops.sackItems(hover).entrySet()) {
				String id = DropTooltips.idFor(e.getKey());
				int n = id.isEmpty() ? 0 : gains.withoutDropped(id, e.getValue(), now);
				if (n > 0) count(id, n, now);
			}
		}
	}

	// ---------------------------------------------------------------- tick

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) {
			gains.forget();
			pending.clear();
			purse = Double.NaN;
			return;
		}
		if (mc.player.tickCount % 4 != 0) return;
		long now = System.currentTimeMillis();
		if (mc.level != level) {
			level = mc.level;
			levelAt = now;
			purse = Double.NaN;
		}
		String quest = Slayers.slayerFamily(Slayers.boss());
		if (!quest.isEmpty()) {
			family = quest;
			questSeenAt = now;
		}
		if (mc.player.fishing != null) {
			fishedAt = now;
			ProfitSession s = sessions.get(Activity.FISHING);
			s.touch(now);
			if (!s.isEmpty()) current = Activity.FISHING;
		}
		boolean menu = mc.player.containerMenu != mc.player.inventoryMenu;
		if (menu) {
			menuAt = now;
			var screen = mc.gui.screen();
			if (screen != null && Text.strip(screen.getTitle()).contains("Sack")) sackMenuAt = now;
		}
		if (menu || now - menuAt < AFTER_MENU_MS || now - levelAt < AFTER_WORLD_MS || now < ignoreAllUntil) {
			gains.forget();
		} else {
			gains.update(inventory(mc), now).forEach((id, n) -> pending.add(new Pending(id, n, now)));
		}
		while (!pending.isEmpty() && now - pending.getFirst().at() >= SETTLE_MS) {
			Pending p = pending.removeFirst();
			count(p.id(), p.amount(), now);
		}
		tickPurse(SkyblockState.purse(), now);
	}

	/** Everything you carry by price ID, with armor and the item on your cursor, so moving things changes nothing. */
	private static Map<String, Integer> inventory(Minecraft mc) {
		Map<String, Integer> out = new HashMap<>();
		var inv = mc.player.getInventory();
		// Slot 8 is Hypixel's: the menu star, or your bait and arrows
		for (int i = 0; i < inv.getContainerSize(); i++) if (i != 8) add(out, inv.getItem(i));
		add(out, mc.player.containerMenu.getCarried());
		return out;
	}

	private static void add(Map<String, Integer> to, ItemStack stack) {
		String id = stack.isEmpty() ? "" : SkyblockItems.priceId(stack);
		if (!id.isEmpty()) to.merge(id, stack.getCount(), Integer::sum);
	}

	/** Adds an item to what you're doing, if that can drop it. */
	private static void count(String id, int amount, long now) {
		if (Garden.inGarden()) return; // pests are read from chat
		Long said = announced.get(id);
		boolean known = said != null && now - said < 10_000;
		if (now - dugAt < DIANA_MS && (known || ProfitDrops.diana(id))) at(Activity.DIANA).addItem(id, amount, now);
		else if (now - fishedAt < FISHING_MS && (known || ProfitDrops.fishing(id))) at(Activity.FISHING).addItem(id, amount, now);
		else if (now - questSeenAt < SLAYER_MS && (known || ProfitDrops.slayer(family, id))) at(Activity.SLAYER).addItem(id, amount, now);
	}

	/** What you're doing right now outside the Garden, or null. */
	private static Activity activity(long now) {
		if (now - dugAt < DIANA_MS) return Activity.DIANA;
		if (now - fishedAt < FISHING_MS) return Activity.FISHING;
		return now - questSeenAt < SLAYER_MS ? Activity.SLAYER : null;
	}

	/** Coins from mobs, and what a slayer quest cost, only show as a change of your purse. */
	private static void tickPurse(double value, long now) {
		if (Double.isNaN(value)) return;
		double diff = Double.isNaN(purse) ? 0 : value - purse;
		purse = value;
		if (diff < 0) {
			paid = -diff;
			paidAt = now;
			matchQuestCost();
		} else if (diff > 1 && now - menuAt > PURSE_AFTER_MENU_MS) { // a single coin is the Talisman of Coins
			if (Garden.inGarden()) {
				if (now - pestAt < 3000 && diff <= MOST_PEST_COINS) at(Activity.PESTS).addCoins(diff, now);
			} else if (activity(now) == Activity.SLAYER && diff < MOST_MOB_COINS) {
				at(Activity.SLAYER).addCoins(diff, now);
			}
		}
	}

	/** Coins that left your purse around the time a quest started paid for it. Either can be noticed first. */
	private static void matchQuestCost() {
		if (paidAt == 0 || questAt == 0 || Math.abs(paidAt - questAt) > 3000) return;
		if (paid <= MOST_QUEST_COST) at(Activity.SLAYER).addCost(paid, Math.max(paidAt, questAt));
		paidAt = questAt = 0;
	}

	// ---------------------------------------------------------------- prices and names

	/** What one of these sells for, NaN if unknown. Trophy fish are worth the Magma Fish they fillet into. */
	static double price(String id) {
		int magma = ProfitDrops.fillet(id);
		return magma > 0 ? magma * Prices.value("MAGMA_FISH") : Prices.value(id);
	}

	static String name(String id) {
		return ItemRepo.get(id) != null ? ItemRepo.displayName(id) : ProfitDrops.readable(id);
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public Icon icon() {
		return current == null ? Icon.COINS : current.icon;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().misc.profitTracker;
	}

	@Override
	public boolean visible() {
		if (!SkyblockState.inSkyblock() || current == null) return false;
		ProfitSession s = sessions.get(current);
		return !s.isEmpty() && System.currentTimeMillis() - s.lastAt() < SHOW_MS;
	}

	@Override
	public List<Component> lines() {
		return current == null ? List.of() : build(current, sessions.get(current), SkyToolsConfig.get().misc.profitItems, System.currentTimeMillis());
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(heading(Activity.FISHING), item("Raw Salmon", 214, 9_800), item("Magma Fish", 96, 71_000),
				row("Coins", Numbers.coins(124_000), ChatFormatting.GOLD), row("Catches", "140", ChatFormatting.WHITE),
				row("Profit", Numbers.coins(204_800), ChatFormatting.GREEN), row("Per hour", Numbers.coins(614_400), ChatFormatting.YELLOW));
	}

	/** The box for one activity, with its {@code most} most valuable items. Public for the self-test. */
	public static List<Component> build(Activity a, ProfitSession s, int most, long now) {
		List<Component> out = new ArrayList<>();
		out.add(heading(a));
		List<ProfitSession.Row> rows = s.rows(ProfitTracker::price);
		int shown = Math.min(most, rows.size());
		for (ProfitSession.Row r : rows.subList(0, shown)) out.add(item(name(r.id()), r.count(), r.value()));
		if (shown > 0 && rows.size() > shown) {
			double rest = 0;
			for (ProfitSession.Row r : rows.subList(shown, rows.size())) if (!Double.isNaN(r.value())) rest += r.value();
			out.add(row(rows.size() - shown + " more", Numbers.coins(rest), ChatFormatting.GOLD));
		}
		if (s.coins() > 0) out.add(row("Coins", Numbers.coins(s.coins()), ChatFormatting.GOLD));
		if (s.cost() > 0) out.add(row("Quest cost", "-" + Numbers.coins(s.cost()), ChatFormatting.RED));
		if (s.count() > 0) out.add(row(a.counted, String.format(Locale.ROOT, "%,d", s.count()), ChatFormatting.WHITE));
		double total = s.total(ProfitTracker::price), rate = s.perHour(total, now);
		out.add(row("Profit", Numbers.coins(total), total < 0 ? ChatFormatting.RED : ChatFormatting.GREEN));
		if (!Double.isNaN(rate)) out.add(row("Per hour", Numbers.coins(rate), rate < 0 ? ChatFormatting.RED : ChatFormatting.YELLOW));
		return out;
	}

	private static Component heading(Activity a) {
		return title(a.label + " profit", ChatFormatting.GOLD);
	}

	private static Component item(String name, long count, double value) {
		String times = " ×" + String.format(Locale.ROOT, "%,d", count);
		// the box only puts the price on the right when what's in front of it is short
		int room = 26 - times.length();
		String fits = name.length() <= room ? name : name.substring(0, Math.max(1, room - 1)).trim() + "…";
		return row(fits + times, Double.isNaN(value) ? "no price" : Numbers.coins(value), ChatFormatting.GOLD);
	}

	private static Component row(String label, String value, ChatFormatting color) {
		return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(color));
	}

	/** /sbr profit: every item of each activity you've done, in chat. */
	public static void show() {
		boolean any = false;
		long now = System.currentTimeMillis();
		for (Activity a : Activity.values()) {
			ProfitSession s = sessions.get(a);
			if (s.isEmpty()) continue;
			any = true;
			for (Component line : build(a, s, 20, now)) Notify.chat(line);
			Notify.chat(row("Time", Numbers.duration(s.activeMs(now)), ChatFormatting.WHITE));
		}
		if (!any) Notify.chat("Nothing tracked yet. Do some slayer, fishing, Diana or pests and it fills in on its own.");
		else Notify.chat(Component.literal("/sbr reset profit starts it over.").withStyle(ChatFormatting.DARK_GRAY));
	}
}
