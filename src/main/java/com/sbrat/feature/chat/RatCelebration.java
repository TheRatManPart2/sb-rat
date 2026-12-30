package com.sbrat.feature.chat;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * SB-Rat's favourite drop: when you get a Rat pet, throw a party. Rainbow title, a fanfare, fireworks and
 * confetti around you for a few seconds, and a line in chat. Everything is client-side; nobody else sees it.
 */
public final class RatCelebration {
	/** How long the party lasts, in ticks. */
	static final int LENGTH = 100;
	private static final ChatFormatting[] RAINBOW = {
			ChatFormatting.RED, ChatFormatting.GOLD, ChatFormatting.YELLOW, ChatFormatting.GREEN,
			ChatFormatting.AQUA, ChatFormatting.BLUE, ChatFormatting.LIGHT_PURPLE };
	private static final RandomSource RANDOM = RandomSource.create();

	/** Ticks left in the current party, 0 when there isn't one. */
	private static int left;
	private static String petName = "Rat";

	private RatCelebration() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().chat.ratPetCelebration || !SkyblockState.onHypixel()) return;
			String pet = ratPet(plain);
			if (pet != null) start(pet);
		});
	}

	/**
	 * The pet's name ("Rat", or with its rarity, like "Legendary Rat") if this chat line is you getting a Rat pet,
	 * otherwise null. Public for the self-test.
	 */
	public static String ratPet(String plain) {
		String name = DropTooltips.dropName(plain);
		if (name == null) return null;
		String bare = name.replaceFirst("^\\[Lvl \\d+] ", "")
				.replaceFirst("(?i)^(common|uncommon|rare|epic|legendary|mythic) ", "")
				.replaceFirst("(?i) pet$", "")
				.trim();
		return bare.toLowerCase(Locale.ROOT).equals("rat") ? name : null;
	}

	/** Starts the party (also used by /sbrat ratparty to try it out). */
	public static void start(String pet) {
		petName = pet;
		left = LENGTH;
		Notify.title(rainbow("RAT PET!!!").withStyle(ChatFormatting.BOLD),
				Component.literal("You got a " + pet + "! Squeak squeak!").withStyle(ChatFormatting.WHITE), 80);
		Notify.chat(rainbow("★ RAT PET DROP! ★ ").withStyle(ChatFormatting.BOLD)
				.append(Component.literal("The rats of SkyBlock salute you. Party time!").withStyle(ChatFormatting.WHITE)));
		Notify.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
	}

	public static boolean running() {
		return left > 0;
	}

	public static void tick(Minecraft mc) {
		if (left <= 0) return;
		int t = LENGTH - left;
		left--;
		Player p = mc.player;
		if (p == null || mc.level == null) {
			left = 0;
			return;
		}

		// A little fanfare: a rising arpeggio, then fireworks going off.
		switch (t) {
			case 0 -> Notify.sound(SoundEvents.NOTE_BLOCK_BELL, 1.0f);
			case 3 -> Notify.sound(SoundEvents.NOTE_BLOCK_BELL, 1.26f);
			case 6 -> Notify.sound(SoundEvents.NOTE_BLOCK_BELL, 1.5f);
			case 9 -> Notify.sound(SoundEvents.NOTE_BLOCK_BELL, 2.0f);
			case 14 -> Notify.sound(SoundEvents.PLAYER_LEVELUP, 1.2f);
			default -> {}
		}
		if (t % 12 == 4 && t < 80) Notify.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9f + RANDOM.nextFloat() * 0.3f);
		if (t % 12 == 10 && t < 86) {
			Notify.sound(t % 24 == 10 ? SoundEvents.FIREWORK_ROCKET_LARGE_BLAST : SoundEvents.FIREWORK_ROCKET_BLAST, 1.0f);
			burst(mc, p);
		}
		if (t % 12 == 2 && t >= 14 && t < 90) Notify.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0f);

		// Confetti falling around you the whole time.
		for (int i = 0; i < 6; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = 0.5 + RANDOM.nextDouble() * 2.5;
			spawn(mc, i % 2 == 0 ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
					p.getX() + Math.cos(a) * r, p.getY() + 2.5 + RANDOM.nextDouble(), p.getZ() + Math.sin(a) * r,
					0, -0.05, 0);
		}
		// Notes popping out of your head, like everyone's singing.
		if (t % 4 == 0) spawn(mc, ParticleTypes.NOTE, p.getX(), p.getY() + 2.2, p.getZ(), RANDOM.nextDouble(), 0, 0);

		// Keep the title's colours cycling while the party is on.
		if (t % 4 == 0 && left > 10) {
			// No fade-in here, so swapping the colours doesn't make the title flicker.
			Notify.title(rainbow("RAT PET!!!", t / 4).withStyle(ChatFormatting.BOLD),
					Component.literal("You got a " + petName + "! Squeak squeak!").withStyle(ChatFormatting.WHITE), 0, left);
		}
	}

	/** One firework "explosion" a few blocks above and around you. */
	private static void burst(Minecraft mc, Player p) {
		double a = RANDOM.nextDouble() * Math.PI * 2;
		double cx = p.getX() + Math.cos(a) * 3, cy = p.getY() + 4 + RANDOM.nextDouble() * 2, cz = p.getZ() + Math.sin(a) * 3;
		for (int i = 0; i < 40; i++) {
			double yaw = RANDOM.nextDouble() * Math.PI * 2, pitch = Math.acos(2 * RANDOM.nextDouble() - 1);
			double speed = 0.25 + RANDOM.nextDouble() * 0.1;
			spawn(mc, ParticleTypes.FIREWORK, cx, cy, cz,
					Math.sin(pitch) * Math.cos(yaw) * speed, Math.cos(pitch) * speed, Math.sin(pitch) * Math.sin(yaw) * speed);
		}
	}

	private static void spawn(Minecraft mc, ParticleOptions type, double x, double y, double z, double dx, double dy, double dz) {
		if (type == null) return;
		mc.level.addParticle(type, x, y, z, dx, dy, dz);
	}

	static MutableComponent rainbow(String text) {
		return rainbow(text, 0);
	}

	private static MutableComponent rainbow(String text, int shift) {
		MutableComponent out = Component.empty();
		int n = 0;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			out.append(Component.literal(String.valueOf(c)).withStyle(RAINBOW[(n + shift) % RAINBOW.length]));
			if (c != ' ') n++;
		}
		return out;
	}
}
