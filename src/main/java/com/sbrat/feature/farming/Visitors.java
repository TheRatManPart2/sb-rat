package com.sbrat.feature.farming;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.data.ItemRepo;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Garden visitors: what each one wants, what that costs at the bazaar, what you get back (copper and the items'
 * value) and whether it's worth it. A visitor's offer is read when you open their menu, and kept until they leave,
 * so the Visitors HUD can list every waiting visitor with their request. Rare rewards (Dedication, Overgrown Grass,
 * Flowering Bouquet...) get a title the first time you see them.
 */
public final class Visitors extends HudWidget {
	private static final Pattern VISITORS = Pattern.compile("^Visitors: \\((\\d+)\\)");
	private static final Pattern REQ_AMOUNT = Pattern.compile("^(.+?) x([\\d,]+)$");
	private static final Pattern REWARD = Pattern.compile("^\\+?([\\d,.]+[kKmM]?)x? (.+)$");
	private static final Pattern ENCHANT = Pattern.compile("^([A-Za-z' ]+) ([IVX]+)$");

	/** Rewards worth catching: they are rare and usually worth far more than the request. Matched by name start. */
	public static final List<String> RARE = List.of("Dedication", "Overgrown Grass", "Flowering Bouquet", "Green Bandana",
			"Music Rune", "Space Helmet", "Cultivating", "Replenish", "Delicate", "Copper Dye", "Jungle Key", "Fruit Bowl",
			"Harvest Harbinger", "Fine Flour", "Pet Cake", "Turbo-");

	/** One required item: name, amount, cost of all of them (NaN if it has no price). */
	public record Req(String name, int amount, double cost) {}

	/** One reward item: name, amount, its value (NaN if unknown), and whether it's on the rare list. */
	public record Reward(String name, int amount, double value, boolean rare) {}

	/** A visitor's offer as read from the Accept Offer button. */
	public record Offer(List<Req> required, List<Reward> rewards, int copper, long seenAt) {
		public double cost() {
			double c = 0;
			for (Req r : required) if (!Double.isNaN(r.cost())) c += r.cost();
			return c;
		}

		public boolean missingPrice() {
			return required.stream().anyMatch(r -> Double.isNaN(r.cost()));
		}

		public double rewardValue() {
			double v = 0;
			for (Reward r : rewards) if (!Double.isNaN(r.value())) v += r.value();
			return v;
		}

		public double profit() {
			return rewardValue() - cost();
		}

		public String rare() {
			for (Reward r : rewards) if (r.rare()) return r.name();
			return "";
		}
	}

	/** Visitor name -> their offer, for visitors still waiting. */
	private static final Map<String, Offer> offers = new LinkedHashMap<>();
	private static final java.util.Set<String> rareAlerted = new java.util.HashSet<>();
	private static List<String> waiting = List.of();

	public Visitors() {
		super("garden_visitors", "Garden visitors", 4, 260);
	}

	public static void init() {
		HudManager.add(new Visitors());
	}

