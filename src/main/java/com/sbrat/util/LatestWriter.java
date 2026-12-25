package com.sbrat.util;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Hands text to a slow writer (a file on disk) on a background thread. Only the newest text matters: if several
 * arrive while one is being written, just the last of them is written next.
 */
public final class LatestWriter {
	private final Consumer<String> writer;
	private final ExecutorService thread;
	private String waiting;
	private boolean busy;

	/** {@code writer} must handle its own errors. */
	public LatestWriter(String threadName, Consumer<String> writer) {
		this.writer = writer;
		this.thread = Executors.newSingleThreadExecutor(r -> {
			Thread t = new Thread(r, threadName);
			t.setDaemon(true);
			return t;
		});
	}

	/** Queues {@code text}, replacing any text still waiting. Returns right away. */
	public synchronized void write(String text) {
		waiting = text;
		if (busy) return;
		busy = true;
		thread.execute(this::drain);
	}

	private void drain() {
		while (true) {
			String next;
			synchronized (this) {
				next = waiting;
				waiting = null;
				if (next == null) {
					busy = false;
					notifyAll();
					return;
				}
			}
			try {
				writer.accept(next);
			} catch (RuntimeException e) {
				// The writer reports its own errors; whatever happens, later text must still get written.
			}
		}
	}

	/** Waits until everything queued so far is written. False if that took longer than {@code timeoutMs}. */
	public synchronized boolean flush(long timeoutMs) {
		long end = System.nanoTime() + timeoutMs * 1_000_000L;
		while (busy) {
			long left = (end - System.nanoTime()) / 1_000_000L;
			if (left <= 0) return false;
			try {
				wait(left);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		return true;
	}
}
