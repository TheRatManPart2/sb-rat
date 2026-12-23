package com.sbrat.debugger;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.sbrat.api.SbRatAddon;
import com.sbrat.compat.Compat;
import com.sbrat.core.HudManager;
import com.sbrat.core.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/**
 * SBR-DEBUGGER: an SB-Rat addon that remembers the last few minutes of what the game showed SB-Rat, and saves it
 * as a text file when something goes wrong. It has no network code: a report only leaves your computer if you send it.
 */
public final class Debugger implements SbRatAddon {
	static final String ID = "sbrdebugger";
	static final Logger LOGGER = LoggerFactory.getLogger("SBR-DEBUGGER");

	private static final DebugHud HUD = new DebugHud();
	private static KeyMapping saveKey;

	@Override
	public void onSbRatReady() {
		Watch.init();
		HudManager.add(HUD);
		saveKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sbrdebugger.save", InputConstants.UNKNOWN.getValue(),
				KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"))));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> register(dispatcher));
	}

	static void tickKey(Minecraft mc) {
		while (saveKey.consumeClick()) save("");
	}

	private static int ok(Runnable r) {
		r.run();
		return 1;
	}

	private static void register(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("sbrdebug")
				.executes(c -> ok(Debugger::help))
				.then(literal("save")
						.executes(c -> ok(() -> save("")))
						.then(argument("note", StringArgumentType.greedyString())
								.executes(c -> ok(() -> save(StringArgumentType.getString(c, "note"))))))
				.then(literal("mark")
						.then(argument("note", StringArgumentType.greedyString())
								.executes(c -> ok(() -> mark(StringArgumentType.getString(c, "note"))))))
				.then(literal("feature")
						.then(argument("name", StringArgumentType.word())
								.suggests((c, b) -> {
									String typed = b.getRemaining().toLowerCase(Locale.ROOT);
									for (String f : Report.featureNames()) {
										if (f.toLowerCase(Locale.ROOT).contains(typed)) b.suggest(f);
									}
									return b.buildFuture();
								})
								.executes(c -> ok(() -> feature(StringArgumentType.getString(c, "name"))))))
				.then(literal("hud").executes(c -> ok(() -> {
					HUD.setEnabled(!HUD.enabled());
					Notify.chat("Debugger box " + (HUD.enabled() ? "on." : "off."));
				})))
				.then(literal("clear").executes(c -> ok(() -> {
					Recorder.clear();
					Notify.chat("Debugger recording cleared.");
				})))
				.then(literal("folder").executes(c -> ok(Debugger::openFolder))));
	}

	private static void help() {
		Notify.chat(Component.literal("SBR-DEBUGGER").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal(" is recording: " + Recorder.events.size() + " events, " + Recorder.particles.size() + " particles.")
						.withStyle(ChatFormatting.GRAY)));
		row("save [note]", "save a report of the last few minutes");
		row("mark <note>", "put a note in the recording");
		row("feature <name>", "show what an SB-Rat feature remembers");
		row("hud", "show or hide the live box");
		row("folder", "open the reports folder");
		row("clear", "start the recording over");
	}

	private static void row(String command, String what) {
		Notify.chat(Component.literal("/sbrdebug " + command).withStyle(ChatFormatting.WHITE)
				.append(Component.literal("  " + what).withStyle(ChatFormatting.GRAY)));
	}

	private static void mark(String note) {
		Recorder.event("mark", Privacy.clean(note, Recorder.ownName()));
		Notify.chat("Marked.");
	}

	private static void feature(String typed) {
		String name = Report.featureNames().stream()
				.filter(f -> f.equalsIgnoreCase(typed) || f.substring(f.lastIndexOf('.') + 1).equalsIgnoreCase(typed)).findFirst().orElse(null);
		if (name == null) {
			Notify.chat("No SB-Rat feature called " + typed + ". Press Tab after /sbrdebug feature to see them.");
			return;
		}
		List<String> lines = Report.feature(name);
		Notify.chat(Component.literal(name).withStyle(ChatFormatting.YELLOW));
		if (lines.isEmpty()) Notify.chat("It doesn't remember anything.");
		for (String l : lines) Notify.chat(l.length() > 200 ? l.substring(0, 200) + "..." : l);
	}

	/** Reads the game now, then writes the file on another thread so the game doesn't stutter. */
	static void save(String note) {
		Report.Job job = Report.prepare(note);
		Thread t = new Thread(() -> {
			try {
				Path file = job.write();
				LOGGER.info("Saved {}", file.getFileName());
				Notify.chatLater(Component.literal("Saved " + file.getFileName() + " ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal("[Open folder]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
								.withClickEvent(new ClickEvent.RunCommand("/sbrdebug folder")))));
			} catch (IOException | RuntimeException e) {
				LOGGER.error("SBR-DEBUGGER: couldn't save the report", e);
				Notify.chatLater(Component.literal("Couldn't save the report: " + e.getMessage()).withStyle(ChatFormatting.RED));
			}
		}, "SBR-DEBUGGER save");
		t.setDaemon(true);
		t.start();
	}

	private static void openFolder() {
		try {
			Files.createDirectories(Report.folder());
			Compat.openUri(Report.folder().toUri());
		} catch (IOException | RuntimeException e) {
			Notify.chat("Couldn't open the folder: " + Report.folder());
		}
	}
}
