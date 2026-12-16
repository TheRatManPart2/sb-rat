package com.sbrat.feature.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.data.Http;
import com.sbrat.update.FinishUpdate;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs new SB-Rat releases automatically. A release is only installed if ALL of these hold:
 * <ol>
 *   <li>it's the latest non-draft, non-prerelease release of this exact repository, with a plain
 *       x.y.z version that's newer than the running one;</li>
 *   <li>it has been public for at least {@link #MIN_RELEASE_AGE_MS} (12 h) — a window to notice and pull a
 *       release that shouldn't be there before any player auto-installs it;</li>
 *   <li>the jar is downloaded over HTTPS from GitHub only (every redirect checked), and is under 48 MB;</li>
 *   <li>its SHA-256 matches the release's SHA256SUMS.txt and GitHub's own recorded digest;</li>
 *   <li>GitHub has a build-provenance attestation for that exact file in this repository — i.e. it was
 *       built by this repo's release workflow, not uploaded by hand;</li>
 *   <li>the jar really is SB-Rat (fabric.mod.json id "sbrat") with the version the release claims.</li>
 * </ol>
 * The verified jar is saved next to the current one as "sbrat-X.jar.sbrat-update" (Fabric ignores it) and
 * swapped in by {@link FinishUpdate} after the game closes. Players can turn this off in settings.
 */
public final class AutoUpdater {
	private static final String REPO = "TheRatManPart2/sb-rat";
	public static final long MIN_RELEASE_AGE_MS = 12 * 60 * 60 * 1000L;
	/** SB-Rat bundles Catharsis + Kotlin (~17 MB together), so allow room to grow. */
	private static final int MAX_JAR_BYTES = 48 * 1024 * 1024;
	private static final int MAX_SUMS_BYTES = 8 * 1024;
	private static final Pattern VERSION = Pattern.compile("^\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}$");
	private static final Pattern HEX64 = Pattern.compile("^[0-9a-f]{64}$");
	private static final Pattern MC_VERSION = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){1,2}$");

	/** Everything needed to fetch one release, after the release JSON has been checked. */
	public record Plan(String version, String jarName, URI jarUrl, URI sumsUrl, String githubDigest, long publishedAt) {}

	/** Why an update was not installed. {@code tooNew} = fine, just not old enough yet. */
	public static final class Refused extends RuntimeException {
		public final boolean tooNew;
		/** The release has no jar for the Minecraft version this copy runs on (support for it was dropped). */
		public final boolean noJarForMinecraft;

		Refused(String message, boolean tooNew) {
			this(message, tooNew, false);
		}

		Refused(String message, boolean tooNew, boolean noJarForMinecraft) {
			super(message);
			this.tooNew = tooNew;
			this.noJarForMinecraft = noJarForMinecraft;
		}
	}

	private static final AtomicBoolean busy = new AtomicBoolean();
	private static volatile boolean staged;
	private static volatile Path helperDir;
	/** Jars to swap in when the game closes: {old, pending, final} each (SB-Rat and/or libraries). */
	private static final List<Path[]> swaps = new java.util.concurrent.CopyOnWriteArrayList<>();

	private AutoUpdater() {}

	/**
	 * At startup: remove half-finished downloads from an earlier session, of SB-Rat or of a library (they're
	 * re-downloaded and re-checked).
	 */
	public static void init() {
		ownJar().ifPresent(jar -> {
			for (String glob : new String[]{"*" + FinishUpdate.PENDING_SUFFIX, "*" + FinishUpdate.PENDING_SUFFIX + ".part"}) {
				try (DirectoryStream<Path> ds = Files.newDirectoryStream(jar.getParent(), glob)) {
					for (Path p : ds) Files.deleteIfExists(p);
				} catch (IOException e) {
					SkyTools.LOGGER.debug("Could not clean old update files: {}", e.toString());
				}
			}
		});
	}

	/** Auto-update only works when SB-Rat runs from a jar in a mods folder (not in a dev environment). */
	public static boolean supported() {
		return ownJar().isPresent();
	}

	static Optional<Path> ownJar() {
		Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(SkyTools.MOD_ID);
		if (mod.isEmpty() || mod.get().getOrigin().getKind() != ModOrigin.Kind.PATH) return Optional.empty();
		List<Path> paths = mod.get().getOrigin().getPaths();
		if (paths.size() != 1) return Optional.empty();
		Path p = paths.get(0).toAbsolutePath();
		return Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")
				? Optional.of(p) : Optional.empty();
	}

	/** Called by {@link UpdateChecker} when GitHub reports a newer release. */
	public static void consider(JsonObject release, String currentVersion) {
		if (!SkyToolsConfig.get().misc.autoUpdate || staged || !supported() || !busy.compareAndSet(false, true)) return;
		Plan plan;
		try {
			plan = plan(release, currentVersion, targetMinecraft(), System.currentTimeMillis(), false);
		} catch (Refused r) {
			busy.set(false);
			if (r.tooNew) {
				Notify.chatLater(Component.literal("SB-Rat will install it for you " + r.getMessage() + ".").withStyle(ChatFormatting.GRAY));
			} else if (r.noJarForMinecraft) {
				Notify.chatLater(Component.literal("This SB-Rat update isn't built for Minecraft " + targetMinecraft()
								+ ", so it can't install itself. Update Minecraft to keep getting SB-Rat updates. ").withStyle(ChatFormatting.GOLD)
						.append(Component.literal("[Releases]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
								.withClickEvent(new ClickEvent.OpenUrl(URI.create("https://github.com/" + REPO + "/releases"))))));
			} else {
				SkyTools.LOGGER.warn("Auto-update skipped: {}", r.getMessage());
			}
			return;
		}
		Notify.chatLater(Component.literal("Downloading SB-Rat " + plan.version() + " and checking it's the real thing...").withStyle(ChatFormatting.GRAY));
		verify(plan)
				.thenAccept(jar -> stage(plan, jar))
				.exceptionally(e -> {
					Throwable cause = e.getCause() != null ? e.getCause() : e;
					SkyTools.LOGGER.warn("Auto-update of {} failed: {}", plan.version(), cause.toString());
					Notify.chatLater(Component.literal("Couldn't install the update this time (" + cause.getMessage()
									+ "), so nothing was changed. You can grab it yourself here: ").withStyle(ChatFormatting.RED)
							.append(Component.literal("[Releases]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
									.withClickEvent(new ClickEvent.OpenUrl(URI.create("https://github.com/" + REPO + "/releases"))))));
					return null;
				})
				.whenComplete((a, b) -> busy.set(false));
	}

	/**
	 * The Minecraft version this jar was built for (fabric.mod.json "sbrat:minecraft", e.g. "26.2"), or null for
	 * jars from before releases had one jar per Minecraft version.
	 */
	public static String targetMinecraft() {
		return FabricLoader.getInstance().getModContainer(SkyTools.MOD_ID)
				.map(m -> m.getMetadata().getCustomValue("sbrat:minecraft"))
				.filter(v -> v.getType() == net.fabricmc.loader.api.metadata.CustomValue.CvType.STRING)
				.map(v -> v.getAsString())
				.filter(v -> MC_VERSION.matcher(v).matches())
				.orElse(null);
	}

	/** The release file for this version and Minecraft version: "sbrat-0.17.0-mc26.2.jar" (or "sbrat-0.17.0.jar" if mc is null). */
	public static String jarName(String version, String mc) {
		return mc == null ? "sbrat-" + version + ".jar" : "sbrat-" + version + "-mc" + mc + ".jar";
	}

	/** {@link #plan(JsonObject, String, String, long, boolean)} for an old single-jar release. Public for the self-test. */
	public static Plan plan(JsonObject release, String currentVersion, long now, boolean ignoreVersionAndAge) {
		return plan(release, currentVersion, null, now, ignoreVersionAndAge);
	}

	/**
	 * Checks the release JSON and works out what to download: the jar for {@code mc}, the Minecraft version
	 * this copy of SB-Rat runs on, so a 26.2 install never picks up a 26.3 jar. Public for the self-test.
	 */
	public static Plan plan(JsonObject release, String currentVersion, String mc, long now, boolean ignoreVersionAndAge) {
		if (mc != null && !MC_VERSION.matcher(mc).matches()) throw new Refused("unexpected Minecraft version " + mc, false);
		if (bool(release, "draft") || bool(release, "prerelease")) throw new Refused("not a full release", false);
		String tag = str(release, "tag_name");
		if (tag == null || !tag.startsWith("v") || !VERSION.matcher(tag.substring(1)).matches()) {
			throw new Refused("unexpected tag " + tag, false);
		}
		String version = tag.substring(1);
		if (!ignoreVersionAndAge && !UpdateChecker.isNewer(version, currentVersion)) throw new Refused("not newer", false);

		long publishedAt;
		try {
			publishedAt = Instant.parse(str(release, "published_at")).toEpochMilli();
		} catch (RuntimeException e) {
			throw new Refused("no publish date", false);
		}
		if (!ignoreVersionAndAge && now - publishedAt < MIN_RELEASE_AGE_MS) {
			long hours = Math.max(1, (MIN_RELEASE_AGE_MS - (now - publishedAt) + 3_599_999) / 3_600_000);
			throw new Refused("in about " + hours + " hour" + (hours == 1 ? "" : "s"), true);
		}

		String jarName = jarName(version, mc);
		String base = "https://github.com/" + REPO + "/releases/download/" + tag + "/";
		URI jarUrl = URI.create(base + jarName);
		URI sumsUrl = URI.create(base + "SHA256SUMS.txt");
		JsonObject jarAsset = asset(release, jarName);
		JsonObject sumsAsset = asset(release, "SHA256SUMS.txt");
		if (sumsAsset == null) throw new Refused("release is missing its checksums", false);
		if (jarAsset == null) throw new Refused("release has no jar for Minecraft " + (mc == null ? "(unknown)" : mc), false, mc != null);
		if (!jarUrl.toString().equals(str(jarAsset, "browser_download_url"))
				|| !sumsUrl.toString().equals(str(sumsAsset, "browser_download_url"))) {
			throw new Refused("unexpected download location", false);
		}
		JsonElement size = jarAsset.get("size");
		if (size == null || !size.isJsonPrimitive() || size.getAsLong() <= 0 || size.getAsLong() > MAX_JAR_BYTES) {
			throw new Refused("unexpected jar size", false);
		}
		String digest = str(jarAsset, "digest");
		String githubDigest = digest != null && digest.startsWith("sha256:") ? digest.substring(7).toLowerCase(Locale.ROOT) : null;
		return new Plan(version, jarName, jarUrl, sumsUrl, githubDigest, publishedAt);
	}

	/** Downloads and checks the jar; completes with its bytes only if every check passes. Public for the self-test. */
	public static CompletableFuture<byte[]> verify(Plan plan) {
		return Http.downloadRelease(plan.sumsUrl(), MAX_SUMS_BYTES)
				.thenCompose(sums -> {
					String expected = expectedHash(new String(sums, StandardCharsets.UTF_8), plan.jarName());
					if (expected == null) throw new IllegalStateException("no checksum listed for " + plan.jarName());
					return Http.downloadRelease(plan.jarUrl(), MAX_JAR_BYTES).thenCompose(jar -> {
						String actual = sha256(jar);
						if (!actual.equals(expected)) throw new IllegalStateException("checksum mismatch");
						if (plan.githubDigest() != null && !actual.equals(plan.githubDigest())) {
							throw new IllegalStateException("GitHub digest mismatch");
						}
						checkJar(jar, plan.version());
						return attested(actual).thenApply(ok -> {
							if (!ok) throw new IllegalStateException("no GitHub build attestation for this file");
							return jar;
						});
					});
				});
	}

	/** Asks GitHub whether this repository's workflow attested (built) a file with this SHA-256. */
	private static CompletableFuture<Boolean> attested(String sha256) {
		URI uri = URI.create("https://api.github.com/repos/" + REPO + "/attestations/sha256:" + sha256);
		return Http.get(uri).thenApply(body -> attestedBy(JsonParser.parseString(body).getAsJsonObject(), sha256))
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Auto-update: could not check the build attestation: {}", e.toString());
					return false;
				});
	}

	/** The release workflow: the only one allowed to have built an auto-installed jar. */
	private static final String RELEASE_WORKFLOW = ".github/workflows/release.yml";

	/**
	 * True if the attestation listing vouches for this file. Where GitHub includes the signed provenance
	 * statement (it normally does), at least one must say the file was built by this repository's
	 * release workflow from a version tag, for exactly this SHA-256. Public for the self-test.
	 */
	public static boolean attestedBy(JsonObject listing, String sha256) {
		JsonArray list = listing.has("attestations") && listing.get("attestations").isJsonArray() ? listing.getAsJsonArray("attestations") : null;
		if (list == null || list.isEmpty()) return false;
		boolean sawStatement = false;
		for (JsonElement a : list) {
			JsonObject statement = statement(a);
			if (statement == null) continue;
			sawStatement = true;
			if (provenanceMatches(statement, sha256)) return true;
		}
		// Only if GitHub sent no statements at all do we rely on the listing itself (it is per repository).
		if (!sawStatement) SkyTools.LOGGER.warn("Auto-update: attestation listing had no provenance statements to check");
		return !sawStatement;
	}

	/** The in-toto statement inside one attestation's DSSE envelope, or null. */
	private static JsonObject statement(JsonElement attestation) {
		try {
			JsonObject env = attestation.getAsJsonObject().getAsJsonObject("bundle").getAsJsonObject("dsseEnvelope");
			byte[] payload = java.util.Base64.getDecoder().decode(env.get("payload").getAsString());
			return JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** Checks a SLSA provenance statement names this file and this repository's release workflow on a tag. Public for the self-test. */
	public static boolean provenanceMatches(JsonObject statement, String sha256) {
		try {
			boolean subject = false;
			for (JsonElement s : statement.getAsJsonArray("subject")) {
				JsonObject digest = s.getAsJsonObject().getAsJsonObject("digest");
				if (digest != null && sha256.equalsIgnoreCase(str(digest, "sha256"))) subject = true;
			}
			JsonObject workflow = statement.getAsJsonObject("predicate").getAsJsonObject("buildDefinition")
					.getAsJsonObject("externalParameters").getAsJsonObject("workflow");
			String repo = str(workflow, "repository");
			String path = str(workflow, "path");
			String ref = str(workflow, "ref");
			return subject && repo != null && repo.equalsIgnoreCase("https://github.com/" + REPO)
					&& RELEASE_WORKFLOW.equals(path) && ref != null && ref.startsWith("refs/tags/v");
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** The hash listed for {@code fileName} in a sha256sum-style file, or null. Public for the self-test. */
	public static String expectedHash(String sums, String fileName) {
		for (String line : sums.split("\\R")) {
			String[] parts = line.trim().split("\\s+\\*?", 2);
			if (parts.length == 2 && parts[1].trim().equals(fileName)) {
				String hex = parts[0].toLowerCase(Locale.ROOT);
				return HEX64.matcher(hex).matches() ? hex : null;
			}
		}
		return null;
	}

	/** Throws unless the bytes are a jar whose fabric.mod.json says id "sbrat" and this version. Public for the self-test. */
	public static void checkJar(byte[] jar, String version) {
		JsonObject meta = null;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			ZipEntry e;
			while ((e = zip.getNextEntry()) != null) {
				if (!e.getName().equals("fabric.mod.json")) continue;
				// Two copies could make us check one and Fabric load the other: refuse.
				if (meta != null) throw new IllegalStateException("jar has two fabric.mod.json files");
				byte[] json = zip.readNBytes(256 * 1024);
				meta = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
			}
		} catch (IOException | RuntimeException ex) {
			if (ex instanceof IllegalStateException ise) throw ise;
			throw new IllegalStateException("not a valid jar");
		}
		if (meta == null) throw new IllegalStateException("not a mod jar");
		if (!SkyTools.MOD_ID.equals(str(meta, "id"))) throw new IllegalStateException("not an SB-Rat jar");
		if (!version.equals(str(meta, "version"))) throw new IllegalStateException("jar version doesn't match the release");
	}

	/** Saves the verified jar as a pending update and arranges for it to be swapped in when the game closes. */
	private static void stage(Plan plan, byte[] jar) {
		Optional<Path> own = ownJar();
		if (own.isEmpty()) return;
		Path oldJar = own.get();
		Path dir = oldJar.getParent();
		Path finalJar = dir.resolve(plan.jarName());
		Path pending = dir.resolve(plan.jarName() + FinishUpdate.PENDING_SUFFIX);
		if (Files.exists(finalJar) || !FinishUpdate.safe(oldJar, pending, finalJar)) {
			SkyTools.LOGGER.warn("Auto-update: {} already exists or paths look wrong; not staging", finalJar);
			return;
		}
		try {
			Path tmp = dir.resolve(plan.jarName() + FinishUpdate.PENDING_SUFFIX + ".part");
			Files.write(tmp, jar);
			Files.move(tmp, pending, StandardCopyOption.REPLACE_EXISTING);
			queueSwap(oldJar, pending, finalJar);
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Auto-update: could not save the update: {}", e.toString());
			return;
		}
		staged = true;
		Notify.chatLater(Component.literal("SB-Rat " + plan.version() + " is ready to go. ").withStyle(ChatFormatting.GREEN)
				.append(Component.literal("It'll install itself when you close Minecraft.").withStyle(ChatFormatting.GRAY)));
	}

	/** Copies FinishUpdate.class out of our jar so it can run on its own after the game exits. Public for the self-test. */
	public static Path extractHelper() throws IOException {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve("sbrat").resolve("updater");
		Path cls = dir.resolve("com").resolve("sbrat").resolve("update").resolve("FinishUpdate.class");
		Files.createDirectories(cls.getParent());
		try (InputStream in = FinishUpdate.class.getResourceAsStream("FinishUpdate.class")) {
			if (in == null) throw new IOException("updater helper missing");
			Files.copy(in, cls, StandardCopyOption.REPLACE_EXISTING);
		}
		return dir;
	}

	/**
	 * Arranges for {@code pending} to replace {@code oldJar} as {@code finalJar} once the game closes. The
	 * pending file must already be saved and verified. Also used by {@link LibraryUpdater}.
	 */
	static synchronized void queueSwap(Path oldJar, Path pending, Path finalJar) throws IOException {
		if (helperDir == null) helperDir = extractHelper();
		boolean first = swaps.isEmpty();
		swaps.add(new Path[]{oldJar, pending, finalJar});
		if (first) Runtime.getRuntime().addShutdownHook(new Thread(AutoUpdater::finishOnExit, "SB-Rat updater"));
	}

	private static void finishOnExit() {
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		List<String> args = new java.util.ArrayList<>();
		for (Path[] s : swaps) {
			if (!windows && FinishUpdate.apply(s[0], s[1], s[2], 3)) continue; // other systems can swap right away
			args.add(s[0].toString());
			args.add(s[1].toString());
			args.add(s[2].toString());
		}
		if (args.isEmpty()) return;
		try {
			String java = ProcessHandle.current().info().command()
					.orElse(Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java").toString());
			List<String> cmd = new java.util.ArrayList<>(List.of(java, "-cp", helperDir.toString(), FinishUpdate.class.getName(),
					Long.toString(ProcessHandle.current().pid())));
			cmd.addAll(args);
			new ProcessBuilder(cmd)
					.redirectErrorStream(true)
					.redirectOutput(helperDir.resolve("last-update.log").toFile())
					.start();
		} catch (IOException | RuntimeException e) {
			// The pending file stays; next launch cleans it up and tries again.
		}
	}

	static String sha256(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static JsonObject asset(JsonObject release, String name) {
		if (!release.has("assets") || !release.get("assets").isJsonArray()) return null;
		JsonObject found = null;
		for (JsonElement e : release.getAsJsonArray("assets")) {
			if (!e.isJsonObject()) continue;
			if (name.equals(str(e.getAsJsonObject(), "name"))) {
				if (found != null) return null; // duplicate names: refuse
				found = e.getAsJsonObject();
			}
		}
		return found;
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	private static boolean bool(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}
}
