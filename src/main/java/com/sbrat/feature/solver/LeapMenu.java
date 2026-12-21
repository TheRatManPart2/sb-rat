package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.feature.party.PartyClasses;
import com.sbrat.util.SkyblockState;

import java.util.List;
import java.util.Locale;

/**
 * Spirit Leap / Infinileap menu ("Spirit Leap", "Teleport to Player"): each teammate's head shows their class
 * letter in the class color, and dead teammates are tinted red with "✖" so you don't leap to a ghost.
 */
public final class LeapMenu extends ContainerSolver {
	public LeapMenu() { super("Spirit Leap menu", "^(?:Spirit Leap|Teleport to Player)$"); }

	@Override public boolean enabled() { return SkyToolsConfig.get().solvers.leapOverlay; }

	/** Class color (ARGB) for "Mage" etc., gray if unknown. Public for the self-test. */
	public static int classColor(String cls) {
		return switch (cls) {
			case "Archer" -> 0xFFFF5555;
			case "Berserk" -> 0xFFFFAA00;
			case "Healer" -> 0xFFFF55FF;
			case "Mage" -> 0xFF55FFFF;
			case "Tank" -> 0xFF55FF55;
			default -> 0xFFAAAAAA;
		};
	}

	/** Whether the dungeon tab list shows this player as dead ("[42] Steve (DEAD)"). Public for the self-test. */
	public static boolean deadInTab(List<String> tab, String name) {
		for (String line : tab) {
			int i = line.indexOf(name);
			if (i < 0) continue;
			int end = i + name.length();
			// "Steve" must not match "Steve2": the name has to end there.
			if (end < line.length() && (Character.isLetterOrDigit(line.charAt(end)) || line.charAt(end) == '_')) continue;
			if (line.substring(end).contains("(DEAD)")) return true;
		}
		return false;
	}

	/** The player name on a leap head ("[MVP+] Steve" -> "Steve"). Public for the self-test. */
	public static String playerName(String headName) {
		String n = headName.trim();
		int space = n.lastIndexOf(' ');
		if (space >= 0) n = n.substring(space + 1);
		return n.matches("\\w{1,16}") ? n : "";
	}

	@Override
	public void draw(Board board, Overlay out) {
		List<String> tab = SkyblockState.tabLines();
		for (int i = 0; i < board.size(); i++) {
			Cell c = board.get(i);
			if (!path(c).equals("player_head")) continue;
			String name = playerName(c.name());
			if (name.isEmpty()) continue;
			boolean dead = deadInTab(tab, name)
					|| c.lore().stream().anyMatch(l -> l.toLowerCase(Locale.ROOT).contains("dead"));
			if (dead) {
				out.tint(i, 0x70FF5555);
				out.label(i, "✖", RED);
				continue;
			}
			String cls = PartyClasses.classOf(name);
			if (cls.isEmpty()) continue;
			int color = classColor(cls);
			out.mark(i, (color & 0x00FFFFFF) | 0x40000000);
			out.label(i, cls.substring(0, 1), color);
		}
	}
}
