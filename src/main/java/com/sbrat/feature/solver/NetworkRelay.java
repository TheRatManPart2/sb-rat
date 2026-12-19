package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tia the Fairy's 9f™ Network Relay (the fairy puzzle you do in Fairy Armor for Abiphone contacts).
 * Each column has four tiles that play a sound when clicked, and you have to click them from lowest
 * pitch to highest. This listens to the sound the server plays right after you click a tile, remembers
 * its pitch, and numbers the tiles 1–4 once it has heard them. Bombs get a red box so you don't miss
 * one. It never clicks anything: you right-click each tile to listen and click them in order yourself.
 */
public final class NetworkRelay extends ContainerSolver {
	/** How long after a click a sound still counts as that tile's sound. */
	static final long LISTEN_MS = 750;

	private static NetworkRelay current;

	private final Map<Integer, Float> pitches = new HashMap<>();
	private int pending = -1;
	private long pendingAt;

	public NetworkRelay() {
		super("9f™ Network Relay", "^9f.*Network Relay.*$");
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().solvers.networkRelay;
	}

	@Override
	public void start() {
		current = this;
	}

	@Override
	public void reset() {
		pitches.clear();
		pending = -1;
		if (current == this) current = null;
	}

	/** A tile you still have to play: the active column's tiles are yellow panes. */
	static boolean isTile(Cell cell) {
		return isPane(cell, "yellow");
	}

	static boolean isBomb(Cell cell) {
		return path(cell).equals("tnt") || cell.name().toLowerCase(Locale.ROOT).contains("bomb");
	}

	@Override
	public void clicked(int slot, int button, Board board) {
		current = this;
		Cell cell = board.get(slot);
		if (!isTile(cell)) return;
		// Right-click is "listen"; a left-click only teaches us a tile we haven't heard yet.
		if (button == 1 || !pitches.containsKey(slot)) {
			pending = slot;
			pendingAt = System.currentTimeMillis();
		}
	}

	/** A sound from the server (called on the game thread). Ignores anything not right after a tile click. */
	public static void onSound(float pitch) {
		NetworkRelay r = current;
		if (r == null || r.pending < 0) return;
		if (System.currentTimeMillis() - r.pendingAt > LISTEN_MS) {
			r.pending = -1;
			return;
		}
		r.heard(r.pending, pitch);
	}

	/** Remember the pitch of a tile (public for the self-test). */
	public void heard(int slot, float pitch) {
		pitches.put(slot, pitch);
		if (pending == slot) pending = -1;
	}

	/** The tiles still to click, lowest pitch first (only ones we've heard). Public for the self-test. */
	public List<Integer> order(Board board) {
		List<Integer> heard = new ArrayList<>();
		for (int i = 0; i < board.size(); i++) {
			if (isTile(board.get(i)) && pitches.containsKey(i)) heard.add(i);
		}
		heard.sort(Comparator.comparingDouble(pitches::get));
		return heard;
	}

	@Override
	public void draw(Board board, Overlay out) {
		int tiles = 0;
		for (int i = 0; i < board.size(); i++) {
			Cell c = board.get(i);
			if (isBomb(c)) {
				out.mark(i, 0xC0FF2020);
				out.label(i, "!", RED);
			} else if (isTile(c)) {
				tiles++;
				if (!pitches.containsKey(i)) {
					out.tint(i, 0x4055FFFF);
					out.label(i, "?", AQUA);
				}
			}
		}
		List<Integer> order = order(board);
		boolean all = !order.isEmpty() && order.size() == tiles;
		for (int n = 0; n < order.size(); n++) {
			int slot = order.get(n);
			if (all && n == 0) out.mark(slot, 0xC055FF55);
			out.label(slot, Integer.toString(n + 1), all && n == 0 ? GREEN : YELLOW);
		}
	}
}
