package com.sbrat.data;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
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
	void aServerThatGoesQuietIsCutOff() throws Exception {
		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress()); HttpClient client = HttpClient.newHttpClient()) {
			Thread.ofVirtual().start(() -> {
				try {
					var socket = server.accept(); // answers, sends 2 of 100 bytes, then nothing
					socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\n{}".getBytes(StandardCharsets.UTF_8));
					socket.getOutputStream().flush();
				} catch (IOException ignored) {
					// the test is over
				}
			});
			var answer = client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getLocalPort())).build(),
					HttpResponse.BodyHandlers.ofInputStream());
			assertTimeoutPreemptively(Duration.ofSeconds(20), () -> assertThrows(IOException.class,
					() -> HttpBody.read(HttpBody.limited(answer.body(), 1), null, 1000, "host")));
			client.shutdownNow();
		}
		byte[] quick = {1, 2, 3};
		assertArrayEquals(quick, HttpBody.read(HttpBody.limited(new ByteArrayInputStream(quick), 60), null, 100, "host"));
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
