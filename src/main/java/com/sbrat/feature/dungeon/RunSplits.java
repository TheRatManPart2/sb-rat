package com.sbrat.feature.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * One dungeon run cut into parts (blood, boss entry, each boss phase), going by chat lines. Knows nothing about the
 * screen or the clock: it's handed each line with the time it came in. Public for the self-test.
 */
public final class RunSplits {
	static final String START = "[NPC] Mort: Here, I found this map when I first entered the dungeon.";
	private static final Pattern DEFEATED = Pattern.compile("^☠ Defeated .+ in (?:\\d+h ?)?(?:\\d+m ?)?\\d+s\\b.*");
	/** Best times also keep the whole run, under this name. */
	public static final String TOTAL = "Total";

	/** A part of the run and the chat line that ends it. */
	private record Part(String name, Predicate<String> ends) {}

	/** A part that's over. {@code time} is -1 if its start or end was missed; {@code before} is the old best, -1 if none. */
	public record Done(String name, long time, long before) {
		boolean isBest() {
			return time >= 0 && (before < 0 || time < before);
		}
	}

	private List<Part> parts = List.of();
	private final List<Done> done = new ArrayList<>();
	private Map<String, Long> bests = Map.of();
	private String floor = "";
	private long startedAt = -1, partSince = -1, endedAt = -1;
	private Done total;

	private static Predicate<String> says(String start) {
		return line -> line.startsWith("[BOSS] " + start);
	}

	/** The parts of a floor, in order. The last one ends with the "Defeated" line. */
	private static List<Part> partsOf(String floor) {
		List<Part> out = new ArrayList<>();
		out.add(new Part("Blood open", line -> line.equals("The BLOOD DOOR has been opened!") || line.startsWith("[BOSS] The Watcher:")));
		if (floor.equals("E")) {
			out.add(new Part("Watcher", DEFEATED.asMatchPredicate()));
			return out;
		}
		out.add(new Part("Blood clear", says("The Watcher: You have proven yourself.")));
		String last = "";
		switch (floor.isEmpty() ? '?' : floor.charAt(floor.length() - 1)) {
			case '1' -> {
				out.add(new Part("Boss entry", says("Bonzo:")));
				out.add(new Part("Bonzo 1", says("Bonzo: Oh I'm dead!")));
				last = "Bonzo 2";
			}
			case '2' -> {
				out.add(new Part("Boss entry", says("Scarf:")));
				out.add(new Part("Undeads", says("Scarf: Did you forget?")));
				last = "Scarf";
			}
			case '3' -> {
				out.add(new Part("Boss entry", says("The Professor:")));
				out.add(new Part("Guardians", says(FireFreeze.LINE)));
				out.add(new Part("Professor", says("The Professor: I see. You have forced me")));
				last = "Guardian form";
			}
			case '4' -> {
				out.add(new Part("Boss entry", says("Thorn:")));
				last = "Thorn";
			}
			case '5' -> {
				out.add(new Part("Boss entry", LividReveal::isLividLine));
				last = "Livid";
			}
			case '6' -> {
				out.add(new Part("Boss entry", says("Sadan:")));
				out.add(new Part("Terracottas", says("Sadan: ENOUGH!")));
				out.add(new Part("Giants", says("Sadan: You did it.")));
				last = "Sadan";
			}
			case '7' -> {
				out.add(new Part("Boss entry", says("Maxor:")));
				out.add(new Part("Maxor", says("Storm:")));
				out.add(new Part("Storm", says("Goldor:")));
				out.add(new Part("Terminals", line -> line.equals("The Core entrance is opening!")));
				out.add(new Part("Goldor", says("Necron:")));
				last = "Necron";
				if (floor.startsWith("M")) {
					out.add(new Part("Necron", line -> line.startsWith("[BOSS] Necron: All this, for nothing") || line.startsWith("[BOSS] Wither King:")));
					last = "Dragons";
				}
			}
			default -> {
				return List.of();
			}
		}
		out.add(new Part(last, DEFEATED.asMatchPredicate()));
		return out;
	}

	/** The names of a floor's parts, in order; empty for a floor there's no such thing as. */
	public static List<String> names(String floor) {
		return partsOf(floor).stream().map(Part::name).toList();
	}

	public void reset() {
		parts = List.of();
		done.clear();
		floor = "";
		startedAt = partSince = endedAt = -1;
		total = null;
	}

	/**
	 * Reads one chat line. {@code floor} is the floor you're on if known, {@code best} that floor's best times, which are
	 * improved right here. True if a part just ended.
	 */
	public boolean onLine(String line, String floor, Map<String, Long> best, long now) {
		if (startedAt < 0) {
			if (line.equals(START)) startedAt = partSince = now;
			return false;
		}
		if (endedAt >= 0) return false;
		if (parts.isEmpty() && !floor.isEmpty()) {
			this.floor = floor;
			parts = partsOf(floor);
		}
		bests = best;
		for (int i = done.size(); i < parts.size(); i++) {
			if (!parts.get(i).ends.test(line)) continue;
			// a line in between never came: those parts have no time, and neither has this one, since its start is unknown
			while (done.size() < i) {
				done.add(new Done(parts.get(done.size()).name, -1, -1));
				partSince = -1;
			}
			done.add(finish(parts.get(i).name, partSince < 0 ? -1 : now - partSince));
			partSince = now;
			if (i == parts.size() - 1) {
				endedAt = now;
				total = finish(TOTAL, now - startedAt);
			}
			return true;
		}
		if (!line.contains(": ") && line.contains("> EXTRA STATS <")) endedAt = now; // the run ended without a win
		return false;
	}

	private Done finish(String name, long time) {
		Done d = new Done(name, time, bests.getOrDefault(name, -1L));
		if (d.isBest()) bests.put(name, time);
		return d;
	}

	public boolean started() { return startedAt >= 0; }
	/** Over, won or not. */
	public boolean over() { return endedAt >= 0; }
	/** The whole run's time once it's won, else null. */
	public Done total() { return total; }
	public String floor() { return floor; }
	public List<Done> done() { return done; }

	public long elapsed(long now) {
		return (endedAt >= 0 ? endedAt : now) - startedAt;
	}

	/** The part you're in now, or "" before the floor is known and once the run is over. */
	public String current() {
		return over() || done.size() >= parts.size() ? "" : parts.get(done.size()).name;
	}

	public long currentTime(long now) {
		return partSince < 0 ? 0 : now - partSince;
	}

	/** "42.3s", "5:21" or "1:02:03". */
	public static String time(long ms) {
		if (ms < 60_000) return ms / 1000 + "." + ms % 1000 / 100 + "s";
		return clock(ms);
	}

	/** "0:42", "5:21" or "1:02:03". */
	static String clock(long ms) {
		long s = ms / 1000;
		String end = two(s % 60);
		return s < 3600 ? s / 60 + ":" + end : s / 3600 + ":" + two(s / 60 % 60) + ":" + end;
	}

	private static String two(long n) {
		return n < 10 ? "0" + n : String.valueOf(n);
	}

	/** How much slower (+) or faster (-) than before: "-3.2s", "+1:04". */
	public static String difference(long ms) {
		return (ms < 0 ? "-" : "+") + time(Math.abs(ms));
	}
}
