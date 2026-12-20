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
import com.sbrat.update.ReleaseNotes;
import com.sbrat.update.UpdateGuard;
import com.sbrat.update.UpdateState;
import com.sbrat.update.UpdateSwaps;
import com.sbrat.util.Retry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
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
 *   <li>the jar really is SB-Rat (fabric.mod.json id "sbrat") with the version the release claims;</li>
 *   <li>everything the new jar needs (Minecraft, Fabric Loader, Fabric API, Java...) is already installed in a
 *       version it accepts, so the update can't leave the game unable to start.</li>
 * </ol>
 * Downloads that fail for a passing reason (network, GitHub busy) are retried a few times. The verified jar is
 * saved next to the current one as "sbrat-X.jar.sbrat-update" (Fabric ignores it) and swapped in by
 * {@link FinishUpdate} after the game closes; the old jar is kept so {@link UpdateGuard} can go back to it if the
 * new version won't start (or the player asks). Players can turn auto-update off in settings.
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

	/** Download tries for each file before giving up for this session (only for errors that may pass). */
	private static final int DOWNLOAD_TRIES = 3;
	/** Changelog lines shown in chat when an update is ready. */
	private static final int NOTES_LINES = 4;

	/** Everything needed to fetch one release, after the release JSON has been checked. */
	public record Plan(String version, String jarName, URI jarUrl, URI sumsUrl, String githubDigest, long publishedAt,
			long size, List<String> notes) {
		public Plan(String version, String jarName, URI jarUrl, URI sumsUrl, String githubDigest, long publishedAt) {
			this(version, jarName, jarUrl, sumsUrl, githubDigest, publishedAt, 0, List.of());
		}
	}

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
	/** Versions already talked about this session, so the periodic re-check doesn't repeat itself. */
	private static final Set<String> toldWaiting = ConcurrentHashMap.newKeySet();
	/** Versions that failed a check this session (a bad file won't get better by downloading it again). */
	private static final Set<String> rejected = ConcurrentHashMap.newKeySet();
	/** Versions whose failure was already shown in chat. */
	private static final Map<String, Boolean> toldFailed = new ConcurrentHashMap<>();

	private AutoUpdater() {}

	/**
	 * At startup: remove half-finished downloads from an earlier session, of SB-Rat or of a library (they're
	 * re-downloaded and re-checked), but not a roll-back that was just set up before the game started.
	 */
	public static void init() {
		ownJar().ifPresent(jar -> {
			for (String glob : new String[]{"*" + FinishUpdate.PENDING_SUFFIX, "*" + FinishUpdate.PENDING_SUFFIX + ".part"}) {
				try (DirectoryStream<Path> ds = Files.newDirectoryStream(jar.getParent(), glob)) {
					for (Path p : ds) if (!UpdateSwaps.isQueued(p)) Files.deleteIfExists(p);
				} catch (IOException e) {
					SkyTools.LOGGER.debug("Could not clean old update files: {}", e.toString());
				}
			}
		});
		// A roll-back queued at start-up replaces this jar on exit: don't stage an update on top of it.
		if (UpdateSwaps.anyQueued()) staged = true;
	}

	/** Once in game: says if SB-Rat went back to an older version by itself because an update kept crashing. */
	public static void announceRollback() {
		UpdateState s = UpdateState.load(UpdateGuard.stateFile());
		if (s.rolledBackFrom.isEmpty()) return;
		String running = UpdateChecker.currentVersion();
		if (running.equals(s.rolledBackFrom)) {
			// Still running the bad version: the swap happens when the game closes.
			Notify.chat(Component.literal("SB-Rat " + running + " didn't start properly a few times, so SB-Rat "
					+ s.fromVersion + " will be put back when you close Minecraft.").withStyle(ChatFormatting.GOLD));
			return;
		}
		Notify.chat(Component.literal("SB-Rat " + s.rolledBackFrom + " kept crashing, so you're back on " + running
				+ ". It won't install " + s.rolledBackFrom + " by itself again. ").withStyle(ChatFormatting.GOLD)
				.append(link("[Report it]", "https://github.com/" + REPO + "/issues")));
		s.rolledBackFrom = "";
		try {
			s.save(UpdateGuard.stateFile());
		} catch (IOException e) {
			SkyTools.LOGGER.debug("Could not save update state: {}", e.toString());
		}
	}

	/** Tools → "Undo last update": puts the previous version back when the game closes. */
	public static void undoLastUpdate() {
		UpdateState s = UpdateState.load(UpdateGuard.stateFile());
		String running = UpdateChecker.currentVersion();
		String problem = UpdateGuard.rollBack(s, running);
		if (problem != null) {
			Notify.chat(Component.literal("Can't go back: " + problem + ". You can download any version here: ").withStyle(ChatFormatting.RED)
					.append(link("[Releases]", "https://github.com/" + REPO + "/releases")));
			return;
		}
		staged = true;
		Notify.chat(Component.literal("SB-Rat " + s.fromVersion + " will be put back when you close Minecraft. ").withStyle(ChatFormatting.GREEN)
				.append(Component.literal("SB-Rat won't install " + running + " by itself again.").withStyle(ChatFormatting.GRAY)));
	}

	/** Auto-update only works when SB-Rat runs from a jar in a mods folder (not in a dev environment). */
	public static boolean supported() {
		return ownJar().isPresent();
	}

	static Optional<Path> ownJar() {
		return UpdateSwaps.ownJar();
	}

	/** Called by {@link UpdateChecker} when GitHub reports a newer release (at start-up and every few hours). */
	public static void consider(JsonObject release, String currentVersion) {
		if (!SkyToolsConfig.get().misc.autoUpdate || staged || !supported() || !busy.compareAndSet(false, true)) return;
		Plan plan;
		try {
			plan = plan(release, currentVersion, targetMinecraft(), System.currentTimeMillis(), false);
		} catch (Refused r) {
			busy.set(false);
			String key = str(release, "tag_name") + "|" + (r.tooNew ? "wait" : r.noJarForMinecraft ? "mc" : "other");
			if (!toldWaiting.add(key)) return; // already said this session
			if (r.tooNew) {
				Notify.chatLater(Component.literal("SB-Rat will install it for you " + r.getMessage() + ".").withStyle(ChatFormatting.GRAY));
			} else if (r.noJarForMinecraft) {
				Notify.chatLater(Component.literal("This SB-Rat update isn't built for Minecraft " + targetMinecraft()
								+ ", so it can't install itself. Update Minecraft to keep getting SB-Rat updates. ").withStyle(ChatFormatting.GOLD)
						.append(link("[Releases]", "https://github.com/" + REPO + "/releases")));
			} else {
				SkyTools.LOGGER.warn("Auto-update skipped: {}", r.getMessage());
			}
			return;
		}
		if (rejected.contains(plan.version()) || plan.version().equals(UpdateState.load(UpdateGuard.stateFile()).skipVersion)) {
			busy.set(false);
			if (toldWaiting.add(plan.version() + "|skip")) {
				SkyTools.LOGGER.info("Auto-update: not installing {} (rolled back or failed a check earlier)", plan.version());
			}
			return;
		}
		Notify.chatLater(Component.literal("Downloading SB-Rat " + plan.version()
				+ (plan.size() > 0 ? " (" + megabytes(plan.size()) + ")" : "") + " and checking it's the real thing...").withStyle(ChatFormatting.GRAY));
		verify(plan, progressBar(plan))
				.thenAccept(jar -> stage(plan, jar))
				.exceptionally(e -> {
					Throwable cause = Retry.unwrap(e);
					SkyTools.LOGGER.warn("Auto-update of {} failed: {}", plan.version(), cause.toString());
					// A file that fails a check is refused for the rest of the session; a network problem is tried
					// again at the next check.
					boolean passing = isPassingError(cause);
					if (!passing) rejected.add(plan.version());
					if (toldFailed.putIfAbsent(plan.version(), Boolean.TRUE) == null) {
						Notify.chatLater(Component.literal("Couldn't install the update this time (" + friendly(cause)
										+ "), so nothing was changed. " + (passing ? "SB-Rat will try again later, or you" : "You")
										+ " can grab it yourself here: ").withStyle(ChatFormatting.RED)
								.append(link("[Releases]", "https://github.com/" + REPO + "/releases")));
					}
					return null;
				})
				.whenComplete((a, b) -> busy.set(false));
	}

	/** Shows download progress above the hotbar, about every 10%. */
	private static java.util.function.LongConsumer progressBar(Plan plan) {
		if (plan.size() <= 0) return null;
		AtomicInteger lastTenth = new AtomicInteger(-1);
		return bytes -> {
			int tenth = (int) Math.min(10, bytes * 10 / plan.size());
			if (tenth == lastTenth.getAndSet(tenth)) return;
			int filled = tenth * 2;
			Component bar = Component.literal("SB-Rat " + plan.version() + " ").withStyle(ChatFormatting.AQUA)
					.append(Component.literal("|".repeat(filled)).withStyle(ChatFormatting.GREEN))
					.append(Component.literal("|".repeat(20 - filled)).withStyle(ChatFormatting.DARK_GRAY))
					.append(Component.literal(" " + (tenth * 10) + "%").withStyle(ChatFormatting.GRAY));
			net.minecraft.client.Minecraft.getInstance().execute(() -> Notify.actionBar(bar));
		};
	}

	/** True for errors that may go away by trying again later: network trouble, GitHub busy or rate limiting. */
	static boolean isPassingError(Throwable t) {
		Throwable c = Retry.unwrap(t);
		if (c instanceof IOException) return true;
		if (c instanceof Http.HttpError h) return h.status == 429 || h.status == 403 || h.status >= 500;
		return c instanceof AttestationUnavailable;
	}

	/** A short reason for chat. */
	private static String friendly(Throwable t) {
		if (t instanceof java.net.http.HttpTimeoutException) return "GitHub took too long to answer";
		if (t instanceof IOException) return "couldn't reach GitHub";
		if (t instanceof Http.HttpError h) return h.status == 429 || h.status == 403 ? "GitHub is rate limiting, try later" : "GitHub said " + h.status;
		String m = t.getMessage();
		return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
	}

	private static String megabytes(long bytes) {
		return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
	}

	private static MutableComponent link(String text, String url) {
		return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.OpenUrl(URI.create(url))));
	}

	/**
	 * Which Minecraft version's jar to download: the supported version (fabric.mod.json "sbrat:minecraft", e.g.
	 * "26.2,26.3") that the game is running right now, so a 26.2 install never picks up a jar that won't load on
	 * 26.2. Null for jars from before releases had one jar per Minecraft version.
	 */
	public static String targetMinecraft() {
		String supported = FabricLoader.getInstance().getModContainer(SkyTools.MOD_ID)
				.map(m -> m.getMetadata().getCustomValue("sbrat:minecraft"))
				.filter(v -> v.getType() == net.fabricmc.loader.api.metadata.CustomValue.CvType.STRING)
				.map(v -> v.getAsString())
				.orElse(null);
		String running = FabricLoader.getInstance().getModContainer("minecraft")
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
		return com.sbrat.update.UpdateGuard.pickMinecraft(supported, running);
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
		if (tag != null && tag.startsWith("V") && VERSION.matcher(tag.substring(1)).matches()) {
			// The release workflow only builds lowercase "v" tags, so this release has no verified jars.
			throw new Refused("tag " + tag + " should start with a lowercase v", false);
		}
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
		List<String> notes = ReleaseNotes.summary(str(release, "body"), NOTES_LINES, 90);
		return new Plan(version, jarName, jarUrl, sumsUrl, githubDigest, publishedAt, size.getAsLong(), notes);
	}

	/** Downloads and checks the jar; completes with its bytes only if every check passes. Public for the self-test. */
	public static CompletableFuture<byte[]> verify(Plan plan) {
		return verify(plan, null);
	}

	/** {@link #verify(Plan)}, reporting the jar download's progress in bytes to {@code progress} (may be null). */
	public static CompletableFuture<byte[]> verify(Plan plan, java.util.function.LongConsumer progress) {
		return retried(() -> Http.downloadRelease(plan.sumsUrl(), MAX_SUMS_BYTES))
				.thenCompose(sums -> {
					String expected = expectedHash(new String(sums, StandardCharsets.UTF_8), plan.jarName());
					if (expected == null) throw new IllegalStateException("no checksum listed for " + plan.jarName());
					return retried(() -> progress == null ? Http.downloadRelease(plan.jarUrl(), MAX_JAR_BYTES)
							: Http.downloadRelease(plan.jarUrl(), MAX_JAR_BYTES, progress)).thenCompose(jar -> {
						String actual = sha256(jar);
						if (!actual.equals(expected)) throw new IllegalStateException("checksum mismatch");
						if (plan.githubDigest() != null && !actual.equals(plan.githubDigest())) {
							throw new IllegalStateException("GitHub digest mismatch");
						}
						JsonObject meta = checkJar(jar, plan.version());
						String missing = unmetDependency(meta);
						if (missing != null) throw new IllegalStateException("it needs " + missing);
						return attested(actual).thenApply(ok -> {
							if (!ok) throw new IllegalStateException("no GitHub build attestation for this file");
							return jar;
						});
					});
				});
	}

	private static <T> CompletableFuture<T> retried(java.util.function.Supplier<CompletableFuture<T>> step) {
		return Retry.withBackoff(step, DOWNLOAD_TRIES, 2_000, AutoUpdater::isPassingError);
	}

	/** GitHub couldn't be asked about the attestation (network/rate limit): try again later rather than refuse for good. */
	static final class AttestationUnavailable extends RuntimeException {
		AttestationUnavailable(Throwable cause) {
			super("couldn't check GitHub's build record", cause);
		}
	}

	/**
	 * Asks GitHub whether this repository's workflow attested (built) a file with this SHA-256. Completes false
	 * if it didn't; fails with {@link AttestationUnavailable} if GitHub couldn't be asked.
	 */
	private static CompletableFuture<Boolean> attested(String sha256) {
		URI uri = URI.create("https://api.github.com/repos/" + REPO + "/attestations/sha256:" + sha256);
		return retried(() -> Http.get(uri)).handle((body, e) -> {
			if (e != null) {
				Throwable c = Retry.unwrap(e);
				SkyTools.LOGGER.warn("Auto-update: could not check the build attestation: {}", c.toString());
				// 404 = GitHub has no attestation for this file: a real "no".
				if (c instanceof Http.HttpError h && h.status == 404) return false;
				if (isPassingError(c)) throw new AttestationUnavailable(c);
				return false;
			}
			return attestedBy(JsonParser.parseString(body).getAsJsonObject(), sha256);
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

	/**
	 * Throws unless the bytes are a jar whose fabric.mod.json says id "sbrat" and this version; returns that
	 * fabric.mod.json. Public for the self-test.
	 */
	public static JsonObject checkJar(byte[] jar, String version) {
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
		return meta;
	}

	/**
	 * Checks the new jar's "depends" against what's installed now. Returns null if everything it needs is
	 * there in a version it accepts, else what's missing, e.g. "Fabric Loader >=0.21.0 (you have 0.20.1)".
	 * Public for the self-test.
	 */
	public static String unmetDependency(JsonObject meta) {
		JsonElement deps = meta.get("depends");
		if (deps == null || !deps.isJsonObject()) return null;
		for (Map.Entry<String, JsonElement> e : deps.getAsJsonObject().entrySet()) {
			String id = e.getKey();
			List<String> wanted = new ArrayList<>();
			if (e.getValue().isJsonPrimitive()) wanted.add(e.getValue().getAsString());
			else if (e.getValue().isJsonArray()) for (JsonElement w : e.getValue().getAsJsonArray()) if (w.isJsonPrimitive()) wanted.add(w.getAsString());
			if (wanted.isEmpty()) continue;
			Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(id);
			if (mod.isEmpty()) return displayName(id, null) + " (not installed)";
			Version have = mod.get().getMetadata().getVersion();
			boolean ok = false;
			for (String w : wanted) {
				try {
					if (VersionPredicate.parse(w).test(have)) ok = true;
				} catch (VersionParsingException ex) {
					return displayName(id, mod.get()) + " " + w + " (can't read that requirement)";
				}
			}
			if (!ok) return displayName(id, mod.get()) + " " + String.join(" or ", wanted) + " (you have " + have.getFriendlyString() + ")";
		}
		return null;
	}

	private static String displayName(String id, ModContainer mod) {
		return switch (id) {
			case "minecraft" -> "Minecraft";
			case "fabricloader" -> "Fabric Loader";
			case "fabric-api" -> "Fabric API";
			case "java" -> "Java";
			default -> mod != null ? mod.getMetadata().getName() : id;
		};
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
			// Remember what's being replaced, so a bad update can be undone (see UpdateGuard).
			UpdateState state = UpdateState.load(UpdateGuard.stateFile());
			state.fromVersion = UpdateChecker.currentVersion();
			state.fromJar = oldJar.getFileName().toString();
			state.toVersion = plan.version();
			state.launches = 0;
			state.confirmed = false;
			state.rolledBackFrom = "";
			state.save(UpdateGuard.stateFile());
			UpdateSwaps.queue(oldJar, pending, finalJar, UpdateSwaps.backupDir());
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Auto-update: could not save the update: {}", e.toString());
			return;
		}
		staged = true;
		String notesUrl = "https://github.com/" + REPO + "/releases/tag/v" + plan.version();
		MutableComponent ready = Component.literal("SB-Rat " + plan.version() + " is ready to go. ").withStyle(ChatFormatting.GREEN)
				.append(Component.literal("It'll install itself when you close Minecraft.").withStyle(ChatFormatting.GRAY));
		if (!plan.notes().isEmpty()) {
			ready.append(Component.literal("\nWhat's new:").withStyle(ChatFormatting.YELLOW));
			for (String line : plan.notes()) ready.append(Component.literal("\n  • " + line).withStyle(ChatFormatting.GRAY));
			ready.append(Component.literal("\n"));
		} else {
			ready.append(Component.literal(" "));
		}
		ready.append(Component.literal("[Full changelog]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.OpenUrl(URI.create(notesUrl)))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("Open the release page")))));
		Notify.chatLater(ready);
		net.minecraft.client.Minecraft.getInstance().execute(() -> Notify.actionBar(
				Component.literal("SB-Rat " + plan.version() + " downloaded ✔").withStyle(ChatFormatting.GREEN)));
	}

	/** Copies FinishUpdate.class out of our jar so it can run on its own after the game exits. Public for the self-test. */
	public static Path extractHelper() throws IOException {
		return UpdateSwaps.extractHelper();
	}

	/**
	 * Arranges for {@code pending} to replace {@code oldJar} as {@code finalJar} once the game closes. The
	 * pending file must already be saved and verified. Used by {@link LibraryUpdater}.
	 */
	static void queueSwap(Path oldJar, Path pending, Path finalJar) throws IOException {
		UpdateSwaps.queue(oldJar, pending, finalJar, null);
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
