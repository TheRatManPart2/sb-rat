package com.sbrat.feature.hud;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.data.Election;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.TabList;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The simple text widgets. */
public final class Widgets {
	private Widgets() {}

	public static void init() {
		HudManager.add(new Pet());
		HudManager.add(new Mayor());
		HudManager.add(new Clock());
		HudManager.add(new YawPitch());
		HudManager.add(new CustomText());
		HudManager.add(new TabWidgets());
		Pet.listen();
	}

	private static Component kv(String key, String value, ChatFormatting valueColor) {
		return Component.literal(key + ": ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(value).withStyle(valueColor));
	}

	/**
	 * The tab list's bank value ("1,234,567,890" or co-op "1.2B / 300M") in K / M / B / T.
	 * Empty if there's no bank line; unknown formats are shown as they are. Public for the self-test.
	 */
	public static String formatBank(String raw) {
		if (raw == null || raw.isBlank()) return "";
		StringBuilder out = new StringBuilder();
		for (String part : raw.split("/")) {
			double v = Numbers.parse(part.trim());
			if (Double.isNaN(v)) return raw.trim();
			if (!out.isEmpty()) out.append(" / ");
			out.append(Numbers.coins(v));
		}
		return out.toString();
	}

	/** Current pet, from the tab list "Pet:" widget or autopet / summon chat messages. */
	static final class Pet extends HudWidget {
		private static final Pattern SUMMON = Pattern.compile("^(?:You summoned your|Autopet equipped your) (.+?)!(?: VIEW RULE)?$");
		private static final Pattern DESPAWN = Pattern.compile("^You despawned your .+!$");
		private static String fromChat = "";

		Pet() { super("pet", "Pet", 4, 120); }

		static void listen() {
			ChatBus.onChat((message, plain) -> {
				Matcher m = SUMMON.matcher(plain);
				if (m.find()) fromChat = m.group(1);
				else if (DESPAWN.matcher(plain).find()) fromChat = "None";
			});
		}

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.pet; }

		@Override
		public List<Component> lines() {
			List<String> widget = TabList.widget("Pet");
			String pet = widget.size() > 1 ? widget.get(1).trim() : fromChat;
			if (pet.isEmpty()) return List.of();
			List<Component> out = new ArrayList<>();
			out.add(title(pet, ChatFormatting.GREEN));
			if (SkyToolsConfig.get().hud.petDetails) {
				// Everything Hypixel lists under the pet in the tab list (pet growth, XP, …), a few lines at most.
				for (int i = 2; i < widget.size() && out.size() < 5; i++) {
					String line = widget.get(i).trim();
					if (!line.isEmpty()) out.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
				}
			}
			return out;
		}

		@Override
		public List<Component> exampleLines() {
			Component name = title("[Lvl 100] Golden Dragon", ChatFormatting.GREEN);
			if (!SkyToolsConfig.get().hud.petDetails) return List.of(name);
			return List.of(name,
					Component.literal("MAX LEVEL").withStyle(ChatFormatting.GRAY));
		}
	}

	static final class Mayor extends HudWidget {
		Mayor() { super("mayor", "Mayor", 4, 184); }

		private static Component mayorLine(String name) {
			return title(name, ChatFormatting.GOLD).append(Component.literal("  Mayor").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false)));
		}

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.mayor; }

		@Override
		public List<Component> lines() {
			Election.Official mayor = Election.mayor();
			if (mayor == null) return List.of();
			List<Component> out = new ArrayList<>();
			out.add(mayorLine(mayor.name()));
			for (String perk : mayor.perks()) out.add(Component.literal(" " + perk).withStyle(ChatFormatting.GRAY));
			Election.Official minister = Election.minister();
			if (minister != null) {
				out.add(kv("Minister", minister.name(), ChatFormatting.YELLOW));
				for (String perk : minister.perks()) out.add(Component.literal(" " + perk).withStyle(ChatFormatting.GRAY));
			}
			return out;
		}

		@Override
		public List<Component> exampleLines() {
			return List.of(mayorLine("Diana"), Component.literal(" Mythological Ritual").withStyle(ChatFormatting.GRAY));
		}
	}

	static final class Clock extends HudWidget {
		private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("HH:mm");
		private static final DateTimeFormatter H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT);

		Clock() { super("clock", "Clock", 300, 4); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.clock; }
		@Override public boolean visible() { return true; }

		@Override
		public List<Component> lines() {
			var fmt = SkyToolsConfig.get().hud.clock24h ? H24 : H12;
			return List.of(Component.literal(LocalTime.now().format(fmt)).withStyle(ChatFormatting.WHITE));
		}
	}

	static final class YawPitch extends HudWidget {
		YawPitch() { super("yaw_pitch", "Yaw / pitch", 300, 20); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.yawPitch; }
		@Override public boolean visible() { return mc().player != null; }

		@Override
		public List<Component> lines() {
			var p = mc().player;
			if (p == null) return List.of();
			float yaw = Mth.wrapDegrees(p.getYRot());
			return List.of(
					kv("Yaw", String.format(Locale.ROOT, "%.2f", yaw), ChatFormatting.WHITE),
					kv("Pitch", String.format(Locale.ROOT, "%.2f", p.getXRot()), ChatFormatting.WHITE));
		}
	}

	static final class CustomText extends HudWidget {
		CustomText() { super("custom_text", "Custom text", 300, 50); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.customText; }
		@Override public boolean visible() { return SkyblockState.onHypixel(); }
		@Override protected boolean hasTitle() { return false; }

		@Override
		public List<Component> lines() {
			List<Component> out = new ArrayList<>();
			for (String line : SkyToolsConfig.get().hud.customTextLines) {
				if (line != null) out.add(Component.literal(Text.codes(line)));
			}
			return out;
		}
	}

	/** Chosen tab-list sections (Commissions, Powders, ...) drawn on screen. */
	static final class TabWidgets extends HudWidget {
		TabWidgets() { super("tab_widgets", "Tab widgets", 4, 200); }

		@Override public boolean enabled() { return SkyToolsConfig.get().hud.tabWidgets; }

		@Override
		public List<Component> lines() {
			List<Component> out = new ArrayList<>();
			for (String name : SkyToolsConfig.get().hud.tabWidgetNames) {
				if (name == null || name.isBlank()) continue;
				List<String> lines = TabList.widget(name.trim());
				if (lines.isEmpty()) continue;
				if (!out.isEmpty()) out.add(Component.empty());
				String head = lines.get(0).trim().replaceAll(":$", "");
				out.add(out.isEmpty() ? title(head, ChatFormatting.YELLOW) : Component.literal(head).withStyle(ChatFormatting.YELLOW));
				for (int i = 1; i < lines.size(); i++) out.add(Component.literal(lines.get(i).trim()).withStyle(ChatFormatting.WHITE));
			}
			return out;
		}

		@Override
		public List<Component> exampleLines() {
			return List.of(title("Commissions", ChatFormatting.YELLOW),
					Component.literal("Mithril Miner: 45%"), Component.literal("Goblin Slayer: DONE"));
		}
	}
}
