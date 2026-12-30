package com.sbrat.feature.chat;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import com.sbrat.util.SafeRegex;
import com.sbrat.util.Text;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * User-defined chat rules, one per line: {@code regex => action}.
 * Actions: {@code hide}, {@code sound}, {@code title: Text}, {@code title+sound: Text}, {@code replace: Text}.
 * In titles and replacements, & or § start colour codes and $1, $2... insert regex groups.
 * Chat text comes from other players, so every match runs through {@link SafeRegex} (a time budget), and a
 * badly written rule can't freeze the game.
 */
public final class ChatRules {
	private enum Action { HIDE, SOUND, TITLE, TITLE_SOUND, REPLACE }

	private record Rule(Pattern pattern, Action action, String text) {}

	private static List<Rule> rules = List.of();

	private ChatRules() {}

	public static void init() {
		SkyToolsConfig.onReload(ChatRules::compile);
		compile();

		ChatBus.filter((message, plain) -> {
			for (Rule r : rules) {
				if (r.action() == Action.HIDE && SafeRegex.find(r.pattern(), plain)) return true;
			}
			return false;
		});
		ChatBus.onChat((message, plain) -> {
			for (Rule r : rules) {
				if (r.action() != Action.SOUND && r.action() != Action.TITLE && r.action() != Action.TITLE_SOUND) continue;
				Matcher m = SafeRegex.matcher(r.pattern(), plain);
				if (!SafeRegex.find(m)) continue;
				if (r.action() != Action.SOUND) Notify.title(Component.literal(expand(r.text(), m)), null, 40);
				if (r.action() != Action.TITLE) Notify.ping();
			}
		});
		ChatBus.modifyChat((message, plain) -> {
			for (Rule r : rules) {
				if (r.action() != Action.REPLACE) continue;
				Matcher m = SafeRegex.matcher(r.pattern(), plain);
				if (SafeRegex.find(m)) return Component.literal(expand(r.text(), m));
			}
			return message;
		});
	}

	private static String expand(String template, Matcher m) {
		String out = Text.codes(template);
		for (int i = m.groupCount(); i >= 1; i--) {
			String g = m.group(i);
			out = out.replace("$" + i, g == null ? "" : g);
		}
		return out;
	}

	private static void compile() {
		List<Rule> out = new ArrayList<>();
		for (String line : SkyToolsConfig.get().chat.chatRules) {
			if (line == null) continue;
			int arrow = line.lastIndexOf("=>");
			if (arrow < 0) continue;
			String regex = line.substring(0, arrow).trim();
			String actionPart = line.substring(arrow + 2).trim();
			String actionName = actionPart;
			String text = "";
			int colon = actionPart.indexOf(':');
			if (colon >= 0) {
				actionName = actionPart.substring(0, colon).trim();
				text = actionPart.substring(colon + 1).trim();
			}
			Action action = switch (actionName.toLowerCase(Locale.ROOT)) {
				case "hide" -> Action.HIDE;
				case "sound" -> Action.SOUND;
				case "title" -> Action.TITLE;
				case "title+sound", "sound+title" -> Action.TITLE_SOUND;
				case "replace" -> Action.REPLACE;
				default -> null;
			};
			if (action == null || regex.isEmpty()) {
				SkyTools.LOGGER.warn("Ignoring chat rule with unknown action: {}", line);
				continue;
			}
			try {
				out.add(new Rule(SafeRegex.compile(regex), action, text));
			} catch (PatternSyntaxException e) {
				SkyTools.LOGGER.warn("Ignoring chat rule with invalid regex: {}", line);
			}
		}
		rules = List.copyOf(out);
	}
}
