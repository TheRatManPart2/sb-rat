package com.sbrat.debugger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Keeps the newest entries up to a limit and drops the oldest, so recording can stay on without using more memory. */
public final class Ring<T> {
	private final ArrayDeque<T> entries = new ArrayDeque<>();
	private final int limit;

	public Ring(int limit) {
		this.limit = limit;
	}

	public void add(T entry) {
		if (entries.size() >= limit) entries.removeFirst();
		entries.addLast(entry);
	}

	public int size() {
		return entries.size();
	}

	public void clear() {
		entries.clear();
	}

	/** A copy, oldest first. */
	public List<T> copy() {
		return new ArrayList<>(entries);
	}
}
