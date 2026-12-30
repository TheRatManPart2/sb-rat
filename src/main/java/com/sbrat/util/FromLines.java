package com.sbrat.util;

import java.util.List;
import java.util.function.Function;

/**
 * Something read from the tab list or the sidebar. Those are new lists twice a second and never change in between, so
 * it's only read again when it's given another list.
 */
public final class FromLines<T> {
	private final Function<List<String>, T> read;
	private List<String> from;
	private T value;

	public FromLines(Function<List<String>, T> read) {
		this.read = read;
	}

	public T of(List<String> lines) {
		if (from != lines) {
			value = read.apply(lines);
			from = lines; // last, so a list that couldn't be read is tried again
		}
		return value;
	}
}
