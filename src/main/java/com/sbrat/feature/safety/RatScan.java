package com.sbrat.feature.safety;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Looks inside a mod jar for the tell-tale code of a "rat": a mod that steals your Minecraft session token,
 * your Discord token, saved browser passwords or other launchers' logins, and sends them to its author.
 *
 * <p>It only flags what known rats do and normal mods never do, so it shouldn't cry wolf:
 * <ul>
 *   <li>reading Discord's or a browser's private storage (where Discord tokens and saved passwords live);</li>
 *   <li>reading a browser's saved-password database or its encryption key;</li>
 *   <li>a chat webhook or bot address (how rats send what they stole) in the same jar as code that reads your
 *       Minecraft session token or another launcher's saved accounts.</li>
 * </ul>
 * Only compiled code (.class files) is searched, including mods bundled inside the jar. A rat that hides its
 * strings well can still slip past, so this is a safety net, not a guarantee.
 *
 * <p>The strings it looks for are not in SB-Rat's jar: they live in plain text in {@code data/rat-signatures.json}
 * in SB-Rat's GitHub repository, which {@link RatSignatures} downloads and caches (like antivirus definitions).
 * Anyone can read that file to see exactly what is checked.
 *
 * <p>Pure Java plus Gson, with no Minecraft classes, so it can run before the game starts and be tested alone.
 */
public final class RatScan {
	private static final int MAX_ENTRY_BYTES = 16 * 1024 * 1024;
	private static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;
	private static final int MAX_DEPTH = 3;
	/** Shorter entries would match normal mods, so a signature file containing one is refused. */
	static final int MIN_SIGNATURE_LENGTH = 6;

	private RatScan() {}

	/**
	 * The strings to look for, as listed in {@code data/rat-signatures.json}.
	 *
	 * @param version          bumped in the file whenever it changes, so jars remembered as clean get scanned again
	 * @param exfil            where stolen data is sent (webhook / bot addresses)
	 * @param session          names of the code that reads the Minecraft session (access) token
	 * @param sessionClass     the class holding the session; must also appear for {@code session} to count
	 * @param accounts         other launchers' saved-account files
	 * @param localStorage     Discord's / a browser's private storage (tokens)
	 * @param browserProfile   a browser's profile folder; must also appear for {@code browserPasswords} to count
	 * @param browserPasswords a browser's saved passwords and the key that unlocks them
	 */
	public record Signatures(int version, List<String> exfil, List<String> session, List<String> sessionClass,
			List<String> accounts, List<String> localStorage, List<String> browserProfile, List<String> browserPasswords) {

		/** Reads a signature file. Throws for anything malformed, empty or with a too-short entry. */
		public static Signatures parse(String json) {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			Signatures s = new Signatures(o.get("version").getAsInt(),
					list(o, "exfil", true), list(o, "session", false), list(o, "sessionClass", true),
					list(o, "accounts", true), list(o, "localStorage", true), list(o, "browserProfile", true),
					list(o, "browserPasswords", true));
			if (s.exfil.isEmpty() || s.session.isEmpty()) throw new IllegalArgumentException("Signature file is missing entries");
			return s;
		}

		private static List<String> list(JsonObject o, String key, boolean lowercase) {
			JsonArray a = o.getAsJsonArray(key);
			List<String> out = new ArrayList<>();
			if (a == null) return out;
			for (JsonElement e : a) {
				String v = e.getAsString();
				if (v.length() < MIN_SIGNATURE_LENGTH) throw new IllegalArgumentException("Signature too short: " + v);
				out.add(lowercase ? v.toLowerCase(Locale.ROOT) : v);
			}
			return List.copyOf(out);
		}
	}

	/** What a scan found: empty {@link #reasons} means nothing suspicious. */
	public record Result(List<String> reasons) {
		public boolean suspicious() {
			return !reasons.isEmpty();
		}
	}

	/** Scans a jar's bytes. Never throws for a broken jar: it just finds less. */
	public static Result scan(byte[] jar, Signatures signatures) {
		return scan(new ByteArrayInputStream(jar), signatures);
	}

