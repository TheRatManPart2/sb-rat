package com.skytools.feature.item;

import com.skytools.config.SkyToolsConfig;
import com.skytools.core.ChatBus;
import com.skytools.util.SkyblockItems;
import com.skytools.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tracks item ability cooldowns. When the action bar shows "-50 Mana (Ability Name)",
 * the held item's lore is read for that ability's "Cooldown: Xs".
 */
public final class AbilityCooldowns {
	private static final Pattern MANA_USE = Pattern.compile("-([\\d,]+) Mana \\(([^)]+)\\)");
	private static final Pattern ON_COOLDOWN = Pattern.compile("^This ability is on cooldown for ([\\d.]+)s\\.$");
	private static final Pattern COOLDOWN_LINE = Pattern.compile("^Cooldown: ([\\d.]+)s");

	/** SkyBlock item ID → time the cooldown ends. */
	private static final Map<String, Long> readyAt = new HashMap<>();
	private static String lastAbility = "";
	private static long lastAbilityAt;

	private AbilityCooldowns() {}

	public static void init() {
		ChatBus.onActionBar((message, plain) -> {
			if (!SkyToolsConfig.get().items.abilityCooldowns || !SkyblockState.inSkyblock()) return;
			Matcher m = MANA_USE.matcher(plain);
			if (!m.find()) return;
			String ability = m.group(2).trim();
			long now = System.currentTimeMillis();
			// The action bar repeats for a second or two; only count a new use.
			if (ability.equals(lastAbility) && now - lastAbilityAt < 300) {
				lastAbilityAt = now;
				return;
			}
			lastAbility = ability;
			lastAbilityAt = now;
			start(ability, -1);
		});
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().items.abilityCooldowns) return;
			Matcher m = ON_COOLDOWN.matcher(plain);
			if (m.find()) start(null, Double.parseDouble(m.group(1)));
		});
	}

	private static void start(String abilityName, double knownSeconds) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack held = mc.player.getMainHandItem();
		String id = SkyblockItems.skyblockId(held);
		if (id.isEmpty()) return;
		long now = System.currentTimeMillis();

		double seconds = knownSeconds;
		if (seconds < 0) {
			Long ready = readyAt.get(id);
			if (ready != null && ready > now) return; // already cooling down
			seconds = cooldownFromLore(held, abilityName);
		}
		if (seconds > 0) readyAt.put(id, now + (long) (seconds * 1000));
	}

	private static double cooldownFromLore(ItemStack stack, String abilityName) {
		List<String> lore = SkyblockItems.lore(stack);
		boolean inAbility = abilityName == null;
		String wanted = abilityName == null ? "" : abilityName.toLowerCase(Locale.ROOT);
		for (String raw : lore) {
			String line = raw.trim();
			if (line.toLowerCase(Locale.ROOT).startsWith("ability: ")) {
				inAbility = abilityName == null || line.toLowerCase(Locale.ROOT).contains(wanted);
				continue;
			}
			if (!inAbility) continue;
			Matcher m = COOLDOWN_LINE.matcher(line);
			if (m.find()) return Double.parseDouble(m.group(1));
		}
		return -1;
	}

	/** Seconds left on this item's ability, or 0. */
	public static double remaining(ItemStack stack) {
		if (readyAt.isEmpty()) return 0;
		String id = SkyblockItems.skyblockId(stack);
		if (id.isEmpty()) return 0;
		Long ready = readyAt.get(id);
		if (ready == null) return 0;
		long left = ready - System.currentTimeMillis();
		if (left <= 0) {
			readyAt.remove(id);
			return 0;
		}
		return left / 1000.0;
	}
}
