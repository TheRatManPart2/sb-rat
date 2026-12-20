package com.sbrat.feature.safety;

import com.sbrat.SkyTools;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * The in-game side of {@link RatGuard}: once per start, as soon as you're in a world, says which rat mods were
 * found and how to lock your account again. Keeps reminding each start until you click "I've secured my account".
 * Also keeps the scanner's signature list ({@link RatSignatures}) up to date: once a day it's downloaded from
 * SB-Rat's GitHub repository, and if there was none before, the installed mods are scanned straight away.
 */
public final class RatWarnings {
	private static final String SECURITY_PAGE = "https://account.microsoft.com/security";

	private static final long SIGNATURES_REFRESH_MS = 24 * 3600_000L;
	private static boolean signaturesChecked;

	private RatWarnings() {}

	/** Called every tick; does something only once per start, the first time a player exists. */
	public static void tick(Minecraft mc) {
		if (mc.player == null) return;
		if (!signaturesChecked) {
			signaturesChecked = true;
			refreshSignatures();
		}
		if (!RatGuard.takeAnnouncement()) return;
		List<RatGuard.Alert> alerts = RatGuard.unhandled();
		if (alerts.isEmpty()) return;
		boolean installed = RatGuard.ratInstalled();
		Notify.title(Component.literal("⚠ Rat mod detected").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
				Component.literal("Read chat to secure your account").withStyle(ChatFormatting.YELLOW), 100);
		Notify.sound(SoundEvents.NOTE_BLOCK_BASS, 0.5f);
		Notify.chat(Component.literal(installed
				? "⚠ A mod you have installed looks like a rat: it can steal your Minecraft account."
				: "⚠ A rat mod was found on this computer before. It may have stolen your login while it ran.")
				.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
		for (RatGuard.Alert a : alerts) {
			Notify.chat(Component.literal("  " + a.file + " (first seen " + a.firstSeen + "): " + String.join("; ", a.reasons))
					.withStyle(ChatFormatting.GOLD));
		}
		if (installed) {
			Notify.chat(Component.literal("1. Close Minecraft and delete that file from your mods folder.").withStyle(ChatFormatting.YELLOW));
		}
		Notify.chat(Component.literal((installed ? "2" : "1") + ". Change your Microsoft password and click \"Sign out everywhere\" ")
				.withStyle(ChatFormatting.YELLOW)
				.append(Component.literal("[Open account security]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
						.withClickEvent(new ClickEvent.OpenUrl(URI.create(SECURITY_PAGE)))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal(SECURITY_PAGE))))));
		Notify.chat(Component.literal((installed ? "3" : "2") + ". If you use Discord on this computer, change your Discord password too (that signs out stolen tokens).")
				.withStyle(ChatFormatting.YELLOW));
		if (!installed) {
			Notify.chat(Component.literal("[I've secured my account]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
					.withClickEvent(new ClickEvent.RunCommand("/sbrat ratok"))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Stop showing this reminder")))));
		}
	}

	/** Downloads the signature list if it's missing or a day old; on the first download, scans the mods now. */
	private static void refreshSignatures() {
		Path dir = RatGuard.configDir();
		if (RatSignatures.cacheAgeMillis(dir) < SIGNATURES_REFRESH_MS) return;
		boolean firstTime = RatSignatures.readCached(dir) == null;
		Http.getGithubFile(RatSignatures.SOURCE, RatSignatures.MAX_BYTES)
				.thenAccept(bytes -> {
					try {
						RatScan.Signatures signatures = RatSignatures.accept(dir, new String(bytes, StandardCharsets.UTF_8));
						if (firstTime) RatGuard.scanInGame(signatures);
					} catch (java.io.IOException | RuntimeException e) {
						SkyTools.LOGGER.warn("Rat scanner signatures not updated: {}", e.toString());
					}
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Rat scanner signatures download failed: {}", e.toString());
					return null;
				});
	}

	/** /sbrat ratok */
	public static void acknowledge() {
		if (RatGuard.ratInstalled()) {
			Notify.chat(Component.literal("A rat mod is still installed. Delete it from your mods folder first.").withStyle(ChatFormatting.RED));
			return;
		}
		RatGuard.markHandled();
		Notify.chat(Component.literal("Got it. SB-Rat will stop reminding you about that rat mod.").withStyle(ChatFormatting.GREEN));
	}
}
