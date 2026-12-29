package com.sbrat.feature.misc;

import com.sbrat.config.ui.Setting;
import com.sbrat.config.ui.SettingsRegistry;
import com.sbrat.core.Notify;
import com.sbrat.core.RecentErrors;
import com.sbrat.util.SkyblockState;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Tools › Bug report: copies a text to paste on Discord or GitHub. It gets posted in public, so it only holds
 * versions, which settings were changed and SB-Rat's own recent errors (see {@link RecentErrors}). No names, chat,
 * coins, coordinates, server, file paths, API key, or anything typed into a setting, and nothing is sent anywhere.
 */
public final class BugReport {
	/** Mods that often matter for a bug, by id. Any other mod is only counted: which ones you use is your business. */
	private static final Map<String, String> KNOWN_MODS = new TreeMap<>(Map.ofEntries(
			Map.entry("sodium", "Sodium"), Map.entry("iris", "Iris"), Map.entry("lithium", "Lithium"),
			Map.entry("immediatelyfast", "ImmediatelyFast"), Map.entry("entityculling", "Entity Culling"),
			Map.entry("modmenu", "Mod Menu"), Map.entry("skyhanni", "SkyHanni"), Map.entry("skyblocker", "Skyblocker"),
			Map.entry("firmament", "Firmament"), Map.entry("odin", "Odin"), Map.entry("catharsis", "Catharsis"),
			Map.entry("fabric-language-kotlin", "Fabric Language Kotlin")));
	/** Libraries inside other mods, and the game's own parts: not worth counting. */
	private static final List<String> NOT_MODS = List.of("minecraft", "java", "fabricloader", "fabric-api", "sbrat", "mixinextras");
	private static final int MAX_SETTINGS = 80;

	private BugReport() {}

	/** Copies the report and says where to paste it. */
	public static void copy() {
		Minecraft.getInstance().keyboardHandler.setClipboard(text());
		Notify.chat(Component.literal("Bug report copied. Paste it with a few words on what went wrong: ").withStyle(ChatFormatting.GRAY)
				.append(link("[Discord]", SettingsRegistry.DISCORD_URL)).append(" ")
				.append(link("[GitHub]", SettingsRegistry.REPO_URL + "/issues/new")));
		Notify.chat("It has your versions, the settings you changed and SB-Rat's recent errors. No names, chat, coins or keys.");
	}

	private static Component link(String label, String url) {
		return Component.literal(label).withStyle(s -> s.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.OpenUrl(URI.create(url)))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(url))));
	}

	/** The whole report. Public for the self-test. */
	public static String text() {
		Minecraft mc = Minecraft.getInstance();
		List<String> about = new ArrayList<>();
		about.add("SB-Rat " + version("sbrat") + ", Minecraft " + version("minecraft"));
		about.add("Fabric Loader " + version("fabricloader") + ", Fabric API " + version("fabric-api"));
		about.add("Java " + Runtime.version().feature() + ", " + system(System.getProperty("os.name", "")) + ", "
				+ Runtime.getRuntime().maxMemory() / (1024 * 1024) + " MB memory");
		about.add("Window " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", GUI scale " + mc.getWindow().getGuiScale());
		about.add(SkyblockState.inSkyblock() ? "On SkyBlock: " + place(SkyblockState.area()) : "Not on SkyBlock");
		about.add("Other mods: " + mods());
		return build(about, changedSettings(), RecentErrors.all(), System.currentTimeMillis());
	}

	/** Puts the parts together, in a code block so Discord and GitHub show it as it is. Public for the tests. */
	public static String build(List<String> about, List<String> settings, List<RecentErrors.Entry> errors, long now) {
		StringBuilder sb = new StringBuilder("```\nSB-Rat bug report\n");
		for (String line : about) sb.append(line).append('\n');
		sb.append("\nChanged settings (").append(settings.size()).append(")\n");
		for (String line : settings.subList(0, Math.min(MAX_SETTINGS, settings.size()))) sb.append("- ").append(line).append('\n');
		if (settings.size() > MAX_SETTINGS) sb.append("- and ").append(settings.size() - MAX_SETTINGS).append(" more\n");
		sb.append("\nRecent errors (").append(errors.size()).append(")\n");
		for (RecentErrors.Entry e : errors) {
			long minutes = Math.max(0, (now - e.lastAt()) / 60_000);
			sb.append("- ").append(e.what()).append(" [").append(e.times() > 1 ? e.times() + " times, last " : "")
					.append(minutes).append(" min ago]\n");
			for (String at : e.where()) sb.append("    at ").append(at).append('\n');
		}
		return sb.append("```\n").toString();
	}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("none");
	}

	/** Only the kind of system, not its exact build. Public for the tests. */
	public static String system(String osName) {
		String os = osName.toLowerCase(Locale.ROOT);
		return os.contains("win") && !os.contains("darwin") ? "Windows" : os.contains("mac") || os.contains("darwin") ? "macOS"
				: os.contains("linux") ? "Linux" : "another system";
	}

	/** The island you're on, without whose it is when you're visiting someone. Public for the tests. */
	public static String place(String area) {
		if (area.isBlank()) return "place unknown";
		return area.matches("(?i).*\\b\\w+['’]s? (island|garden)\\b.*") ? "a player's island" : area;
	}

	private static String mods() {
		List<String> named = new ArrayList<>();
		int others = 0;
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			String id = m.getMetadata().getId();
			String name = KNOWN_MODS.get(id);
			if (name != null) named.add(name + " " + m.getMetadata().getVersion().getFriendlyString());
			else if (m.getContainingMod().isEmpty() && !NOT_MODS.contains(id)) others++;
		}
		named.sort(String.CASE_INSENSITIVE_ORDER);
		if (others > 0) named.add((named.isEmpty() ? "" : "and ") + others + (named.isEmpty() ? "" : " more"));
		return named.isEmpty() ? "none" : String.join(", ", named);
	}

	/** Every setting that isn't on its default. For lists you typed yourself, only how long they are. Public for the self-test. */
	public static List<String> changedSettings() {
		List<String> out = new ArrayList<>();
		for (Setting.Category c : SettingsRegistry.categories()) {
			for (Setting.Section sec : c.sections()) {
				if (sec.title().equals(SettingsRegistry.QUICK_SWITCHES)) continue; // copies of rows on other pages
				for (Setting s : sec.settings()) {
					String value = s.modified() ? value(s) : "";
					if (!value.isEmpty()) out.add(c.name() + " > " + sec.title() + " > " + s.name + ": " + value);
				}
			}
		}
		return out;
	}

	private static String value(Setting s) {
		if (s instanceof Setting.Toggle t) return t.get() ? "on" : "off";
		if (s instanceof Setting.Slider sl) return sl.display();
		if (s instanceof Setting.Choice ch) return ch.options.contains(ch.get()) ? ch.get() : "custom";
		if (s instanceof Setting.Color col) return String.format("#%06X", col.get());
		if (s instanceof Setting.StringList l) return l.get().size() + (l.get().size() == 1 ? " line" : " lines") + " of your own";
		return "";
	}
}
