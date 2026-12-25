package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.util.ServerTicks;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * F3 / M3: counts down to when to use the Fire Freeze Staff, so the Professor is frozen as he comes down. Runs from the
 * line he says once his guardians are dead, in server ticks so lag doesn't throw it off. You use the staff yourself.
 */
public final class FireFreeze extends HudWidget {
	static final String LINE = "The Professor: Oh? You found my Guardians";
	private static final String STAFF = "FIRE_FREEZE_STAFF";
	/** How long "NOW" stays up. */
	private static final int NOW_TICKS = 40;

	private static boolean running, said;
	private static long useAt;
	private static ClientLevel lastLevel;

	private FireFreeze() {
		super("fire_freeze", "Fire Freeze timer", 0, 0);
	}

	public static void init() {
		HudManager.add(new FireFreeze());
		ChatBus.onChat((message, plain) -> {
			if (!isStart(plain.trim()) || !SkyToolsConfig.get().dungeons.fireFreezeTimer || !SkyblockState.inDungeon() || !hasStaff()) return;
			running = true;
			said = false;
			useAt = ServerTicks.now() + ticks(SkyToolsConfig.get().dungeons.fireFreezeDelay);
		});
	}

	/** Public for the self-test. */
	public static boolean isStart(String plain) {
		return plain.startsWith("[BOSS] " + LINE);
	}

	/** Tenths of a second as ticks. */
	static int ticks(int tenths) {
		return tenths * 2;
	}

	private static boolean hasStaff() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return false;
		for (int slot = 0; slot < 36; slot++) if (STAFF.equals(SkyblockItems.skyblockId(mc.player.getInventory().getItem(slot)))) return true;
		return false;
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			running = false;
		}
		if (!running) return;
		long left = useAt - ServerTicks.now();
		if (left <= 0 && !said) {
			said = true;
			Notify.title(Component.literal("Fire Freeze!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), null, 0, 20);
			Notify.ping();
		}
		if (left <= -NOW_TICKS) running = false;
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().dungeons.fireFreezeTimer;
	}

	@Override
	public boolean visible() {
		return running && SkyblockState.inDungeon();
	}

	/** Under the crosshair, where you're looking. */
	@Override
	public int[] defaultPosition(int screenW, int screenH, int width, int height) {
		return new int[]{(screenW - width) / 2, screenH / 2 + 48};
	}

	@Override
	public List<Component> lines() {
		return running ? List.of(line(useAt - ServerTicks.now())) : List.of();
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(line(64));
	}

	/** Public for the self-test. */
	public static Component line(long ticksLeft) {
		return Component.literal("Fire Freeze: ").withStyle(ChatFormatting.AQUA).append(ticksLeft > 0
				? Component.literal(ticksLeft / 20 + "." + ticksLeft % 20 / 2 + "s").withStyle(ChatFormatting.YELLOW)
				: Component.literal("NOW").withStyle(ChatFormatting.GREEN));
	}
}
