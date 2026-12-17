package com.sbrat.feature.safety;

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
 *   <li>a Discord webhook or Telegram bot address (how rats send what they stole) in the same jar as code
 *       that reads your Minecraft session token or another launcher's saved accounts.</li>
 * </ul>
 * Only compiled code (.class files) is searched, including mods bundled inside the jar. A rat that hides its
 * strings well can still slip past, so this is a safety net, not a guarantee.
 *
 * <p>Pure Java with no Minecraft or Fabric classes, so it can run before the game starts and be tested alone.
 * The signatures are stored shifted by one character, so SB-Rat's own jar doesn't contain them in plain text
 * (and other rat checkers don't mistake SB-Rat for a rat).
 */
public final class RatScan {
	/** Bumped whenever the signatures change, so jars cached as clean get scanned again. */
	public static final int VERSION = 1;

	private static final int MAX_ENTRY_BYTES = 16 * 1024 * 1024;
	private static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;
	private static final int MAX_DEPTH = 3;

	/** Where stolen data is sent. */
	private static final List<String> EXFIL = decodeAll("ejtdpse/dpn0bqj0xfcipplt", "ejtdpsebqq/dpn0bqj0xfcipplt", "bqj/ufmfhsbn/psh0cpu");
	/** Reading the Minecraft session (access) token: Mojang names (26.x), Fabric intermediary and old Forge names. */
	private static final List<String> SESSION = decodeAll("hfuBddfttUplfo", "nfuipe`2785", "gvod`259365`e", "gjfme`259369`d");
	/** Another class must also point at the session holder for "getAccessToken" to count as the session token. */
	private static final List<String> SESSION_CLASS = decodeAll("ofu0njofdsbgu0dmjfou0vtfs", "dmbtt`431", "ofu0njofdsbgu0vujm0tfttjpo");
	/** Other launchers' saved Microsoft accounts. */
	private static final List<String> ACCOUNTS = decodeAll("mvobsdmjfou0tfuujoht0hbnf0bddpvout/ktpo", "mbvodifs`bddpvout", "gfbuifs0bddpvout/ktpo", "fttfoujbm0njdsptpgu`bddpvout/ktpo", "qsjtnmbvodifs0bddpvout/ktpo", "nvmujnd0bddpvout/ktpo", "qpmznd0bddpvout/ktpo", "bumbvodifs0bddpvout/ktpo");
	/** Discord's / a browser's private storage (tokens). */
	private static final List<String> LOCAL_STORAGE = decodeAll("mpdbm!tupsbhf0mfwfmec");
	/** A browser's saved passwords and the key that unlocks them. */
	private static final List<String> BROWSER_PASSWORDS = decodeAll("mphjo!ebub", "fodszqufe`lfz");
	private static final String BROWSER_PROFILE = decode("vtfs!ebub");

	private RatScan() {}

	/** What a scan found: empty {@link #reasons} means nothing suspicious. */
	public record Result(List<String> reasons) {
		public boolean suspicious() {
			return !reasons.isEmpty();
		}
	}

	/** Scans a jar's bytes. Never throws for a broken jar: it just finds less. */
	public static Result scan(byte[] jar) {
		Found f = new Found();
		try {
			walk(new ByteArrayInputStream(jar), f, 0);
		} catch (IOException | RuntimeException ignored) {
			// unreadable or truncated jar: judge what was read
		}
		return new Result(f.verdict());
	}

	/** Scans a jar from a stream (e.g. a file). */
	public static Result scan(InputStream jar) {
		Found f = new Found();
		try {
			walk(jar, f, 0);
		} catch (IOException | RuntimeException ignored) {
			// as above
		}
		return new Result(f.verdict());
	}

	/** Checks the text of one class file (as Latin-1, so every byte is one char). Public for the self-test. */
	public static Result scanText(String classText) {
		Found f = new Found();
		f.add(classText);
		return new Result(f.verdict());
	}

	private static void walk(InputStream in, Found f, int depth) throws IOException {
		ZipInputStream zip = new ZipInputStream(in);
		ZipEntry e;
		while ((e = zip.getNextEntry()) != null) {
			if (f.total > MAX_TOTAL_BYTES) return;
			String name = e.getName().toLowerCase(Locale.ROOT);
			if (name.endsWith(".class")) {
				byte[] data = zip.readNBytes(MAX_ENTRY_BYTES);
				f.total += data.length;
				f.add(new String(data, StandardCharsets.ISO_8859_1));
			} else if (name.endsWith(".jar") && depth < MAX_DEPTH) {
				// A mod bundled inside this one (Fabric's jar-in-jar): rats hide in these too.
				byte[] data = zip.readNBytes(MAX_ENTRY_BYTES * 4);
				f.total += data.length;
				try {
					walk(new ByteArrayInputStream(data), f, depth + 1);
				} catch (IOException | RuntimeException ignored) {
					// a broken inner jar doesn't stop the outer scan
				}
			}
		}
	}

	/** Signals collected over a whole jar (a rat often splits the stealing and the sending across classes). */
	private static final class Found {
		long total;
		boolean exfil, session, sessionClass, accounts, localStorage, browserPasswords;

		void add(String raw) {
			String t = raw.toLowerCase(Locale.ROOT).replace('\\', '/');
			if (!exfil) exfil = any(t, EXFIL) || any(raw, ENCODED_EXFIL);
			// Method names are case-sensitive, so look for those in the raw text.
			if (!session) session = any(raw, SESSION);
			if (!sessionClass) sessionClass = any(t, SESSION_CLASS);
			if (!accounts) accounts = any(t, ACCOUNTS);
			if (!localStorage) localStorage = any(t, LOCAL_STORAGE);
			if (!browserPasswords) browserPasswords = t.contains(BROWSER_PROFILE) && any(t, BROWSER_PASSWORDS);
		}

		List<String> verdict() {
			Set<String> r = new LinkedHashSet<>();
			if (localStorage) r.add("reads Discord or browser private storage (where Discord tokens are kept)");
			if (browserPasswords) r.add("reads your browser's saved passwords");
			if (exfil && session && sessionClass) r.add("sends your Minecraft session token to a Discord webhook or Telegram bot");
			if (exfil && accounts) r.add("sends other launchers' saved Minecraft accounts to a Discord webhook or Telegram bot");
			return new ArrayList<>(r);
		}
	}

	/** Webhook and bot addresses as rats often hide them: base64 of "https://discord.com/api/webhooks" etc. */
	private static final List<String> ENCODED_EXFIL = encodedForms(EXFIL);

	private static List<String> encodedForms(List<String> plain) {
		List<String> out = new ArrayList<>();
		for (String p : plain) {
			String b64 = Base64.getEncoder().encodeToString(("https://" + p).getBytes(StandardCharsets.UTF_8));
			// Drop the last group: it depends on what follows the address.
			out.add(b64.substring(0, b64.length() - 4));
		}
		return out;
	}

	private static boolean any(String text, List<String> needles) {
		for (String n : needles) if (text.contains(n)) return true;
		return false;
	}

	private static List<String> decodeAll(String... shifted) {
		List<String> out = new ArrayList<>();
		for (String s : shifted) out.add(decode(s));
		return List.copyOf(out);
	}

	/** Undoes the one-character shift the signatures are stored with. */
	private static String decode(String shifted) {
		StringBuilder b = new StringBuilder(shifted.length());
		for (char c : shifted.toCharArray()) b.append((char) (c - 1));
		return b.toString();
	}
}
