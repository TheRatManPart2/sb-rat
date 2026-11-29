package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.mixin.TabOverlayAccessor;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Warns once per session when your Booster Cookie isn't active or has less than a day left (from the tab footer). */
public final class CookieWarning {
	private static final Pattern DAYS = Pattern.compile("(\\d+)d");
	private static boolean warned;

	private CookieWarning() {}

	/** "not active", "ends in 5h 2m", or null if it's fine / unknown, from the tab footer text. Public for the self-test. */
	public static String problem(String footer) {
		if (footer == null) return null;
		String[] lines = footer.split("\n");
		for (int i = 0; i < lines.length; i++) {
			if (!lines[i].trim().equals("Cookie Buff")) continue;
			String next = i + 1 < lines.length ? lines[i + 1].trim() : "";
			if (next.startsWith("Not active")) return "not active";
			Matcher d = DAYS.matcher(next);
			if (!next.isEmpty() && !d.find()) return "ends in " + next;
			return null;
		}
		return null;
	}

	public static void tick(Minecraft mc) {
		if (warned || mc.player == null || mc.player.tickCount % 100 != 0 || !SkyblockState.inSkyblock() || !SkyToolsConfig.get().misc.cookieWarning) return;
		Component footer = ((TabOverlayAccessor) mc.gui.hud.getTabList()).sbrat$footer();
		if (footer == null) return;
		String p = problem(footer.getString());
		if (p == null) {
			if (footer.getString().contains("Cookie Buff")) warned = true; // checked and fine
			return;
		}
		warned = true;
		Notify.chat(Component.literal("Booster Cookie " + p + ".").withStyle(ChatFormatting.GOLD));
	}
}
