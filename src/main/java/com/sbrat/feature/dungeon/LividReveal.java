package com.sbrat.feature.dungeon;

/**
 * Decides when the wool above the Livid arena can be trusted. It is red until the fight starts, whichever Livid is real,
 * and you are blinded while the real color is put in. So nothing counts before Livid speaks and that moment has passed.
 */
final class LividReveal {
	private static final String PLACEHOLDER = "red_wool";
	/** How long the wool must hold still after the fight starts: 2 seconds. */
	static final int SETTLE_TICKS = 40;

	private boolean inBoss;
	private boolean started;
	private boolean revealed;
	private int settle;
	private String lastWool = "";

	void reset() {
		inBoss = false;
		started = false;
		revealed = false;
		settle = 0;
		lastWool = "";
	}

	/** Any Livid's boss line: "[BOSS] Livid: ..." or "[BOSS] Hockey Livid: ...". */
	static boolean isLividLine(String plain) {
		if (!plain.startsWith("[BOSS] ")) return false;
		int colon = plain.indexOf(':');
		return colon > 0 && plain.substring(0, colon).endsWith(" Livid");
	}

	void onChat(String plain) {
		if (isLividLine(plain)) inBoss = true;
	}

	/** Call every tick with the arena wool. True once it shows the real Livid. */
	boolean tick(String wool, boolean blind) {
		if (revealed) return true;
		if (!inBoss) return false;
		// Not red also means it was already swapped, for when the blindness was missed (a rejoin).
		if (!started && !blind && wool.equals(PLACEHOLDER)) return false;
		if (!started || !wool.equals(lastWool)) {
			started = true;
			lastWool = wool;
			settle = 0;
			return false;
		}
		revealed = ++settle >= SETTLE_TICKS;
		return revealed;
	}
}
