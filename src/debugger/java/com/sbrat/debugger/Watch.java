package com.sbrat.debugger;

import com.sbrat.core.Notify;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.Locale;

/** Listens to the game and fills the {@link Recorder}. Only looks: it never clicks, sends or changes anything. */
final class Watch {
	private static Screen screen;
	private static int screenTicks;
	private static String place = "";
	private static long lastTick;

	private static BlockPos clicked;
	private static Field guessField;
	private static boolean guessMissing;
	private static Vec3 guess, seenGuess;
	private static int guessTicks;

	private Watch() {}

	static void init() {
		// ALLOW_GAME sees every line as the server sent it, also the ones SB-Rat hides.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			safely("chat", () -> {
				String plain = Text.strip(message);
				if (overlay) {
					Recorder.bar(plain);
				} else {
					Recorder.chat(plain);
					if (!plain.contains(": ") && plain.toLowerCase(Locale.ROOT).contains("griffin burrow")) dug();
				}
			});
			return true;
		});
		ClientSendMessageEvents.COMMAND.register(command -> safely("command", () -> Recorder.event("command", Privacy.command(command))));
		UseItemCallback.EVENT.register((player, level, hand) -> {
			safely("click", () -> click(player, "right-click", null));
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			safely("click", () -> click(player, "right-click", hit.getBlockPos().immutable()));
			return InteractionResult.PASS;
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> {
			safely("click", () -> click(player, "left-click", pos.immutable()));
			return InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> safely("tick", () -> tick(mc)));
	}

	/** A debugger bug must never cost you your connection or your game: it's logged and skipped. */
	static void safely(String what, Runnable r) {
		try {
			r.run();
		} catch (RuntimeException | LinkageError e) {
			Debugger.LOGGER.error("SBR-DEBUGGER: {} failed", what, e);
		}
	}

	private static void click(Player player, String how, BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (player != mc.player) return;
		if (pos != null) clicked = pos;
		ItemStack held = player.getMainHandItem();
		String id = SkyblockItems.skyblockId(held);
		if (id.isEmpty() && pos == null) return;
		StringBuilder sb = new StringBuilder(how).append(" with ").append(id.isEmpty() ? Values.item(held) : id);
		if (pos != null) sb.append(" on ").append(Values.block(mc, pos)).append(" at ").append(Values.pos(pos));
		sb.append(" | eyes ").append(Values.vec(player.getEyePosition()))
				.append(String.format(Locale.ROOT, " yaw %.1f pitch %.1f", player.getYRot(), player.getXRot()));
		Recorder.event("click", sb.toString());
	}

	private static void tick(Minecraft mc) {
		Debugger.tickKey(mc);
		long now = System.currentTimeMillis();
		if (mc.player != null && lastTick != 0 && now - lastTick > 400) {
			Recorder.event("lag", "the game stood still for " + (now - lastTick) + " ms");
		}
		lastTick = now;

		String here = SkyblockState.inSkyblock() ? SkyblockState.area() + " | " + SkyblockState.location() + " | mode " + Locraw.mode()
				+ " | server " + SkyblockState.serverId() : mc.player == null ? "not in a world" : "not on SkyBlock";
		if (!here.equals(place)) {
			place = here;
			Recorder.event("place", here);
		}
		tickMenu(mc);
		tickGuess();
		AfterDig.tick(mc, now);
	}

	/** Notes every screen you open. A menu's items are read half a second later: Hypixel fills them in after opening. */
	private static void tickMenu(Minecraft mc) {
		Screen now = mc.gui.screen();
		if (now != screen) {
			screen = now;
			screenTicks = 0;
			if (now != null) Recorder.event("screen", now.getClass().getSimpleName() + " \"" + Privacy.clean(Text.strip(now.getTitle()), Recorder.ownName()) + "\"");
			return;
		}
		if (now == null || ++screenTicks != 10 || !(now instanceof AbstractContainerScreen<?> menu)) return;
		StringBuilder sb = new StringBuilder(Text.strip(now.getTitle())).append('\n');
		for (Slot slot : menu.getMenu().slots) {
			// your own inventory isn't part of the menu
			if (mc.player != null && slot.container == mc.player.getInventory()) continue;
			ItemStack stack = slot.getItem();
			String name = SkyblockItems.name(stack);
			if (stack.isEmpty() || name.isBlank()) continue;
			sb.append("  slot ").append(slot.index).append(": ").append(Values.item(stack)).append('\n');
			for (String line : SkyblockItems.lore(stack)) if (!line.isBlank()) sb.append("      ").append(line).append('\n');
		}
		Recorder.menus.add(new Recorder.Event(System.currentTimeMillis(), "menu", Privacy.clean(sb.toString(), Recorder.ownName())));
	}

	// ---- Diana: how far off was the guess? ----

	/** Follows SB-Rat's burrow guess, and notes it once it has stopped moving for half a second. */
	private static void tickGuess() {
		Vec3 now = readGuess();
		if (now == null) return;
		if (!now.equals(seenGuess)) {
			seenGuess = now;
			guessTicks = 0;
		} else if (++guessTicks == 10 && !now.equals(guess)) {
			guess = now;
			Recorder.event("diana", "SB-Rat guesses the next burrow at " + Values.vec(now));
		}
	}

	private static Vec3 readGuess() {
		if (guessMissing) return null;
		try {
			if (guessField == null) {
				guessField = Class.forName("com.sbrat.feature.events.Burrows").getDeclaredField("guess");
				guessField.setAccessible(true);
			}
			return guessField.get(null) instanceof Vec3 v ? v : null;
		} catch (ReflectiveOperationException | RuntimeException e) {
			guessMissing = true;
			Recorder.event("diana", "can't read the burrow guess in this SB-Rat version: " + e);
			return null;
		}
	}

	/** You dug a burrow: compare it with the last guess. */
	private static void dug() {
		AfterDig.start();
		if (clicked == null) return;
		Vec3 g = guess != null ? guess : seenGuess;
		if (g == null) {
			Recorder.event("diana", "dug a burrow at " + Values.pos(clicked) + " with no guess before it");
		} else {
			double off = Math.hypot(g.x - clicked.getX() - 0.5, g.z - clicked.getZ() - 0.5);
			String text = String.format(Locale.ROOT, "%.1f blocks off", off);
			Recorder.event("diana", "dug a burrow at " + Values.pos(clicked) + ", guess was " + Values.vec(g) + ": " + text);
			Notify.chatLater(net.minecraft.network.chat.Component.literal("Debugger: the burrow guess was " + text + ".")
					.withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		guess = null;
		seenGuess = null;
	}

	static Vec3 guess() {
		return guess;
	}
}
