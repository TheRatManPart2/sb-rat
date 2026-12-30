package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tracks ability cooldowns:
 * - item abilities: when the action bar shows "-50 Mana (Ability Name)", the held item's lore is read for
 *   that ability's "Cooldown: Xs";
 * - pickaxe abilities: "You used your Mining Speed Boost Pickaxe Ability!" and "... is now available!".
 */
public final class AbilityCooldowns {
	private static final Pattern MANA_USE = Pattern.compile("-([\\d,]+) Mana \\(([^)]+)\\)");
	private static final Pattern ON_COOLDOWN = Pattern.compile("^This ability is on cooldown for ([\\d.]+)s\\.$");
	private static final Pattern COOLDOWN_LINE = Pattern.compile("^Cooldown: ([\\d.]+)s");
	private static final Pattern PICKAXE_USED = Pattern.compile("^You used your (.+?) Pickaxe Ability!$");
	private static final Pattern PICKAXE_READY = Pattern.compile("^(.+?) is now available!$");
	private static final Pattern PICKAXE_COOLDOWN = Pattern.compile("^Your pickaxe ability is on cooldown for ([\\d.]+)s\\.$");

	/** One running cooldown. {@code key} is the SkyBlock item ID, or "pickaxe". */
	public record Entry(String key, String name, long startedAt, long readyAt) {
		public double secondsLeft() {
			return Math.max(0, (readyAt - System.currentTimeMillis()) / 1000.0);
		}

		public double fractionDone() {
			long total = Math.max(1, readyAt - startedAt);
			return Math.max(0, Math.min(1, (System.currentTimeMillis() - startedAt) / (double) total));
		}
	}

