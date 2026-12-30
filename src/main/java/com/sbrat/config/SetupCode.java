package com.sbrat.config;

import com.sbrat.config.SkyToolsConfig.HudPos;
import com.sbrat.config.SkyToolsConfig.HudPreset;
import com.sbrat.core.HudPlace;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Your HUD layout and theme as one line of plain text to paste to a friend:
 * {@code SBR1;theme=Ocean;font=Minecraft;bg=1;smart=1;on=clock,pet;off=mayor;at=pet,L4,T120,100;in=DUNGEONS;hide=pet}.
 * It's readable on purpose, so anyone can see it holds nothing private. Reading one never trusts it: unknown boxes
 * and parts are skipped and numbers are kept in range. Knows nothing about the running game.
 */
public final class SetupCode {
	private static final String START = "SBR1;";
	private static final int LONGEST = 16_000;

	public String theme = "", font = "";
	public boolean backgrounds = true, smartPresets = true;
	/** Box id -> turned on. Boxes that aren't in here (from a newer or older version) are left as they are. */
	public final Map<String, Boolean> boxes = new TreeMap<>();
	public final Map<String, HudPos> positions = new TreeMap<>();
	public final Map<String, Float> scales = new TreeMap<>();
	public final Map<String, HudPreset> presets = new TreeMap<>();

	public String write() {
		StringBuilder out = new StringBuilder(START);
		out.append("theme=").append(safe(theme)).append(";font=").append(safe(font));
		out.append(";bg=").append(backgrounds ? 1 : 0).append(";smart=").append(smartPresets ? 1 : 0);
		list(out, "on", boxes, true);
		list(out, "off", boxes, false);
		places(out, positions, scales);
		new TreeMap<>(presets).forEach((place, p) -> {
			out.append(";in=").append(place);
			list(out, "hide", p.hidden, true);
			list(out, "show", p.hidden, false);
			places(out, p.positions, p.scales);
		});
		return out.toString();
	}

	/** No spaces, so a code that got wrapped onto two lines still reads. */
	private static String safe(String name) {
		return name.replaceAll("[^A-Za-z0-9]", "");
	}

	/** Discord takes underscores for formatting and drops them, so ids are written with dots. */
	private static String id(String id) {
		return id.replace('_', '.');
	}

	private static void list(StringBuilder out, String key, Map<String, Boolean> from, boolean value) {
		List<String> ids = new ArrayList<>();
		new TreeMap<>(from).forEach((id, v) -> {
			if (v != null && v == value) ids.add(id(id));
		});
		if (!ids.isEmpty()) out.append(';').append(key).append('=').append(String.join(",", ids));
	}

	private static void places(StringBuilder out, Map<String, HudPos> positions, Map<String, Float> scales) {
		var ids = new java.util.TreeSet<>(positions.keySet());
		ids.addAll(scales.keySet());
		for (String id : ids) {
			HudPos p = positions.get(id);
			Float scale = scales.get(id);
			if (p != null && !p.anchored) p = null; // an old spot the HUD hasn't converted yet
			if (p == null && scale == null) continue;
			out.append(";at=").append(id(id)).append(',');
			if (p != null) out.append(p.right ? 'R' : 'L').append(p.x);
			out.append(',');
			if (p != null) out.append(p.bottom ? 'B' : 'T').append(p.y);
			if (scale != null) out.append(',').append(Math.round(scale * 100));
		}
	}

	/** Reads a code, or null if this isn't one. {@code known} says which box ids exist. */
	public static SetupCode read(String text, Predicate<String> known) {
		if (text == null || text.length() > LONGEST) return null;
		// quotes and backticks: people wrap codes in them
		String code = text.replaceAll("[\\s`\"]", "");
		if (!code.startsWith(START)) return null;
		SetupCode out = new SetupCode();
		HudPreset in = null;
		boolean skip = false;
		for (String part : code.substring(START.length()).split(";")) {
			int eq = part.indexOf('=');
			if (eq < 1) continue;
			String key = part.substring(0, eq), value = part.substring(eq + 1);
			if (key.equals("in")) {
				HudPlace place = place(value);
				skip = place == null;
				in = skip ? null : out.presets.computeIfAbsent(place.name(), k -> new HudPreset());
				continue;
			}
			if (skip) continue;
			switch (key) {
				case "theme" -> out.theme = value;
				case "font" -> out.font = value;
				case "bg" -> out.backgrounds = value.equals("1");
				case "smart" -> out.smartPresets = value.equals("1");
				case "on", "off" -> put(out.boxes, value, key.equals("on"), known);
				case "hide", "show" -> {
					if (in != null) put(in.hidden, value, key.equals("hide"), known);
				}
				case "at" -> at(value, in == null ? out.positions : in.positions, in == null ? out.scales : in.scales, known);
				default -> { } // from a newer version
			}
		}
		return out;
	}

	private static HudPlace place(String name) {
		for (HudPlace p : HudPlace.values()) if (p != HudPlace.EVERYWHERE && p.name().equals(name.toUpperCase(Locale.ROOT))) return p;
		return null;
	}

	private static void put(Map<String, Boolean> to, String ids, boolean value, Predicate<String> known) {
		for (String s : ids.split(",")) {
			String id = s.replace('.', '_');
			if (known.test(id)) to.put(id, value);
		}
	}

	private static void at(String value, Map<String, HudPos> positions, Map<String, Float> scales, Predicate<String> known) {
		String[] f = value.split(",", -1);
		String id = f[0].replace('.', '_');
		if (f.length < 3 || !known.test(id)) return;
		if (f[1].matches("[LR]\\d{1,5}") && f[2].matches("[TB]\\d{1,5}")) {
			HudPos p = new HudPos(Integer.parseInt(f[1].substring(1)), Integer.parseInt(f[2].substring(1)));
			p.right = f[1].charAt(0) == 'R';
			p.bottom = f[2].charAt(0) == 'B';
			p.anchored = true;
			positions.put(id, p);
		}
		if (f.length > 3 && f[3].matches("\\d{1,4}")) scales.put(id, Math.max(50, Math.min(200, Integer.parseInt(f[3]))) / 100f);
	}

	/** The name in {@code names} this code means, or {@code otherwise} if it isn't one of them. */
	public static String pick(String written, List<String> names, String otherwise) {
		for (String n : names) if (safe(n).equalsIgnoreCase(written)) return n;
		return otherwise;
	}
}
