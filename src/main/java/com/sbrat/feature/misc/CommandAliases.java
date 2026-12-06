package com.sbrat.feature.misc;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Short command aliases such as /f7 → /joininstance catacombs_floor_seven. Only on Hypixel. Also /w hub →
 * /warp hub on SkyBlock (a /w with a player and a message is still Hypixel's whisper).
 */
public final class CommandAliases {
	private static Map<String, String> aliases = Map.of();

	private CommandAliases() {}

	public static void init() {
		SkyToolsConfig.onReload(CommandAliases::compile);
		compile();
		ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
			if (!SkyblockState.onHypixel()) return command;
			int space = command.indexOf(' ');
			String head = (space < 0 ? command : command.substring(0, space)).toLowerCase(Locale.ROOT);
			String target = aliases.get(head);
			if (target == null) {
				// Your own "w = ..." alias wins over the warp shortcut.
				if (SkyblockState.inSkyblock() && SkyToolsConfig.get().misc.warpShortcut) {
					String warp = warpShortcut(command);
					if (warp != null) return warp;
				}
				return command;
			}
			return space < 0 ? target : target + command.substring(space);
		});
	}

	/**
	 * "w hub" → "warp hub" and "w" → "warp"; null for anything else. "w Steve hi there" (a player and a
	 * message) stays a whisper, so this returns null for it. Public for the self-test.
	 */
	public static String warpShortcut(String command) {
		String[] parts = command.trim().split("\\s+");
		if (parts.length == 0 || !parts[0].equalsIgnoreCase("w") || parts.length > 2) return null;
		return parts.length == 1 ? "warp" : "warp " + parts[1];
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
