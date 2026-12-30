package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.Prices;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adds prices to item tooltips: bazaar, lowest BIN (Coflnet), NPC, SkyBlock ID,
 * and in the auction house how a listing compares to the lowest BIN.
 * Also remembers the last hovered item for hotkeys (wiki / price lookup).
 */
public final class PriceTooltip {
	private static final Pattern AH_PRICE = Pattern.compile("^(Buy it now|Starting bid|Top bid): ([\\d,]+) coins");

	/** Enchants or gems listed under their total in the value breakdown: an item can have 20 enchants. */
	private static final int MAX_DETAILS = 5;

	private static ItemStack lastHovered = ItemStack.EMPTY;
	private static long lastHoveredAt;

	/** The lines added last, what they were for, and whether Shift would show more. */
	private static List<Component> made = List.of();
	private static ItemStack madeFor = ItemStack.EMPTY;
	private static boolean madeWithShift, madeMore;
	private static int madeAt = -1, madeCount;

	private PriceTooltip() {}

	public static void init() {
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			lastHovered = stack;
			lastHoveredAt = System.currentTimeMillis();
			if (!SkyblockState.inSkyblock()) return;
			// a tooltip is built every frame, but prices barely move: four times a second is plenty
			boolean shift = Minecraft.getInstance().hasShiftDown();
			int now = com.sbrat.util.ClientTicks.now();
			if (madeAt < 0 || now - madeAt >= 5 || madeFor != stack || madeCount != stack.getCount() || madeWithShift != shift) {
				made = List.of(); // stays empty if something in this item can't be read
				madeMore = false;
				madeAt = now;
				madeCount = stack.getCount();
				madeFor = stack;
				madeWithShift = shift;
				List<Component> fresh = new java.util.ArrayList<>();
				madeMore = append(stack, fresh);
				made = fresh;
			}
			lines.addAll(made);
			if (madeMore) com.sbrat.feature.tooltip.ShiftHint.more(stack);
		});
	}

	/** The item under the mouse in the last few frames, or EMPTY. */
	public static ItemStack hovered() {
		return System.currentTimeMillis() - lastHoveredAt < 250 ? lastHovered : ItemStack.EMPTY;
	}

	/** Adds everything known about the item's price; true if holding Shift would show more. */
	private static boolean append(ItemStack stack, List<Component> lines) {
		String id = SkyblockItems.skyblockId(stack);
		String priceId;
		if (id.isEmpty()) {
			// Bazaar menu items have no SkyBlock ID; look them up by name.
			if (!inBazaar()) return false;
			id = com.sbrat.data.ItemRepo.idByName(com.sbrat.util.Text.strip(stack.getHoverName()));
			if (id.isEmpty() || Prices.bazaar(id) == null) return false;
			priceId = id;
		} else {
			priceId = SkyblockItems.priceId(stack);
		}
		boolean shift = Minecraft.getInstance().hasShiftDown();
		int before = lines.size();
		boolean more = appendPrices(id, priceId, stack.getCount(), () -> SkyblockItems.lore(stack), lines);
		if (SkyToolsConfig.get().items.tooltipGeorge && id.equals("PET")) {
			List<Component> george = georgeLines(com.sbrat.data.GeorgePrices.price(SkyblockItems.petInfo(stack)), Prices.lowestBin(priceId));
			if (!george.isEmpty() && lines.size() == before) lines.add(Component.empty());
			lines.addAll(george);
		}
		if (SkyToolsConfig.get().items.estimatedValue && stack.getCount() == 1) {
			more |= valueLines(com.sbrat.data.ItemValue.estimate(SkyblockItems.customData(stack), priceId), lines);
		}
		if (SkyToolsConfig.get().items.missingEnchants) {
			if (shift) MissingEnchants.appendTo(stack, lines);
			else {
				List<Component> hidden = new java.util.ArrayList<>();
				MissingEnchants.appendTo(stack, hidden);
				more |= !hidden.isEmpty();
			}
		}
		long ts = SkyblockItems.customData(stack).getLongOr("timestamp", 0L);
		String when = obtained(ts, System.currentTimeMillis());
		if (shift && !when.isEmpty()) lines.add(Component.literal(when).withStyle(ChatFormatting.DARK_GRAY));
		return !shift && (more || !when.isEmpty());
	}

	/**
	 * "Est. value" for items whose upgrades are worth something (enchants, recomb, gems, stars...), with the
	 * breakdown while holding Shift. Returns true if there's a breakdown Shift would show. Public for the self-test.
	 */
	public static boolean valueLines(com.sbrat.data.ItemValue.Estimate est, List<Component> lines) {
		double extras = est.extras();
		double base = Double.isNaN(est.base()) ? 0 : est.base();
		if (extras < 50_000 || extras < base * 0.02) return false;
		lines.add(Component.literal("Est. value: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(est.total())).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(base > 0 ? " (item " + Numbers.coins(base) + " + upgrades " + Numbers.coins(extras) + ")"
						: " (upgrades)").withStyle(ChatFormatting.DARK_GRAY)));
		if (Minecraft.getInstance().hasShiftDown()) {
			for (com.sbrat.data.ItemValue.Part p : est.parts()) {
				lines.add(Component.literal("  + " + p.label() + " ").withStyle(ChatFormatting.DARK_GRAY)
						.append(Component.literal(Numbers.coins(p.value())).withStyle(ChatFormatting.YELLOW)));
				int shown = Math.min(MAX_DETAILS, p.details().size());
				for (com.sbrat.data.ItemValue.Part d : p.details().subList(0, shown)) {
					lines.add(Component.literal("      " + d.label() + " ").withStyle(ChatFormatting.DARK_GRAY)
							.append(Component.literal(Numbers.coins(d.value())).withStyle(ChatFormatting.GRAY)));
				}
				if (p.details().size() > shown) {
					lines.add(Component.literal("      +" + (p.details().size() - shown) + " more").withStyle(ChatFormatting.DARK_GRAY));
				}
			}
			return false;
		}
		return !est.parts().isEmpty();
	}

	private static String screenTitle() {
		var screen = Minecraft.getInstance().gui.screen();
		return screen == null ? "" : screen.getTitle().getString().toLowerCase(Locale.ROOT);
	}

	static boolean inBazaar() {
		String t = screenTitle();
		return t.contains("bazaar") || t.contains("➜");
	}

	private static boolean showDetails(boolean inMenu) {
		return inMenu || Minecraft.getInstance().hasShiftDown();
	}

	/**
	 * Adds the price lines for an item; split out from the stack version so it can be self-tested. Returns true
	 * if bazaar or auction details are hidden until Shift.
	 */
	public static boolean appendPrices(String id, String priceId, int count, java.util.function.Supplier<List<String>> lore,
									List<Component> lines) {
		SkyToolsConfig.Items c = SkyToolsConfig.get().items;

		boolean addedHeader = false;
		boolean hidden = false;
		if (c.tooltipBazaar) {
			Prices.Bazaar bz = Prices.bazaar(priceId);
			if (bz != null) {
				lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("Bazaar Buy: ", bz.instaBuy(), count, c.tooltipStackTotal));
				lines.add(price("Bazaar Sell: ", bz.instaSell(), count, c.tooltipStackTotal));
				if (c.bazaarInfo && showDetails(inBazaar())) bazaarDetails(bz, lines);
				else if (c.bazaarInfo) hidden = true;
			}
		}
		if (c.tooltipLowestBin) {
			double bin = Prices.lowestBin(priceId);
			if (!Double.isNaN(bin)) {
				if (!addedHeader) lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("Lowest BIN: ", bin, count, c.tooltipStackTotal));
				boolean inAh = inAuctionHouse();
				if (c.ahComparison && inAh) {
					Component cmp = compareToBin(lore.get(), count, bin);
					if (cmp != null) lines.add(cmp);
				}
				if (c.auctionInfo && showDetails(inAh)) auctionDetails(priceId, inAh ? listedPrice(lore.get(), count) : Double.NaN, inAh, lines);
				else if (c.auctionInfo) hidden = true;
			}
		}
		if (c.tooltipNpc) {
			double npc = Prices.npc(id);
			if (npc > 0) {
				if (!addedHeader) lines.add(Component.empty());
				addedHeader = true;
				lines.add(price("NPC Sell: ", npc, count, c.tooltipStackTotal));
				Component tip = npcTip(npc, priceId);
				if (tip != null) lines.add(tip);
			}
		}
		if (c.tooltipSkyblockId) {
			lines.add(Component.literal("ID: " + priceId).withStyle(ChatFormatting.DARK_GRAY));
		}
		return hidden;
	}

	/** "24h: ▲ 3.2%" (green up, red down), or null if unknown / flat. Public for the self-test. */
	public static Component trendLine(double trend) {
		if (Double.isNaN(trend) || Math.abs(trend) < 0.005) return null;
		boolean up = trend > 0;
		return kv("24h trend: ", (up ? "▲ " : "▼ ") + String.format(Locale.ROOT, "%.1f%%", Math.abs(trend) * 100), up ? ChatFormatting.GREEN : ChatFormatting.RED);
	}

	/** "NPC pays more" when selling to an NPC beats both the bazaar and the auction house. Public for the self-test. */
	public static Component npcTip(double npc, String priceId) {
		Prices.Bazaar bz = Prices.bazaar(priceId);
		double market = Math.max(bz != null ? bz.instaSell() : 0, Double.isNaN(Prices.lowestBin(priceId)) ? 0 : Prices.lowestBin(priceId) * 0.98);
		if (market <= 0 || npc <= market) return null;
		return Component.literal("  ↳ NPC pays more (+" + Numbers.coins(npc - market) + " each)").withStyle(ChatFormatting.GREEN);
	}

	/** "George pays: 25K", and whether that beats selling the pet on the auction house. Public for the self-test. */
	public static List<Component> georgeLines(double george, double lowestBin) {
		if (Double.isNaN(george) || george <= 0) return List.of();
		Component line = price("George pays: ", george, 1, false);
		double market = lowestBin * 0.98;
		if (Double.isNaN(market) || market <= 0 || george <= market) return List.of(line);
		return List.of(line, Component.literal("  ↳ More than the auction house (+" + Numbers.coins(george - market) + ")").withStyle(ChatFormatting.GREEN));
	}

	/** "Obtained 2 years ago" from the item's timestamp (shown with Shift). Public for the self-test. */
	public static String obtained(long timestampMillis, long now) {
		if (timestampMillis <= 0 || timestampMillis > now) return "";
		long days = (now - timestampMillis) / 86_400_000L;
		if (days >= 365) return "Obtained " + (days / 365) + (days / 365 == 1 ? " year" : " years") + " ago";
		if (days >= 30) return "Obtained " + (days / 30) + (days / 30 == 1 ? " month" : " months") + " ago";
		if (days >= 1) return "Obtained " + days + (days == 1 ? " day" : " days") + " ago";
		return "Obtained today";
	}

	private static Component price(String label, double each, int count, boolean showTotal) {
		MutableComponent line = Component.literal(label).withStyle(ChatFormatting.GRAY)
				.append(Component.literal(Numbers.coins(each)).withStyle(ChatFormatting.GOLD));
		if (showTotal && count > 1) {
			line.append(Component.literal(" (" + Numbers.coins(each * count) + " for " + count + ")")
					.withStyle(ChatFormatting.DARK_GRAY));
		}
		return line;
	}

	private static boolean inAuctionHouse() {
		String title = screenTitle();
		return title.contains("auction") || title.contains("auctions") || title.contains("bin ");
	}

	private static Component kv(String label, String value, ChatFormatting color) {
		return Component.literal(label).withStyle(ChatFormatting.GRAY)
				.append(Component.literal(value).withStyle(color));
	}

	/** Spread, flip margin after tax, volume and order counts for a bazaar product. */
	public static void bazaarDetails(Prices.Bazaar bz, List<Component> lines) {
		double buy = bz.instaBuy();
		double sell = bz.instaSell();
		double tax = SkyToolsConfig.get().misc.bazaarTaxPercent / 100.0;
		if (buy > 0 && sell > 0) {
			double spread = buy - sell;
			double profit = buy * (1 - tax) - sell;
			lines.add(kv("Spread: ", Numbers.coins(spread) + String.format(Locale.ROOT, " (%.1f%%)", spread / buy * 100),
					ChatFormatting.YELLOW));
			lines.add(kv("Order flip: ", (profit >= 0 ? "+" : "") + Numbers.coins(profit) + "/unit after tax",
					profit > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
		long perHour = (bz.buyWeek() + bz.sellWeek()) / 2 / 168;
		lines.add(kv("Weekly: ", Numbers.coins(bz.buyWeek()) + " bought · " + Numbers.coins(bz.sellWeek()) + " sold",
				ChatFormatting.AQUA).copy().append(Component.literal(" (~" + Numbers.coins(perHour) + "/h)").withStyle(ChatFormatting.DARK_GRAY)));
		lines.add(kv("Orders: ", bz.buyOrders() + " buy · " + bz.sellOrders() + " sell", ChatFormatting.WHITE));
	}

	/** Coflnet median / volume / 2nd-lowest BIN, and resale profit after AH tax for a listing. */
	private static void auctionDetails(String priceId, double listed, boolean inAh, List<Component> lines) {
		com.sbrat.data.AuctionStats.Stats s = com.sbrat.data.AuctionStats.get(priceId);
		if (s == null) {
			if (inAh) lines.add(Component.literal("Auction stats loading…").withStyle(ChatFormatting.DARK_GRAY));
			return;
		}
		if (!Double.isNaN(s.median())) {
			Component line = kv("AH Median: ", Numbers.coins(s.median()), ChatFormatting.GOLD);
			if (!Double.isNaN(s.volume())) {
				line = line.copy().append(Component.literal(" · " + Numbers.coins(s.volume()) + " sold/day").withStyle(ChatFormatting.DARK_GRAY));
			}
			lines.add(line);
		}
		if (!Double.isNaN(s.secondLowest())) lines.add(kv("2nd Lowest BIN: ", Numbers.coins(s.secondLowest()), ChatFormatting.GOLD));
		Component trend = trendLine(s.trend());
		if (trend != null) lines.add(trend);
		if (!Double.isNaN(listed)) {
			double target = !Double.isNaN(s.secondLowest()) && listed <= s.lowest() ? s.secondLowest() : s.median();
			double net = com.sbrat.data.AuctionStats.afterTax(target);
			if (!Double.isNaN(net)) {
				double profit = net - listed;
				lines.add(kv("Resell: ", (profit >= 0 ? "+" : "") + Numbers.coins(profit) + " after tax",
						profit > 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
			}
		}
	}

	/** Price per item of an auction listing, from its lore, or NaN. */
	private static double listedPrice(List<String> lore, int count) {
		for (String line : lore) {
			Matcher m = AH_PRICE.matcher(line.trim());
			if (m.find()) return Numbers.parse(m.group(2)) / Math.max(1, count);
		}
		return Double.NaN;
	}

	private static Component compareToBin(List<String> lore, int count, double lowestBin) {
		for (String line : lore) {
			Matcher m = AH_PRICE.matcher(line.trim());
			if (!m.find()) continue;
			double listed = Numbers.parse(m.group(2)) / Math.max(1, count);
			if (Double.isNaN(listed) || lowestBin <= 0) return null;
			double diff = (listed - lowestBin) / lowestBin * 100;
			if (Math.abs(diff) < 0.5) {
				return Component.literal("≈ lowest BIN").withStyle(ChatFormatting.YELLOW);
			}
			return Component.literal(String.format(Locale.ROOT, "%s%.0f%% %s lowest BIN",
							diff < 0 ? "" : "+", diff, diff < 0 ? "below" : "above"))
					.withStyle(diff < 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
		}
		return null;
	}
}
