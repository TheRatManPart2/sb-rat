package com.sbrat;

import com.sbrat.feature.party.Party;
import com.sbrat.feature.party.PartyClasses;
import com.sbrat.feature.party.PartyPanelScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Temporary: screenshots of the party panel. */
public final class GalleryShots {
	private static int step, wait = 300;
	private static final String[] NAMES = {"loading", "leader", "leader-hover", "classes", "member", "eight", "none"};

	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || wait-- > 0) return;
		if (step > 0) run("import", "-window", "root", "-quality", "92", "shots/" + System.getProperty("sbrat.gallery") + "-" + NAMES[step - 1] + ".jpg");
		if (step == NAMES.length) {
			mc.stop();
			return;
		}
		String me = mc.player.getGameProfile().name();
		var classes = com.sbrat.config.SkyToolsConfig.get().dungeons;
		String mine = "§eParty Leader: §6[MVP§2++§6] " + me + " §a●", mods = "§eParty Moderators: §b[MVP§c+§b] Squeakers §a●";
		String rest = "§eParty Members: §a[VIP] TunnelRat §a● §b[MVP] GoudaMage §a● §7LilWhiskers §c●";
		switch (NAMES[step++]) {
			case "loading" -> {
				classes.dupeClassWarning = false;
				run("xdotool", "mousemove", "20", "20");
				mc.setScreenAndShow(new PartyPanelScreen(null));
			}
			case "leader" -> party(mine, mods, rest);
			case "leader-hover" -> run("xdotool", "mousemove", "760", "400");
			case "classes" -> {
				run("xdotool", "mousemove", "20", "20");
				classes.dupeClassWarning = true;
				String[] who = {me, "Squeakers", "TunnelRat", "GoudaMage", "LilWhiskers"}, cls = {"Mage", "Berserk", "Archer", "Mage", "Healer"};
				for (int i = 0; i < 5; i++) PartyClasses.put(who[i], cls[i], 30, PartyClasses.Source.values()[0]);
			}
			case "member" -> {
				classes.dupeClassWarning = false;
				party("§eParty Leader: §b[MVP§c+§b] Squeakers §c●", "§eParty Members: §a[VIP] TunnelRat §a● §6[MVP§2++§6] " + me + " §a● §7WWWWWWWWWWWWWWWW §a●");
			}
			case "eight" -> party(mine, mods, rest + " §7Notch §a● §7jeb_ §a● §7Dinnerbone §a●");
			case "none" -> {
				String l = "You are not currently in a party.";
				Party.read(Component.literal(l), l);
			}
		}
		wait = 120;
	}

	private static void party(String... lines) {
		Party.read(Component.literal("Party Members (5)"), "Party Members (5)");
		for (String l : lines) {
			var c = Component.empty();
			for (String p : l.split("(?=§.)")) c.append(Component.literal(p.substring(2)).withStyle(ChatFormatting.getByCode(p.charAt(1))));
			Party.read(c, c.getString());
		}
	}

	private static void run(String... cmd) {
		try {
			SkyTools.LOGGER.info("GALLERY {} {}", String.join(" ", cmd), new ProcessBuilder(cmd).inheritIO().start().waitFor());
		} catch (Exception e) {
			SkyTools.LOGGER.error("GALLERY command", e);
		}
	}
}
