package com.sbrat.util;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Retries an async step a few times, waiting longer each time, but only for errors that may go away. */
public final class Retry {
	private Retry() {}

	/**
	 * Runs {@code attempt}; if it fails with an error {@code retryable} accepts, waits {@code firstDelayMs}
	 * and tries again, doubling the wait each time, up to {@code maxAttempts} tries in all.
	 */
	public static <T> CompletableFuture<T> withBackoff(Supplier<CompletableFuture<T>> attempt, int maxAttempts, long firstDelayMs,
			Predicate<Throwable> retryable) {
		return run(attempt, 1, Math.max(1, maxAttempts), Math.max(0, firstDelayMs), retryable);
	}

	private static <T> CompletableFuture<T> run(Supplier<CompletableFuture<T>> attempt, int n, int max, long delayMs,
			Predicate<Throwable> retryable) {
		CompletableFuture<T> f;
		try {
			f = attempt.get();
		} catch (RuntimeException e) {
			f = CompletableFuture.failedFuture(e);
		}
		return f.handle((value, error) -> {
			if (error == null) return CompletableFuture.completedFuture(value);
			Throwable cause = unwrap(error);
			if (n >= max || !retryable.test(cause)) return CompletableFuture.<T>failedFuture(cause);
			return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(delayMs, TimeUnit.MILLISECONDS))
					.thenCompose(ignored -> run(attempt, n + 1, max, delayMs * 2, retryable));
		}).thenCompose(x -> x);
	}

	/** The real error inside CompletableFuture's wrappers. */
	public static Throwable unwrap(Throwable t) {
		Throwable cur = t;
		while ((cur instanceof CompletionException || cur instanceof ExecutionException) && cur.getCause() != null) cur = cur.getCause();
		return cur;
	}
}
