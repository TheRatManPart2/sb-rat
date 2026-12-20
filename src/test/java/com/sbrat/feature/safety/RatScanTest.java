package com.sbrat.feature.safety;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class RatScanTest {
	private static final RatScan.Signatures SIGS = RatScan.Signatures.parse("""
			{"version": 3, "exfil": ["example.invalid/hook"], "session": ["readSessionToken"],
			 "sessionClass": ["example/SessionHolder"], "accounts": ["otherlauncher/accounts.json"],
			 "localStorage": ["private-storage"], "browserProfile": ["browser-profile"],
			 "browserPasswords": ["saved-passwords"]}
			""");

	@Test
	void theRepositorysSignatureFileIsValid() throws Exception {
		RatScan.Signatures real = RatScan.Signatures.parse(Files.readString(Path.of("data/rat-signatures.json")));
		assertTrue(real.version() >= 1);
		assertFalse(real.exfil().isEmpty());
		assertFalse(real.session().isEmpty());
	}

	@Test
	void needsStealingAndSendingTogether() {
		String address = "https://example.invalid/hook/1/abc";
		String token = "example/SessionHolder readSessionToken";
		assertTrue(RatScan.scanText(address + " " + token, SIGS).suspicious());
		assertFalse(RatScan.scanText(address, SIGS).suspicious());
		assertFalse(RatScan.scanText(token, SIGS).suspicious());
		assertTrue(RatScan.scanText(address + " OtherLauncher\\accounts.json", SIGS).suspicious());
	}

	@Test
	void findsBase64HiddenAddresses() {
		String encoded = java.util.Base64.getEncoder().encodeToString("https://example.invalid/hook/1/abc".getBytes(StandardCharsets.UTF_8));
		assertTrue(RatScan.scanText(encoded + " example/SessionHolder readSessionToken", SIGS).suspicious());
	}

	@Test
	void browserPasswordsNeedTheProfileFolder() {
		assertFalse(RatScan.scanText("saved-passwords", SIGS).suspicious());
		assertTrue(RatScan.scanText("Browser-Profile/Saved-Passwords", SIGS).suspicious());
	}

	@Test
	void scansClassesInsideNestedJars() throws Exception {
		byte[] inner = jar("Rat.class", "private-storage");
		byte[] outer = jarBytes("META-INF/jars/inner.jar", inner);
		assertTrue(RatScan.scan(outer, SIGS).suspicious());
		assertFalse(RatScan.scan(jar("Fine.class", "hello"), SIGS).suspicious());
		assertFalse(RatScan.scan(new byte[]{1, 2, 3}, SIGS).suspicious());
	}

	@Test
	void refusesBrokenSignatureFiles() {
		assertThrows(IllegalArgumentException.class, () -> RatScan.Signatures.parse(
				"{\"version\":1,\"exfil\":[\"abc\"],\"session\":[\"readSessionToken\"]}"));
		assertThrows(IllegalArgumentException.class, () -> RatScan.Signatures.parse(
				"{\"version\":1,\"exfil\":[],\"session\":[]}"));
	}

	private static byte[] jar(String name, String content) throws Exception {
		return jarBytes(name, content.getBytes(StandardCharsets.ISO_8859_1));
	}

	private static byte[] jarBytes(String name, byte[] content) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry(name));
			zip.write(content);
			zip.closeEntry();
		}
		return out.toByteArray();
	}
}
