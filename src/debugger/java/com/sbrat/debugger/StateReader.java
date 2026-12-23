package com.sbrat.debugger;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Reads what an SB-Rat feature currently remembers (its static fields) without changing anything. Fields are found
 * when it runs, so the debugger keeps working when a feature's code changes. A field that can't be read is skipped.
 */
public final class StateReader {
	private static final int MAX_ITEMS = 25, MAX_LENGTH = 600, MAX_DEPTH = 3;

	/** Turns game objects (items, text, positions) into short text; returns null for anything it doesn't know. */
	private final Function<Object, String> known;

	public StateReader(Function<Object, String> known) {
		this.known = known;
	}

	/** Field name to value, in the order they're declared. Constants are left out. */
	public Map<String, String> read(Class<?> type) {
		Map<String, String> out = new LinkedHashMap<>();
		for (Field f : type.getDeclaredFields()) {
			if (!Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
			boolean fixed = Modifier.isFinal(f.getModifiers());
			if (fixed && (f.getType().isPrimitive() || f.getType() == String.class)) continue;
			try {
				f.setAccessible(true);
				Object value = f.get(null);
				if (fixed && !changes(value)) continue;
				out.put(f.getName(), show(value));
			} catch (ReflectiveOperationException | RuntimeException e) {
				out.put(f.getName(), "(couldn't read: " + e.getClass().getSimpleName() + ")");
			}
		}
		return out;
	}

	/** Whether the contents of a constant can change: a list or map that isn't one of Java's fixed ones, or our own object. */
	private static boolean changes(Object value) {
		if (value == null) return false;
		if (value instanceof Collection<?> || value instanceof Map<?, ?>) {
			return !value.getClass().getName().startsWith("java.util.ImmutableCollections");
		}
		return value.getClass().getName().startsWith("com.sbrat.") && !value.getClass().isSynthetic() && !value.getClass().isEnum();
	}

	public String show(Object value) {
		String s = show(value, 0);
		return s.length() > MAX_LENGTH ? s.substring(0, MAX_LENGTH) + "... (cut)" : s;
	}

	private String show(Object v, int depth) {
		if (v == null) return "null";
		if (v instanceof Double || v instanceof Float) return number(((Number) v).doubleValue());
		if (v instanceof Number || v instanceof Boolean || v instanceof Character || v instanceof Enum<?>) return v.toString();
		if (v instanceof CharSequence) return "\"" + v + "\"";
		String text = known.apply(v);
		if (text != null) return text;
		if (depth >= MAX_DEPTH) return v.getClass().getSimpleName();
		if (v instanceof Map<?, ?> m) {
			StringBuilder sb = new StringBuilder(m.size() + " {");
			int n = 0;
			for (Map.Entry<?, ?> e : m.entrySet()) {
				if (n > 0) sb.append(", ");
				if (n++ == MAX_ITEMS || sb.length() > MAX_LENGTH) {
					sb.append("...");
					break;
				}
				sb.append(show(e.getKey(), depth + 1)).append(" = ").append(show(e.getValue(), depth + 1));
			}
			return sb.append('}').toString();
		}
		if (v instanceof Collection<?> c) return list(c, c.size(), depth);
		if (v.getClass().isArray()) {
			int size = Array.getLength(v);
			java.util.List<Object> first = new java.util.ArrayList<>();
			for (int i = 0; i < Math.min(size, MAX_ITEMS + 1); i++) first.add(Array.get(v, i));
			return list(first, size, depth);
		}
		if (v.getClass().getName().startsWith("com.sbrat.") && !v.getClass().isSynthetic()) return object(v, depth);
		return v.getClass().getSimpleName();
	}

	private String list(Collection<?> c, int size, int depth) {
		StringBuilder sb = new StringBuilder(size + " [");
		int n = 0;
		for (Object o : c) {
			if (n > 0) sb.append(", ");
			if (n++ == MAX_ITEMS || sb.length() > MAX_LENGTH) {
				sb.append("...");
				break;
			}
			sb.append(show(o, depth + 1));
		}
		return sb.append(']').toString();
	}

	private String object(Object v, int depth) {
		StringBuilder sb = new StringBuilder(v.getClass().getSimpleName()).append('(');
		boolean first = true;
		for (Field f : v.getClass().getDeclaredFields()) {
			if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
			try {
				f.setAccessible(true);
				String s = show(f.get(v), depth + 1);
				if (!first) sb.append(", ");
				first = false;
				sb.append(f.getName()).append('=').append(s);
			} catch (ReflectiveOperationException | RuntimeException ignored) {
				// this field can't be read: show the others
			}
			if (sb.length() > MAX_LENGTH) break;
		}
		return sb.append(')').toString();
	}

	/** Up to three decimals, without the trailing zeros. */
	static String number(double d) {
		if (!Double.isFinite(d)) return String.valueOf(d);
		if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
		return String.format(Locale.ROOT, "%.3f", d);
	}
}
