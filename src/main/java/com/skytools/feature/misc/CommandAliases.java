package com.skytools.feature.misc;

import com.skytools.config.SkyToolsConfig;
import com.skytools.util.SkyblockState;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Short command aliases such as /f7 → /joininstance catacombs_floor_seven. Only on Hypixel. */
public final class CommandAliases {
	private static Map<String, String> aliases = Map.of();

	private CommandAliases() {}

	public static void init() {
		SkyToolsConfig.onReload(CommandAliases::compile);
		compile();
		ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
			if (!SkyblockState.onHypixel() || aliases.isEmpty()) return command;
			int space = command.indexOf(' ');
			String head = (space < 0 ? command : command.substring(0, space)).toLowerCase(Locale.ROOT);
			String target = aliases.get(head);
			if (target == null) return command;
			return space < 0 ? target : target + command.substring(space);
		});
	}

	private static void compile() {
		Map<String, String> out = new HashMap<>();
		for (String line : SkyToolsConfig.get().misc.commandAliases) {
			if (line == null) continue;
			int eq = line.indexOf('=');
			if (eq <= 0) continue;
			String alias = strip(line.substring(0, eq)).toLowerCase(Locale.ROOT);
			String target = strip(line.substring(eq + 1));
			if (!alias.isEmpty() && !target.isEmpty() && !alias.contains(" ")) out.put(alias, target);
		}
		aliases = Map.copyOf(out);
	}

	private static String strip(String s) {
		s = s.trim();
		return s.startsWith("/") ? s.substring(1).trim() : s;
	}
}
