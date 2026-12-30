package com.sbrat.feature.crimson;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Crimson Isle: your faction reputation (from the tab list's "Mage Reputation:" / "Barbarian Reputation:" widget),
 * your title, how far to the next one (and the Kuudra tier it unlocks), and how much you've gained this session.
 */
public final class FactionRep extends HudWidget {
	public static final Pattern HEADER = Pattern.compile("^\\s*(Mage|Barbarian) Reputation:\\s*([\\d,]*)\\s*$");
	private static final Pattern NUMBER = Pattern.compile("^\\s*([\\d,]+)\\b.*$");

	/** Titles and the rep they need; each one past Neutral also unlocks the next Kuudra tier. */
	static final String[] TITLES = {"Neutral", "Friendly", "Trusted", "Honored", "Hero"};
	static final int[] NEEDED = {0, 1_000, 3_000, 7_000, 12_000};
	static final String[] KUUDRA = {"Basic", "Hot", "Burning", "Fiery", "Infernal"};

	public record Rep(String faction, int rep) {}

	private static String sessionFaction = "";
	private static int sessionStart = -1;
	private static long sessionStartedAt;

	public FactionRep() {
		super("faction_rep", "Faction reputation", 4, 250);
	}

	public static void init() {
		HudManager.add(new FactionRep());
	}

	/** The faction and rep from the tab list, or null. Public for the self-test. */
	public static Rep parse(List<String> tab) {
		for (int i = 0; i < tab.size(); i++) {
			Matcher m = HEADER.matcher(tab.get(i));
			if (!m.matches()) continue;
			if (!m.group(2).isEmpty()) return new Rep(m.group(1), toInt(m.group(2)));
			for (int j = i + 1; j < Math.min(tab.size(), i + 3); j++) {
				Matcher n = NUMBER.matcher(tab.get(j));
				if (n.matches()) return new Rep(m.group(1), toInt(n.group(1)));
			}
			return null;
		}
		return null;
	}

	private static int toInt(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/** Index into {@link #TITLES} for this much rep. Public for the self-test. */
	public static int titleIndex(int rep) {
		int t = 0;
		for (int i = 0; i < NEEDED.length; i++) if (rep >= NEEDED[i]) t = i;
		return t;
	}

	public static String titleFor(int rep) {
		return TITLES[titleIndex(rep)];
	}

	private static final com.sbrat.util.FromLines<Rep> SHOWN = new com.sbrat.util.FromLines<>(FactionRep::parse);

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().crimson.factionRep;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && Locraw.mode().equalsIgnoreCase("crimson_isle") && SHOWN.of(SkyblockState.tabLines()) != null;
	}

	@Override
	public List<Component> lines() {
		Rep r = SHOWN.of(SkyblockState.tabLines());
		if (r == null) return List.of();
		long now = System.currentTimeMillis();
		if (!r.faction().equals(sessionFaction) || sessionStart < 0 || r.rep() < sessionStart) {
			sessionFaction = r.faction();
			sessionStart = r.rep();
			sessionStartedAt = now;
		}
		return build(r, r.rep() - sessionStart, now - sessionStartedAt);
	}

	@Override
	public List<Component> exampleLines() {
		return build(new Rep("Mage", 4_250), 380, 45 * 60_000L);
	}

	static List<Component> build(Rep r, int gained, long sessionMs) {
		List<Component> out = new ArrayList<>();
		boolean mage = r.faction().equals("Mage");
		ChatFormatting color = mage ? ChatFormatting.DARK_AQUA : ChatFormatting.RED;
		int t = titleIndex(r.rep());
		out.add(title(r.faction() + " reputation", color));
		out.add(Component.literal(TITLES[t] + ": ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(String.format(Locale.ROOT, "%,d", r.rep())).withStyle(ChatFormatting.WHITE)));
		if (t + 1 < TITLES.length) {
			int next = NEEDED[t + 1];
			int pct = (int) Math.floor(100.0 * (r.rep() - NEEDED[t]) / (next - NEEDED[t]));
			out.add(Component.literal(TITLES[t + 1] + ": ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.format(Locale.ROOT, "%,d to go (%d%%)", next - r.rep(), pct)).withStyle(ChatFormatting.WHITE)));
			out.add(Component.literal("Unlocks " + KUUDRA[t + 1] + " Kuudra").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			out.add(Component.literal("Max title, all Kuudra tiers open").withStyle(ChatFormatting.GREEN));
		}
		if (gained > 0) {
			String rate = sessionMs >= 60_000 ? String.format(Locale.ROOT, " (%,d/h)", Math.round(gained * 3_600_000.0 / sessionMs)) : "";
			out.add(Component.literal("Session: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.format(Locale.ROOT, "+%,d", gained) + rate).withStyle(ChatFormatting.GREEN)));
		}
		return out;
	}
}
