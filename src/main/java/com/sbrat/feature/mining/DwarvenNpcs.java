package com.sbrat.feature.mining;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Waypoints;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dwarven Mines daily NPCs. Puzzler: works out which block his arrows lead to and highlights it.
 * Fetchur: adds the item he wants to his riddle.
 */
public final class DwarvenNpcs {
	private static final Pattern PUZZLER = Pattern.compile("^\\[NPC] Puzzler: ([▲▼◀▶]{10})$");
	private static final Pattern FETCHUR = Pattern.compile("^\\[NPC] Fetchur: (?:its|theyre) ([a-zA-Z, \\-]+)$");
	private static final Map<String, String> FETCHUR_ITEMS = Map.ofEntries(
			Map.entry("yellow and see through", "Yellow Stained Glass"),
			Map.entry("circular and sometimes moves", "Compass"),
			Map.entry("expensive minerals", "Mithril"),
			Map.entry("useful during celebrations", "Firework Rocket"),
			Map.entry("hot and gives energy", "Cheap / Decent / Black Coffee"),
			Map.entry("tall and can be opened", "Any Wooden Door / Iron Door"),
			Map.entry("brown and fluffy", "Rabbit's Foot"),
			Map.entry("explosive but more than usual", "Superboom TNT"),
			Map.entry("wearable and grows", "Pumpkin"),
			Map.entry("shiny and makes sparks", "Flint and Steel"),
			Map.entry("green and some dudes trade stuff for it", "Emerald"),
			Map.entry("red and soft", "Red Wool"));

	private static BlockPos puzzlerBlock;
	private static long puzzlerUntil;

	private DwarvenNpcs() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().solvers.puzzler) return;
			Matcher m = PUZZLER.matcher(plain);
			if (m.matches()) {
				puzzlerBlock = solvePuzzler(m.group(1));
				puzzlerUntil = System.currentTimeMillis() + 3 * 60_000;
			} else if (plain.startsWith("[NPC] Puzzler: Nice")) {
				puzzlerBlock = null;
			}
		});
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().solvers.fetchur) return message;
			String item = fetchurItem(plain);
			if (item == null) return message;
			return message.copy().append(Component.literal("  → " + item).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		});
	}

	/** The item Fetchur wants for this chat line, or null. Public for the self-test. */
	public static String fetchurItem(String plain) {
		Matcher m = FETCHUR.matcher(plain);
		return m.matches() ? FETCHUR_ITEMS.get(m.group(1).trim()) : null;
	}

	/** Puzzler's arrows start at (181, 195, 135): ▲ +z, ▼ -z, ◀ +x, ▶ -x. Public for the self-test. */
	public static BlockPos solvePuzzler(String arrows) {
		int x = 181, z = 135;
		for (char c : arrows.toCharArray()) {
			switch (c) {
				case '▲' -> z++;
				case '▼' -> z--;
				case '◀' -> x++;
				case '▶' -> x--;
				default -> { }
			}
		}
		return new BlockPos(x, 195, z);
	}

	public static void render(Minecraft mc) {
		if (puzzlerBlock == null || mc.player == null) return;
		if (System.currentTimeMillis() > puzzlerUntil) {
			puzzlerBlock = null;
			return;
		}
		Waypoints.solid(new AABB(puzzlerBlock), 0x55FF55, true);
		Waypoints.text(mc, "Puzzler", Vec3.atCenterOf(puzzlerBlock).add(0, 0.8, 0), 0x55FF55);
	}
}
