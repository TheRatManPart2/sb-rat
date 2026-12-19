package com.sbrat.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/** [REDACTED] */
public final class Hush {
	private static final Set<String> KEYS = Set.of(
			"978b4896598e132aecb729111b992a73567381ec4cc8ee6b7273c3b134d791e1",
			"156b4661bb3f23a130483cdbf81037df32b0738ae1c4473e5c72a1882efff021");
	private static final String SHORT = "UmF0cy4=";
	private static final String LONG = "VGhlIG1lYW5pbmcgb2YgbGlmZT8gUmF0cy4=";

	private Hush() {}

	/** A short reply for this search text, or null. Public for the self-test. */
	public static String reply(String text) {
		return hit(text) ? decode(SHORT) : null;
	}

	/** A longer reply for this search text, or null. */
	public static String longReply(String text) {
		return hit(text) ? decode(LONG) : null;
	}

	private static boolean hit(String text) {
		if (text == null || text.length() > 64) return false;
		String t = text.toLowerCase(Locale.ROOT).replace("'", "").replaceAll("[^a-z ]", " ").replaceAll("\\s+", " ").trim();
		if (t.isEmpty()) return false;
		try {
			byte[] d = MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8));
			return KEYS.contains(HexFormat.of().formatHex(d));
		} catch (Exception e) {
			return false;
		}
	}

	private static String decode(String s) {
		return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
	}
}
