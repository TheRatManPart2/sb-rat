package com.sbrat.feature.dungeon;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * F7 / M7 role helper: the standard "ADG" roles (the ones parties expect when nobody calls different ones). It
 * reads your class from the tab list and the boss phase from chat, then shows what your class does now and next,
 * with a timer since the phase started. Your party's calls always come first.
 */
public final class F7Roles extends HudWidget {
	public static final Pattern CLASS = Pattern.compile("\\((Archer|Berserk|Healer|Mage|Tank)\\b");
	public static final Pattern PROGRESS = Pattern.compile("^.+ (?:activated a terminal|completed a device|activated a lever)! \\((\\d+)/(\\d+)\\)$");
	private static final String CORE = "The Core entrance is opening!";

	/** Steps: before boss, Maxor, Storm, Goldor sections 1–4, Necron, Wither King (M7). */
	public static final String[] STEPS = {"Clear", "Maxor", "Storm", "Goldor S1", "Goldor S2", "Goldor S3", "Goldor S4", "Necron", "Wither King"};
	public static final Map<String, String[]> ROLES = Map.of(
			"Archer", new String[]{"Clear rooms", "Help aggro Maxor", "Clear mobs, DPS Storm", "Both levers, then early enter 2",
					"Terminal 4 + right lever", "Terminal 4 (stack a lever if you can)", "Terminal 4 (stack a lever if you can)", "DPS Necron", "Dragons as called"},
			"Berserk", new String[]{"Clear rooms", "Right crystal", "Clear the red/purple side, then go down for pre-4",
					"Pre-4 (4th device), then leap", "Terminals 5, then 3", "Terminal 3", "Terminal 3", "DPS Necron", "Dragons as called"},
			"Healer", new String[]{"Clear rooms", "Help with crystals", "Pre-dev, or pads if called", "Device",
					"Device, top lever, early enter 3", "Device and levers", "Levers and device", "Keep everyone alive (M7: dig down for P5)", "Dragons as called"},
			"Mage", new String[]{"Clear rooms", "Left crystal", "Clear snipers, keep Storm's aggro", "Terminals 3 and 4",
					"Terminal 2", "Terminal 2", "Terminal 2, then the core if there's time", "DPS Necron", "Dragons as called"},
			"Tank", new String[]{"Clear rooms", "Aggro Maxor", "Pads (purple / yellow as called)", "Terminals 1 and 2",
					"Terminal 1", "Terminal 1", "Terminal 1", "Hold Necron's aggro", "Dragons as called"});

	private static int step;
	private static long stepSince;
	private static ClientLevel lastLevel;

	private F7Roles() {
		super("f7_roles", "F7 roles", 4, 221);
	}

	public static void init() {
		HudManager.add(new F7Roles());
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	static boolean onFloor() {
		String f = SkyblockState.dungeonFloor();
		return f.equals("F7") || f.equals("M7");
	}

	static void reset() {
		step = 0;
		stepSince = System.currentTimeMillis();
	}

	/** Moves to a later step (never back). */
	private static void reach(int s) {
		if (s <= step) return;
		step = Math.min(s, STEPS.length - 1);
		stepSince = System.currentTimeMillis();
	}

	/** Which step a chat line moves the run to, or -1. Public for the self-test (with the current step). */
	public static int stepFor(String plain, int current) {
		if (plain.startsWith("[BOSS] Maxor:")) return 1;
		if (plain.startsWith("[BOSS] Storm:")) return 2;
		if (plain.startsWith("[BOSS] Goldor:")) return Math.max(current, 3);
		if (plain.equals(CORE) || plain.startsWith("[BOSS] Necron:")) return 7;
		if (plain.startsWith("[BOSS] Wither King:")) return 8;
		return -1;
	}

	static void onChat(String plain) {
		if (!onFloor()) return;
		int s = stepFor(plain, step);
		if (s >= 0) {
			reach(s);
			return;
		}
		Matcher m = PROGRESS.matcher(plain);
		if (m.matches() && step >= 3 && step <= 6) {
			int done = Integer.parseInt(m.group(1)), total = Integer.parseInt(m.group(2));
			if (done == total && step < 6) reach(step + 1); // section finished: on to the next
		}
	}

	public static void tick(Minecraft mc) {
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			reset();
		}
	}

	/** Your class, from your own line in the tab list ("[42] You (Mage 42)"), or "". Public for the self-test. */
	public static String classOf(List<String> tab, String name) {
		Pattern whole = Pattern.compile("(?<!\\w)" + Pattern.quote(name) + "(?!\\w)"); // "Al" isn't "Alex"
		for (String line : tab) {
			Matcher at = whole.matcher(line);
			if (!at.find()) continue;
			Matcher m = CLASS.matcher(line);
			if (m.find(at.end())) return m.group(1);
		}
		return "";
	}

	private static final com.sbrat.util.FromLines<String> MY_CLASS = new com.sbrat.util.FromLines<>(tab -> classOf(tab, Minecraft.getInstance().player.getGameProfile().name()));

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().dungeons.roleHelper;
	}

	@Override
	public boolean visible() {
		return onFloor();
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		String cls = mc.player == null ? "" : MY_CLASS.of(SkyblockState.tabLines());
		if (cls.isEmpty()) return List.of();
		return build(cls, step, (System.currentTimeMillis() - stepSince) / 1000);
	}

	@Override
	public List<Component> exampleLines() {
		return build("Mage", 4, 9);
	}

	static List<Component> build(String cls, int s, long seconds) {
		String[] role = ROLES.get(cls);
		List<Component> out = new ArrayList<>();
		out.add(title(cls + " · " + STEPS[s], ChatFormatting.GOLD)
				.append(Component.literal(String.format(java.util.Locale.ROOT, "  %d:%02d", seconds / 60, seconds % 60)).withStyle(ChatFormatting.GRAY)));
		out.add(Component.literal("Now: ").withStyle(ChatFormatting.GRAY).append(Component.literal(role[s]).withStyle(ChatFormatting.WHITE)));
		if (s + 1 < role.length) {
			out.add(Component.literal("Next: ").withStyle(ChatFormatting.DARK_GRAY)
					.append(Component.literal(role[s + 1]).withStyle(ChatFormatting.GRAY)));
		}
		return out;
	}
}
