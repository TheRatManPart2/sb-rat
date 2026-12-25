package com.sbrat.data;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** Reads a response body, unpacking it if the server compressed it. */
final class HttpBody {
	private HttpBody() {}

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
