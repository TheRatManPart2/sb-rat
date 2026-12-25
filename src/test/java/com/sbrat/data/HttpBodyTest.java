package com.sbrat.data;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class HttpBodyTest {
	private static byte[] gzip(byte[] data) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
			gz.write(data);
		}
		return out.toByteArray();
	}

	@Test
	void readsPlainAndCompressed() throws IOException {
		byte[] text = "{\"products\":{}}".getBytes(StandardCharsets.UTF_8);
		assertArrayEquals(text, HttpBody.read(new ByteArrayInputStream(text), null, 100, "host"));
		assertArrayEquals(text, HttpBody.read(new ByteArrayInputStream(text), "identity", 100, "host"));
		assertArrayEquals(text, HttpBody.read(new ByteArrayInputStream(gzip(text)), "GZIP", 100, "host"));
	}

	@Test
	void limitCountsUnpackedBytes() throws IOException {
		byte[] zeros = new byte[1_000_000];
		byte[] packed = gzip(zeros);
		assertTrue(packed.length < 10_000);
		assertThrows(IllegalStateException.class, () -> HttpBody.read(new ByteArrayInputStream(packed), "gzip", 10_000, "host"));
		assertEquals(zeros.length, HttpBody.read(new ByteArrayInputStream(packed), "gzip", zeros.length, "host").length);
	}
}