	/** Scans a jar from a stream (e.g. a file). Never throws for a broken jar. */
	public static Result scan(InputStream jar, Signatures signatures) {
		Found found = new Found(signatures);
		try {
			walk(jar, found, 0);
		} catch (IOException | RuntimeException ignored) {
			// unreadable or truncated jar: judge what was read
		}
		return new Result(found.verdict());
	}

	/** Checks the text of one class file (as Latin-1, so every byte is one char). Public for the self-test. */
	public static Result scanText(String classText, Signatures signatures) {
		Found found = new Found(signatures);
		found.add(classText);
		return new Result(found.verdict());
	}

	private static void walk(InputStream in, Found found, int depth) throws IOException {
		ZipInputStream zip = new ZipInputStream(in);
		ZipEntry entry;
		while ((entry = zip.getNextEntry()) != null) {
			if (found.totalBytes > MAX_TOTAL_BYTES) return;
			String name = entry.getName().toLowerCase(Locale.ROOT);
			if (name.endsWith(".class")) {
				byte[] data = zip.readNBytes(MAX_ENTRY_BYTES);
				found.totalBytes += data.length;
				found.add(new String(data, StandardCharsets.ISO_8859_1));
			} else if (name.endsWith(".jar") && depth < MAX_DEPTH) {
				// A mod bundled inside this one (Fabric's jar-in-jar): rats hide in these too.
				byte[] data = zip.readNBytes(MAX_ENTRY_BYTES * 4);
				found.totalBytes += data.length;
				try {
					walk(new ByteArrayInputStream(data), found, depth + 1);
				} catch (IOException | RuntimeException ignored) {
					// a broken inner jar doesn't stop the outer scan
				}
			}
		}
	}

	/** Signals collected over a whole jar (a rat often splits the stealing and the sending across classes). */
	private static final class Found {
		final Signatures sig;
		/** Webhook and bot addresses as rats often hide them: Base64 of "https://discord.com/api/webhooks" etc. */
		final List<String> base64Exfil;
		long totalBytes;
		boolean exfil, session, sessionClass, accounts, localStorage, browserPasswords;

		Found(Signatures sig) {
			this.sig = sig;
			this.base64Exfil = base64Forms(sig.exfil());
		}

		void add(String classText) {
			String lower = classText.toLowerCase(Locale.ROOT).replace('\\', '/');
			if (!exfil) exfil = containsAny(lower, sig.exfil()) || containsAny(classText, base64Exfil);
			// Method names are case-sensitive, so look for those in the original text.
			if (!session) session = containsAny(classText, sig.session());
			if (!sessionClass) sessionClass = containsAny(lower, sig.sessionClass());
			if (!accounts) accounts = containsAny(lower, sig.accounts());
			if (!localStorage) localStorage = containsAny(lower, sig.localStorage());
			if (!browserPasswords) browserPasswords = containsAny(lower, sig.browserProfile()) && containsAny(lower, sig.browserPasswords());
		}

		List<String> verdict() {
			Set<String> reasons = new LinkedHashSet<>();
			if (localStorage) reasons.add("reads Discord or browser private storage (where Discord tokens are kept)");
			if (browserPasswords) reasons.add("reads your browser's saved passwords");
			if (exfil && session && sessionClass) reasons.add("reads your Minecraft session token and contains an address to send it to");
			if (exfil && accounts) reasons.add("reads other launchers' saved Minecraft accounts and contains an address to send them to");
			return new ArrayList<>(reasons);
		}
	}

	private static List<String> base64Forms(List<String> addresses) {
		List<String> out = new ArrayList<>();
		for (String address : addresses) {
			String encoded = Base64.getEncoder().encodeToString(("https://" + address).getBytes(StandardCharsets.UTF_8));
			// Drop the last group: it depends on what follows the address.
			out.add(encoded.substring(0, encoded.length() - 4));
		}
		return out;
	}

	private static boolean containsAny(String text, List<String> needles) {
		for (String needle : needles) if (text.contains(needle)) return true;
		return false;
	}
}
