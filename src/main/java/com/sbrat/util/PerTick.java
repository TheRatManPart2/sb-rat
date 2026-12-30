package com.sbrat.util;

import java.util.function.Supplier;

/** Something that's needed every frame but only changes every tick: worked out the first time it's asked for in a tick. */
public final class PerTick<T> {
	private final Supplier<T> source;
	private T value;
	private int at = -1;

	public PerTick(Supplier<T> source) {
		this.source = source;
	}

	public T get() {
		int now = ClientTicks.now();
		if (at != now) {
			value = source.get();
			at = now;
		}
		return value;
	}
}
