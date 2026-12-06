package com.sbrat.feature.safety;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Warns you about the social-engineering side of SkyBlock scams: other players posting links or
 * classic "free coins / double your coins / claim your reward" bait. It never hides the message
 * and never acts for you — it just flags it, so you can decide. This protects you from exactly the
 * kind of account-theft ("RAT") links that get passed around in chat.
 */
public final class ScamGuard {
	private static final Pattern URL = Pattern.compile(
			"\\b((?:https?://)?(?:[a-z0-9-]+\\.)+[a-z]{2,})(?:/\\S*)?", Pattern.CASE_INSENSITIVE);
	private static final Pattern SCAM_PHRASE = Pattern.compile(
			"(?i)(free coins|double (?:your )?coins|free (?:carry|carries|nitro|rank|gems)|"
					+ "claim your (?:reward|prize|gift)|dupe method|coin dupe|visit .*to claim|"
					+ "giving away|giveaway.*(?:join|click)|verify your account|log ?in to claim)");
	/** Hosts that are safe to see in chat. */
	private static final String[] SAFE_HOSTS = {"hypixel.net", "wiki.hypixel.net", "store.hypixel.net", "hypixelskyblock.minecraft.wiki"};

	private static final Deque<String> recent = new ArrayDeque<>();

	private ScamGuard() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().misc.scamWarnings || !SkyblockState.onHypixel()) return;
			String reason = reason(plain);
			if (reason == null) return;
			String keyText = plain.length() > 80 ? plain.substring(0, 80) : plain;
			if (recent.contains(keyText)) return;
			recent.addLast(keyText);
			if (recent.size() > 20) recent.removeFirst();
			Notify.chat(Component.literal("⚠ Possible scam: " + reason
							+ ". Never click unknown links, give items, or enter logins to \"claim\" anything.")
					.withStyle(ChatFormatting.RED));
			Notify.sound(SoundEvents.NOTE_BLOCK_PLING, 0.5f);
		});
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().misc.scamWarnings || !SkyblockState.onHypixel()) return message;
			return reason(plain) != null
					? Component.literal("§c⚠ ").append(message)
					: message;
		});
	}

	/** Why this line looks like a scam, or null if it's fine. Public for the self-test. */
	public static String reason(String plain) {
		String unsafe = unsafeLink(plain);
		boolean phrase = SCAM_PHRASE.matcher(plain).find();
		if (unsafe != null && phrase) return "a link (" + unsafe + ") with a classic bait phrase";
		if (unsafe != null) return "an external link (" + unsafe + ")";
		if (phrase) return "a classic bait phrase";
		return null;
	}

	/** The first link whose host isn't a Hypixel domain, or null. */
	private static String unsafeLink(String plain) {
		Matcher m = URL.matcher(plain);
		while (m.find()) {
			String host = m.group(1).toLowerCase(Locale.ROOT);
			if (host.startsWith("http://")) host = host.substring(7);
			else if (host.startsWith("https://")) host = host.substring(8);
			if (!looksLikeHost(host)) continue;
			boolean safe = false;
			for (String s : SAFE_HOSTS) {
				if (host.equals(s) || host.endsWith("." + s)) safe = true;
			}
			if (!safe) return host;
		}
		return null;
	}

	private static boolean looksLikeHost(String host) {
		int dot = host.lastIndexOf('.');
		if (dot < 1 || dot == host.length() - 1) return false;
		String tld = host.substring(dot + 1);
		// Avoid flagging decimals and "e.g" by requiring a 2+ letter TLD.
		return tld.length() >= 2 && tld.chars().allMatch(Character::isLetter);
	}
}