	/** Every half second in the Garden: who's waiting (tab list), and the offer of a visitor whose menu is open. */
	static void tick(Minecraft mc) {
		List<String> names = waitingVisitors(SkyblockState.tabLines());
		if (!names.isEmpty() || SkyblockState.tabLines().stream().anyMatch(l -> VISITORS.matcher(l.trim()).find())) {
			waiting = names;
			offers.keySet().retainAll(names);
			rareAlerted.retainAll(names);
		}
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		ItemStack accept = null;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container == mc.player.getInventory()) continue;
			ItemStack s = slot.getItem();
			if (!s.isEmpty() && Text.strip(SkyblockItems.name(s)).trim().equals("Accept Offer")) {
				accept = s;
				break;
			}
		}
		if (accept == null) return;
		String visitor = Text.strip(screen.getTitle()).trim();
		if (visitor.isEmpty()) return;
		Offer offer = parse(SkyblockItems.lore(accept), Visitors::buyPrice, Visitors::sellPrice, System.currentTimeMillis());
		if (offer.required().isEmpty()) return;
		offers.put(visitor, offer);
		String rare = offer.rare();
		if (!rare.isEmpty() && SkyToolsConfig.get().farming.visitorRareAlert && rareAlerted.add(visitor)) {
			Notify.title(Component.literal("Rare reward!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
					Component.literal(visitor + " offers " + rare).withStyle(ChatFormatting.GRAY), 50);
			Notify.ping();
		}
	}

	/**
	 * The visitors waiting, from the tab list: the names listed under "Visitors: (3)", up to the next blank line or
	 * heading. Public for the self-test.
	 */
	public static List<String> waitingVisitors(List<String> tab) {
		List<String> out = new ArrayList<>();
		boolean in = false;
		for (String raw : tab) {
			String line = raw.trim();
			if (VISITORS.matcher(line).find()) {
				in = true;
				continue;
			}
			if (!in) continue;
			if (line.isEmpty() || line.contains(":")) break;
			out.add(line);
		}
		return out;
	}

	/**
	 * Reads an Accept Offer button's lore: the "Items Required:" and "Rewards:" sections. Prices come from the given
	 * functions (NaN for unknown), so the self-test can run without market data. Public for the self-test.
	 */
	public static Offer parse(List<String> lore, ToDoubleFunction<String> buy, ToDoubleFunction<String> sell, long now) {
		List<Req> req = new ArrayList<>();
		List<Reward> rew = new ArrayList<>();
		int copper = 0;
		String section = "";
		for (String raw : lore) {
			String line = raw.trim();
			if (line.equals("Items Required:")) { section = "req"; continue; }
			if (line.equals("Rewards:")) { section = "rew"; continue; }
			if (line.isEmpty()) { section = ""; continue; }
			if (section.equals("req")) {
				String name = line;
				int amount = 1;
				Matcher a = REQ_AMOUNT.matcher(line);
				if (a.matches()) {
					name = a.group(1).trim();
					amount = (int) Numbers.parse(a.group(2));
				}
				req.add(new Req(name, amount, buy.applyAsDouble(name) * amount));
			} else if (section.equals("rew")) {
				String name = line;
				int amount = 1;
				Matcher r = REWARD.matcher(line);
				Matcher a = REQ_AMOUNT.matcher(line);
				if (r.matches()) {
					name = r.group(2).trim();
					amount = (int) Math.max(1, Numbers.parse(r.group(1)));
				} else if (a.matches()) {
					name = a.group(1).trim();
					amount = (int) Numbers.parse(a.group(2));
				}
				if (name.equals("Copper")) {
					copper += amount;
					continue;
				}
				String low = name.toLowerCase(Locale.ROOT);
				if (low.endsWith(" xp") || low.endsWith(" experience") || low.equals("bits") || low.startsWith("garden ")) continue;
				boolean rare = RARE.stream().anyMatch(name::startsWith);
				rew.add(new Reward(name, amount, sell.applyAsDouble(name) * amount, rare));
			}
		}
		return new Offer(List.copyOf(req), List.copyOf(rew), copper, now);
	}

	/** Tooltip lines for a visitor's Accept Offer button. Public for the self-test (through Garden.visitorLines). */
	public static List<Component> lines(Offer o) {
		List<Component> out = new ArrayList<>();
		double cost = o.cost();
		if (cost <= 0 && o.copper() == 0 && o.rewards().isEmpty()) return out;
		out.add(Component.empty());
		if (cost <= 0 && o.missingPrice()) out.add(Component.literal("Request price unknown").withStyle(ChatFormatting.GRAY));
		else out.add(Component.literal("Request costs ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(cost) + (o.missingPrice() ? "+" : "")).withStyle(ChatFormatting.GOLD)));
		if (o.copper() > 0) {
			var copper = Component.literal("Copper: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.valueOf(o.copper())).withStyle(ChatFormatting.RED));
			if (cost > 0) copper.append(Component.literal("  (" + Numbers.coins(cost / o.copper()) + " per copper)").withStyle(ChatFormatting.DARK_GRAY));
			out.add(copper);
		}
		for (Reward r : o.rewards()) {
			if (Double.isNaN(r.value()) && !r.rare()) continue;
			out.add(Component.literal((r.amount() > 1 ? r.amount() + "x " : "") + r.name() + ": ")
					.withStyle(r.rare() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY)
					.append(Component.literal(Double.isNaN(r.value()) ? "?" : Numbers.coins(r.value())).withStyle(ChatFormatting.GOLD)));
		}
		if (o.rewardValue() > 0) {
			double p = o.profit();
			out.add(Component.literal("Profit: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal((p >= 0 ? "+" : "") + Numbers.coins(p)).withStyle(p >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
		}
		if (!o.rare().isEmpty()) out.add(Component.literal("Rare reward, don't refuse!").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		return out;
	}

	static double buyPrice(String name) {
		String id = idOf(name);
		if (id.isEmpty()) return Double.NaN;
		var bz = Prices.bazaar(id);
		if (bz != null && bz.instaBuy() > 0) return bz.instaBuy();
		return Prices.lowestBin(id);
	}

	static double sellPrice(String name) {
		String id = idOf(name);
		if (id.isEmpty()) return Double.NaN;
		var bz = Prices.bazaar(id);
		if (bz != null && bz.instaSell() > 0) return bz.instaSell();
		return Prices.lowestBin(id);
	}

	/** The SkyBlock id for an item name, also for enchanted books ("Dedication IV" -> ENCHANTMENT_DEDICATION_4). Public for the self-test. */
	public static String idOf(String name) {
		String id = ItemRepo.idByName(name);
		if (!id.isEmpty()) return id;
		Matcher e = ENCHANT.matcher(name.trim());
		if (!e.matches()) return "";
		int level = Numbers.roman(e.group(2));
		return level <= 0 ? "" : "ENCHANTMENT_" + e.group(1).trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "") + "_" + level;
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().farming.visitorHud;
	}

	@Override
	public void setEnabled(boolean on) {
		SkyToolsConfig.get().farming.visitorHud = on;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && Garden.inGarden() && !waiting.isEmpty();
	}

	@Override
	public List<Component> lines() {
		return build(waiting, offers);
	}

	@Override
	public List<Component> exampleLines() {
		Map<String, Offer> ex = new LinkedHashMap<>();
		ex.put("Jacob", new Offer(List.of(new Req("Enchanted Hay Bale", 2, 290_000)),
				List.of(new Reward("Dedication IV", 1, 2_600_000, true)), 42, 0));
		ex.put("Andrew", new Offer(List.of(new Req("Enchanted Sugar", 64, 51_000)), List.of(), 18, 0));
		return build(List.of("Jacob", "Andrew", "Lumberjack"), ex);
	}

	static List<Component> build(List<String> names, Map<String, Offer> known) {
		List<Component> out = new ArrayList<>();
		out.add(title("Visitors (" + names.size() + ")", ChatFormatting.GREEN));
		double total = 0;
		int copper = 0;
		for (String n : names) {
			Offer o = known.get(n);
			MutableComponent line = Component.literal(n + ": ").withStyle(ChatFormatting.AQUA);
			if (o == null) {
				out.add(line.append(Component.literal("open to see").withStyle(ChatFormatting.DARK_GRAY)));
				continue;
			}
			StringBuilder want = new StringBuilder();
			for (Req r : o.required()) {
				if (want.length() > 0) want.append(", ");
				want.append(r.amount()).append("x ").append(r.name());
			}
			line.append(Component.literal(want.toString()).withStyle(ChatFormatting.WHITE));
			out.add(line);
			MutableComponent detail = Component.literal("Cost: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(Numbers.coins(o.cost()) + (o.missingPrice() ? "+" : "")).withStyle(ChatFormatting.GOLD));
			if (o.copper() > 0) detail.append(Component.literal("  " + o.copper() + " copper").withStyle(ChatFormatting.RED));
			if (o.rewardValue() > 0) {
				double p = o.profit();
				detail.append(Component.literal("  " + (p >= 0 ? "+" : "") + Numbers.coins(p)).withStyle(p >= 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
			}
			out.add(detail);
			if (!o.rare().isEmpty()) out.add(Component.literal("Rare reward: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(o.rare()).withStyle(ChatFormatting.LIGHT_PURPLE)));
			total += o.cost();
			copper += o.copper();
		}
		if (total > 0) out.add(Component.literal("All known: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(total)).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(copper > 0 ? "  " + copper + " copper" : "").withStyle(ChatFormatting.RED)));
		return out;
	}
}
