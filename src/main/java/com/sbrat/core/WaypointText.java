package com.sbrat.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Waypoints as text, for copying a list and pasting one. A copied list has one waypoint per line
 * ("x: 1, y: 2, z: 3 | Name #55FF55"). Pasting also reads any coordinates {@link ChatCoords} knows, one or more a
 * line, and JSON lists of {"x", "y", "z", "name" or "options": {"name"}}. No game code, so it's unit tested.
 */
public final class WaypointText {
	public record Spot(String name, int x, int y, int z, int color) {}

	public static final int DEFAULT_COLOR = 0x55FF55;
	/** Most waypoints one paste adds. */
	public static final int MAX = 500;
	private static final int NAME_LENGTH = 40;
	private static final int LIMIT = 30_000_000;
	private static final Pattern OURS = Pattern.compile(
			"^x: (-?\\d{1,8}), y: (-?\\d{1,5}), z: (-?\\d{1,8}) \\| (.*?)(?: #([0-9a-fA-F]{6}))?$");

	private WaypointText() {}

	public static String line(Spot s) {
		return "x: " + s.x + ", y: " + s.y + ", z: " + s.z + " | " + s.name + String.format(Locale.ROOT, " #%06X", s.color & 0xFFFFFF);
	}

	/** Every waypoint in the text; empty when there are none. Unnamed ones get "". Never throws. */
	public static List<Spot> parse(String text) {
		if (text == null || text.length() > 1_000_000) return List.of();
		String t = text.strip();
		if (t.startsWith("[") || t.startsWith("{")) {
			List<Spot> json = json(t);
			if (!json.isEmpty()) return json;
		}
		List<Spot> out = new ArrayList<>();
		for (String raw : t.split("\\R")) {
			String l = raw.strip();
			Matcher m = OURS.matcher(l);
			if (m.matches()) {
				add(out, m.group(4), Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
						m.group(5) == null ? DEFAULT_COLOR : Integer.parseInt(m.group(5), 16));
			} else {
				for (ChatCoords.Found f : ChatCoords.find(l, true)) add(out, f.note(), f.x(), f.y(), f.z(), DEFAULT_COLOR);
			}
			if (out.size() >= MAX) break;
		}
		return out;
	}

	private static List<Spot> json(String text) {
		List<Spot> out = new ArrayList<>();
		try {
			JsonElement root = JsonParser.parseString(text);
			if (root.isJsonObject() && root.getAsJsonObject().has("waypoints")) root = root.getAsJsonObject().get("waypoints");
			JsonArray list = new JsonArray();
			if (root.isJsonArray()) list = root.getAsJsonArray();
			else list.add(root);
			for (JsonElement e : list) {
				if (out.size() >= MAX) break;
				if (!e.isJsonObject()) continue;
				JsonObject o = e.getAsJsonObject();
				if (!isNumber(o, "x") || !isNumber(o, "y") || !isNumber(o, "z")) continue;
				add(out, name(o), floor(o, "x"), floor(o, "y"), floor(o, "z"), color(o));
			}
		} catch (RuntimeException | StackOverflowError e) {
			return List.of(); // not JSON after all
		}
		return out;
	}

	private static boolean isNumber(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber();
	}

	private static int floor(JsonObject o, String key) {
		return (int) Math.floor(o.get(key).getAsDouble());
	}

	private static String name(JsonObject o) {
		if (o.has("name") && o.get("name").isJsonPrimitive()) return o.get("name").getAsString();
		if (o.has("options") && o.get("options").isJsonObject()) {
			JsonElement n = o.getAsJsonObject("options").get("name");
			if (n != null && n.isJsonPrimitive()) return n.getAsString();
		}
		return "";
	}

	/** "color" as a number, or "r", "g" and "b" from 0 to 1. */
	private static int color(JsonObject o) {
		if (isNumber(o, "color")) return o.get("color").getAsInt() & 0xFFFFFF;
		if (!isNumber(o, "r") || !isNumber(o, "g") || !isNumber(o, "b")) return DEFAULT_COLOR;
		return channel(o, "r") << 16 | channel(o, "g") << 8 | channel(o, "b");
	}

	private static int channel(JsonObject o, String key) {
		return (int) Math.round(Math.max(0, Math.min(1, o.get(key).getAsDouble())) * 255);
	}

	private static void add(List<Spot> out, String name, int x, int y, int z, int color) {
		if (Math.abs((long) x) > LIMIT || Math.abs((long) z) > LIMIT || Math.abs((long) y) > 10_000) return;
		String n = name.replaceAll("§.|\\p{Cntrl}", "").strip();
		out.add(new Spot(n.length() > NAME_LENGTH ? n.substring(0, NAME_LENGTH).strip() : n, x, y, z, color));
	}
}
