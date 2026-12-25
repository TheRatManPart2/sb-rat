package com.sbrat.feature.solver;

import com.sbrat.config.SkyToolsConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Moonglade Beacon's "Tune Frequency" menu (Galatea). A pane slides along the top row with some color, speed and
 * note, and you set yours to match with three buttons. This reads the color, times how fast the pane moves, listens
 * to the note, and shows how many clicks each button needs. You still do every click yourself.
 *
 * <p>Slots, the color order, note pitches and speed timings are facts about the menu taken from Skyblocker (LGPL-3.0,
 * see THIRD_PARTY_NOTICES.md).
 */
public final class BeaconTuner extends ContainerSolver {
	private static final int TARGET_FROM = 10, TARGET_TO = 16;
	static final int COLOR = 46, SPEED = 48, PITCH = 50;
	/** Colors in the order the button goes through them. */
	static final List<String> COLORS = List.of("magenta", "light_blue", "yellow", "lime", "pink", "cyan", "purple",
			"blue", "brown", "green", "red", "white", "orange");
	private static final List<String> PITCHES = List.of("Low", "Normal", "High");
	private static final float[] PITCH_VALUES = {0.0952381f, 0.7936508f, 1.4920635f};
	private static final Pattern SPEED_LINE = Pattern.compile(": ([1-5])$");
	private static final Pattern PITCH_LINE = Pattern.compile("\\b(Low|Normal|High)$");
	/** This many notes in a row at your own pitch means the beacon's is the same. */
	static final int SAME_NOTES = 5;
	/** After you change the pitch, a note at the old one can still arrive. */
	private static final long SETTLE_MS = 1000;

	private static BeaconTuner current;

	private String targetColor = "";
	private int targetSlot = -1;
	private int ticksSinceMove;
	/** False until the pane has moved once: the first wait started before the menu opened. */
	private boolean sawMove;
	private final List<Integer> intervals = new ArrayList<>();
	private int yourPitch = -1;
	private int targetPitch = -1;
	private int sameNotes;
	private long ignoreNotesUntil;

	public BeaconTuner() {
		super("Moonglade Beacon", "^Tune Frequency$");
	}

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().foraging.beaconTuner;
	}

	@Override
	public void start() {
		current = this;
	}

	@Override
	public void reset() {
		forget();
		targetColor = "";
		yourPitch = -1;
		if (current == this) current = null;
	}

	/** Start measuring again (a new signal). */
	private void forget() {
		targetSlot = -1;
		ticksSinceMove = 0;
		sawMove = false;
		intervals.clear();
		targetPitch = -1;
		sameNotes = 0;
		ignoreNotesUntil = 0;
	}

	@Override
	public void tick(Board board) {
		ticksSinceMove++;
		yourPitch = pitchFrom(board.get(PITCH).lore());
		int slot = target(board);
		if (slot < 0) return;
		String color = color(board.get(slot));
		if (!color.equals(targetColor)) {
			forget();
			targetColor = color;
		}
		if (slot == targetSlot) return;
		if (targetSlot >= 0) {
			if (sawMove) {
				intervals.add(ticksSinceMove);
				if (intervals.size() > 3) intervals.removeFirst();
			}
			sawMove = true;
		}
		targetSlot = slot;
		ticksSinceMove = 0;
	}

	@Override
	public void clicked(int slot, int button, Board board) {
		if (slot != PITCH) return;
		sameNotes = 0;
		ignoreNotesUntil = System.currentTimeMillis() + SETTLE_MS;
	}

	/** A sound from the server (called on the game thread). */
	public static void onSound(String sound, float pitch) {
		BeaconTuner t = current;
		if (t != null && sound.equals("block.note_block.bass") && System.currentTimeMillis() >= t.ignoreNotesUntil) t.heard(pitch);
	}

	/** Both your note and the beacon's play, so one that isn't yours is the beacon's. Public for the self-test. */
	public void heard(float pitch) {
		int note = pitchIndex(pitch);
		if (targetPitch >= 0 || yourPitch < 0 || note < 0) return;
		if (note != yourPitch || ++sameNotes >= SAME_NOTES) targetPitch = note;
	}

	/** The slot the beacon's pane is in now, or -1. Black and gray panes are only the menu's background. */
	private static int target(Board board) {
		for (int i = TARGET_FROM; i <= TARGET_TO; i++) {
			Cell c = board.get(i);
			if (path(c).endsWith("_stained_glass_pane") && COLORS.contains(color(c))) return i;
		}
		return -1;
	}

	static int pitchIndex(float pitch) {
		for (int i = 0; i < PITCH_VALUES.length; i++) {
			if (Math.abs(pitch - PITCH_VALUES[i]) < 0.01f) return i;
		}
		return -1;
	}

	/** The lore with the line that normally holds the value first, then the rest in case Hypixel moves it. */
	private static List<String> startingAt(int line, List<String> lore) {
		if (line >= lore.size()) return lore;
		List<String> out = new ArrayList<>(lore);
		out.addFirst(out.remove(line));
		return out;
	}

	/** Your pitch (0 low, 1 normal, 2 high) from the button's lore, or -1. */
	static int pitchFrom(List<String> lore) {
		for (String line : startingAt(2, lore)) {
			Matcher m = PITCH_LINE.matcher(line.trim());
			if (m.find()) return PITCHES.indexOf(m.group(1));
		}
		return -1;
	}

	/** Your speed (1-5) from the button's lore, or 0. */
	static int speedFrom(List<String> lore) {
		for (String line : startingAt(3, lore)) {
			Matcher m = SPEED_LINE.matcher(line.trim());
			if (m.find()) return Integer.parseInt(m.group(1));
		}
		return 0;
	}

	/** The speed (1-5) of a pane that waits this many ticks between moves (about 50, 40, 30, 20 or 10), or 0. */
	static int speedOf(int ticks) {
		if (ticks < 6 || ticks > 70) return 0;
		return Math.clamp(6 - (ticks + 1) / 10, 1, 5);
	}

	/** The middle one of the last waits, so one laggy move doesn't change the answer. */
	static int typical(List<Integer> waits) {
		if (waits.isEmpty()) return 0;
		return waits.stream().sorted().toList().get(waits.size() / 2);
	}

	/** Clicks from one option to another in a loop of {@code size}: positive = left clicks, negative = right clicks. */
	static int clicks(int from, int to, int size) {
		int forward = Math.floorMod(to - from, size);
		return forward <= size - forward ? forward : forward - size;
	}

	@Override
	public void draw(Board board, Overlay out) {
		int slot = target(board);
		if (slot >= 0) targetColor = color(board.get(slot));
		int yours = COLORS.indexOf(color(board.get(COLOR)));
		if (yours < 0) return; // not tuning (yet)
		int target = COLORS.indexOf(targetColor);
		show(out, COLOR, target >= 0, yours, target, COLORS.size());
		int yourSpeed = speedFrom(board.get(SPEED).lore()), speed = speedOf(typical(intervals));
		show(out, SPEED, yourSpeed > 0 && speed > 0, yourSpeed, speed, 5);
		int pitch = pitchFrom(board.get(PITCH).lore());
		show(out, PITCH, pitch >= 0 && targetPitch >= 0, pitch, targetPitch, PITCHES.size());
	}

	private static void show(Overlay out, int slot, boolean known, int from, int to, int size) {
		if (!known) {
			out.label(slot, "?", AQUA);
			return;
		}
		int n = clicks(from, to, size);
		if (n == 0) out.mark(slot, 0x9055FF55);
		else out.label(slot, n > 0 ? "L" + n : "R" + -n, YELLOW);
	}
}