	/** Every ability used this session, by item ID (or "pickaxe"). Kept after it's ready so items can show "R". */
	private static final Map<String, Entry> running = new LinkedHashMap<>();
	/** Items (pickaxes, drills, gauntlets) a pickaxe ability was used with: they share the "pickaxe" cooldown. */
	private static final java.util.Set<String> pickaxeItems = new java.util.HashSet<>();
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
			startHeld(ability, -1);
		});
		ChatBus.onChat((message, plain) -> {
			if (!SkyToolsConfig.get().items.abilityCooldowns) return;
			Matcher m;
			if ((m = ON_COOLDOWN.matcher(plain)).find()) {
				startHeld(null, Double.parseDouble(m.group(1)));
			} else if ((m = PICKAXE_USED.matcher(plain)).find()) {
				String name = m.group(1).trim();
				double seconds = heldPickaxeCooldown(name);
				put("pickaxe", name, seconds > 0 ? seconds : 120);
				Minecraft mc = Minecraft.getInstance();
				if (mc.player != null) {
					String held = SkyblockItems.skyblockId(mc.player.getMainHandItem());
					if (!held.isEmpty()) pickaxeItems.add(held);
				}
			} else if ((m = PICKAXE_COOLDOWN.matcher(plain)).find()) {
				Entry e = running.get("pickaxe");
				String name = e != null ? e.name() : "Pickaxe Ability";
				running.put("pickaxe", corrected(e, "pickaxe", name, Double.parseDouble(m.group(1)), System.currentTimeMillis()));
			} else if ((m = PICKAXE_READY.matcher(plain)).find()) {
				Entry e = running.get("pickaxe");
				if (e != null && e.name().equalsIgnoreCase(m.group(1).trim())) {
					running.put("pickaxe", readyNow(e, System.currentTimeMillis()));
				}
			}
		});
	}

	private static void startHeld(String abilityName, double knownSeconds) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack held = mc.player.getMainHandItem();
		String id = SkyblockItems.skyblockId(held);
		if (id.isEmpty()) return;
		long now = System.currentTimeMillis();

		double seconds = knownSeconds;
		if (seconds < 0) {
			Entry e = running.get(id);
			if (e != null && e.readyAt() > now) return; // already cooling down
			seconds = cooldownFromLore(held, abilityName);
		}
		if (seconds <= 0) return;
		String name = abilityName != null ? abilityName : running.containsKey(id) ? running.get(id).name() : held.getHoverName().getString();
		running.put(id, knownSeconds < 0 ? started(id, name, seconds, now) : corrected(running.get(id), id, name, seconds, now));
	}

	/** Hypixel said how long is left. Keeps when it started, so it still counts as a long cooldown. Public for the self-test. */
	public static Entry corrected(Entry running, String key, String name, double secondsLeft, long now) {
		long start = running != null && running.readyAt() > now ? running.startedAt() : now;
		return new Entry(key, name, start, now + (long) (secondsLeft * 1000));
	}

	/** Hypixel said it's ready. Our own timer may have run out first: then nothing changes, or it'd alert twice. Public for the self-test. */
	public static Entry readyNow(Entry e, long now) {
		return e.readyAt() <= now ? e : new Entry(e.key(), e.name(), e.startedAt(), now);
	}

	private static void put(String key, String name, double seconds) {
		running.put(key, started(key, name, seconds, System.currentTimeMillis()));
	}

	private static Entry started(String key, String name, double seconds, long now) {
		return new Entry(key, name, now, now + (long) (seconds * 1000));
	}

	private static double heldPickaxeCooldown(String abilityName) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return -1;
		return cooldownFromLore(mc.player.getMainHandItem(), abilityName);
	}

	private static double cooldownFromLore(ItemStack stack, String abilityName) {
		List<String> lore = SkyblockItems.lore(stack);
		boolean inAbility = abilityName == null;
		String wanted = abilityName == null ? "" : abilityName.toLowerCase(Locale.ROOT);
		for (String raw : lore) {
			String line = raw.trim();
			String lower = line.toLowerCase(Locale.ROOT);
			if (lower.startsWith("ability: ") || lower.startsWith("pickaxe ability: ")) {
				inAbility = abilityName == null || lower.contains(wanted);
				continue;
			}
			if (!inAbility) continue;
			Matcher m = COOLDOWN_LINE.matcher(line);
			if (m.find()) return Double.parseDouble(m.group(1));
		}
		return -1;
	}

	/**
	 * The cooldown for an item: its own ability, or the shared pickaxe ability for pickaxes/drills you've used
	 * one with. Null if this item's ability hasn't been used this session.
	 */
	public static Entry entryFor(ItemStack stack) {
		if (running.isEmpty() || stack.isEmpty()) return null;
		String id = SkyblockItems.skyblockId(stack);
		if (id.isEmpty()) return null;
		Entry e = running.get(id);
		if (e == null && pickaxeItems.contains(id)) e = running.get("pickaxe");
		return e;
	}

	/** Whether any ability was used yet, so items can have a countdown or an "R". */
	static boolean any() {
		return !running.isEmpty();
	}

	/** Seconds left on this item's ability, or 0. */
	public static double remaining(ItemStack stack) {
		Entry e = entryFor(stack);
		return e == null ? 0 : e.secondsLeft();
	}

	/** Color for a countdown: red, then orange, then yellow as it runs down. Public for the self-test. */
	public static int countdownColor(double fractionLeft) {
		if (fractionLeft > 2 / 3.0) return 0xFFFF5555;
		if (fractionLeft > 1 / 3.0) return 0xFFFFAA00;
		return 0xFFFFFF55;
	}

	/** Running cooldowns for the HUD, soonest ready first, including ones that became ready in the last few seconds. */
	public static List<Entry> all() {
		long now = System.currentTimeMillis();
		List<Entry> list = new ArrayList<>();
		for (Entry e : running.values()) if (e.readyAt() >= now - 3000) list.add(e);
		list.sort(Comparator.comparingLong(Entry::readyAt));
		return list;
	}

	/** The tracked cooldown under this key (item ID or "pickaxe"), even after it's ready. */
	public static Entry entryById(String key) {
		return running.get(key);
	}

	/** Used by the self-test. */
	public static void putForTest(String key, String name, double seconds) {
		put(key, name, seconds);
	}

	public static void clear() {
		running.clear();
		pickaxeItems.clear();
	}
}
