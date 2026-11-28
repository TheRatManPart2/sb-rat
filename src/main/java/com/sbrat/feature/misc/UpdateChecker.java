package com.sbrat.feature.misc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.net.URI;
import java.util.Locale;

/**
 * Checks GitHub for a newer release once per session and, if there is one, says so in chat with a
 * clickable download link. It never downloads or replaces anything itself — updating is the player's
 * choice. Only talks to the public GitHub API.
 */
public final class UpdateChecker {
	private static final URI LATEST = URI.create("https://api.github.com/repos/itsme235again/sb-rat/releases/latest");
	private static final String RELEASES_PAGE = "https://github.com/itsme235again/sb-rat/releases";

	private static boolean checkedThisSession;

	private UpdateChecker() {}

	/** Called from the tick loop; runs the check at most once per session. */
	public static void checkOnce() {
		if (checkedThisSession) return;
		checkedThisSession = true;
		if (!SkyToolsConfig.get().misc.checkUpdates) return;
		run(false);
	}

	/** /sbrat update — always reports, even when up to date. */
	public static void manualCheck() {
		Notify.chat("Checking for updates...");
		run(true);
	}

	private static void run(boolean announceUpToDate) {
		Http.get(LATEST)
				.thenAccept(body -> handle(body, announceUpToDate))
				.exceptionally(e -> {
					// 404 = no releases published yet; anything else = offline / rate limited. Stay quiet
					// unless the player asked explicitly.
					if (announceUpToDate) Notify.chatLater(Component.literal("Couldn't reach GitHub to check for updates.")
							.withStyle(ChatFormatting.GRAY));
					return null;
				});
	}

	private static void handle(String body, boolean announceUpToDate) {
		JsonObject o = JsonParser.parseString(body).getAsJsonObject();
		if (!o.has("tag_name")) return;
		String latest = o.get("tag_name").getAsString();
		String url = o.has("html_url") && !o.get("html_url").isJsonNull() ? o.get("html_url").getAsString() : RELEASES_PAGE;
		String current = currentVersion();

		if (isNewer(latest, current)) {
			Notify.chatLater(Component.literal("Update available: ").withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(current + " → " + strip(latest)).withStyle(ChatFormatting.WHITE))
					.append(Component.literal("  [Download]").withStyle(s -> s
							.withColor(ChatFormatting.GREEN).withBold(true)
							.withClickEvent(new ClickEvent.OpenUrl(URI.create(url)))
							.withHoverEvent(new HoverEvent.ShowText(Component.literal("Open the releases page"))))));
		} else if (announceUpToDate) {
			Notify.chatLater(Component.literal("You're on the latest version (" + current + ").").withStyle(ChatFormatting.GREEN));
		}
	}

	public static String currentVersion() {
		return FabricLoader.getInstance().getModContainer(SkyTools.MOD_ID)
				.map(m -> m.getMetadata().getVersion().getFriendlyString())
				.orElse("0.0.0");
	}

	/** True if {@code latest} is a higher version than {@code current}. */
	public static boolean isNewer(String latest, String current) {
		int[] a = parse(latest);
		int[] b = parse(current);
		for (int i = 0; i < Math.max(a.length, b.length); i++) {
			int x = i < a.length ? a[i] : 0;
			int y = i < b.length ? b[i] : 0;
			if (x != y) return x > y;
		}
		return false;
	}

	private static int[] parse(String v) {
		String s = strip(v);
		int dash = s.indexOf('-');
		if (dash >= 0) s = s.substring(0, dash); // drop pre-release suffix
		String[] parts = s.split("\\.");
		int[] out = new int[parts.length];
		for (int i = 0; i < parts.length; i++) {
			try {
				out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
			} catch (NumberFormatException e) {
				out[i] = 0;
			}
		}
		return out;
	}

	private static String strip(String v) {
		String s = v.trim().toLowerCase(Locale.ROOT);
		return s.startsWith("v") ? s.substring(1) : s;
	}
}
