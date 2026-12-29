package com.sbrat.data;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/** Reads a response body, unpacking it if the server compressed it. */
final class HttpBody {
	private HttpBody() {}

	/**
	 * A stream that's cut off after {@code seconds}. A request's own timeout ends once the answer starts, so a
	 * server that then goes quiet would keep the download (and every later one of its kind) waiting for good.
	 */
	static InputStream limited(InputStream in, int seconds) {
		AtomicBoolean late = new AtomicBoolean();
		CompletableFuture<Void> cut = CompletableFuture.runAsync(() -> {
			late.set(true);
			try {
				in.close();
			} catch (IOException ignored) {
				// it was over anyway
			}
		}, CompletableFuture.delayedExecutor(seconds, TimeUnit.SECONDS));
		return new FilterInputStream(in) {
			@Override
			public int read() throws IOException {
				int b = super.read();
				check();
				return b;
			}

			@Override
			public int read(byte[] to, int offset, int length) throws IOException {
				int n = super.read(to, offset, length);
				check();
				return n;
			}

			private void check() throws IOException {
				if (late.get()) throw new IOException("the download took too long");
			}

			@Override
			public void close() throws IOException {
				cut.cancel(false);
				super.close();
			}
		};
	}

	/**
	 * The whole body, unpacked if {@code encoding} (the content-encoding header, or null) is gzip. Stops with an
	 * error once the unpacked size passes {@code maxBytes}, so a tiny download can't unpack into something huge.
	 */
	static byte[] read(InputStream in, String encoding, int maxBytes, String host) throws IOException {
		boolean gzip = encoding != null && encoding.trim().equalsIgnoreCase("gzip");
		try (InputStream body = gzip ? new GZIPInputStream(in, 1 << 16) : in) {
			byte[] data = body.readNBytes(maxBytes + 1);
			if (data.length > maxBytes) throw new IllegalStateException("Response from " + host + " too large");
			return data;
		}
	}
}
