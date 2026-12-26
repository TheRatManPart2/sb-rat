package com.sbrat.feature.chat;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hover the coins (or the "(x7)" of a stacked line) in "You sold your [Lvl 1] Ghoul to George for 25,000 Coins! (x7)"
 * to see what those sales made together and everything you sold this session.
 */
public final class SellTooltips {
	/** The most items the tooltip lists. */
	private static final int MAX_ITEMS = 8;
	/** "25,000 Coins" in the raw text, with the color codes in front of it: left out, they'd keep an older hover. */
	private static final Pattern COINS = Pattern.compile("(?:§.)*(?<!§)\\d[\\d,.]*(?:§.)* (?:§.)*[Cc]oins?");

	private static final SellLog LOG = new SellLog();

	private SellTooltips() {}

	/** Registered before CopyChat, which then tags the whole line, count included. */
	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (SkyblockState.onHypixel()) LOG.read(plain);
		});
		ChatBus.modifyChat((message, plain) -> enabled() ? withHover(message, LOG, 1) : message);
	}

	/** A line chat stacking just put its "(x7)" on, with that counted in the hover. Never throws. */
	public static Component stacked(Component message, int count) {
		if (!enabled()) return message;
		try {
			return withHover(message, LOG, count);
		} catch (RuntimeException e) {
			SkyTools.LOGGER.error("Error while adding the sell summary", e);
			return message;
		}
	}

	private static boolean enabled() {
		return SkyToolsConfig.get().chat.sellSummary && SkyblockState.onHypixel();
	}

	/**
	 * The message with the summary on its coins and on its stack count, or as it was if it isn't a sale. Public for the
	 * self-test.
	 */
	public static Component withHover(Component message, SellLog log, int count) {
		String suffix = ChatStack.suffix(count);
		String plain = Text.strip(message);
		if (!plain.endsWith(suffix)) return message;
		SellLog.Sale sale = SellLog.parse(plain.substring(0, plain.length() - suffix.length()));
		if (sale == null) return message;
		HoverEvent hover = new HoverEvent.ShowText(summary(sale, count, log));
		Component out = message;
		// The end first: putting a hover on can add color codes, which moves what comes after it.
		int length = Text.raw(out).length();
		if (!suffix.isEmpty()) out = Text.restyle(out, length - suffix.length(), length, s -> s.withHoverEvent(hover));
		Matcher coins = COINS.matcher(Text.raw(out));
		return coins.find() ? Text.restyle(out, coins.start(), coins.end(), s -> s.withHoverEvent(hover)) : out;
	}

	private static Component summary(SellLog.Sale sale, int count, SellLog log) {
		MutableComponent out = Component.empty();
		if (count > 1) {
			out.append(gray(sale.item() + " (x" + count + ")\n"));
			out.append(gray(count + " × " + Numbers.full(sale.coins()) + " = ")).append(coins(sale.coins() * count)).append("\n\n");
		}
		out.append(Component.literal("Sold this session").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)).append("\n");
		List<SellLog.Entry> entries = log.entries();
		for (SellLog.Entry e : entries.subList(0, Math.min(MAX_ITEMS, entries.size()))) {
			out.append(gray(Numbers.full(e.amount()) + "× " + e.item() + ": ")).append(coins(e.coins())).append("\n");
		}
		if (entries.size() > MAX_ITEMS) {
			double rest = entries.stream().skip(MAX_ITEMS).mapToDouble(SellLog.Entry::coins).sum();
			out.append(gray((entries.size() - MAX_ITEMS) + " more: ")).append(coins(rest)).append("\n");
		}
		return out.append("\n").append(Component.literal("Total income: ").withStyle(ChatFormatting.WHITE)).append(coins(log.total()));
	}

	private static Component gray(String text) {
		return Component.literal(text).withStyle(ChatFormatting.GRAY);
	}

	private static Component coins(double coins) {
		return Component.literal(Numbers.full(coins) + " coins").withStyle(ChatFormatting.GOLD);
	}
}
