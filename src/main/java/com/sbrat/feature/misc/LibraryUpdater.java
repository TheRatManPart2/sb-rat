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
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Keeps the libraries SB-Rat needs up to date: Fabric API, and the two mods bundled inside SB-Rat's jar
 * (Fabric Language Kotlin and Catharsis). Each is looked up on Modrinth for the Minecraft version the
 * player is actually running, so a 26.2 game only ever gets 26.2 builds and a 26.3 game 26.3 builds.
 *
 * <p>A library update is only installed if ALL of these hold:
 * <ol>
 *   <li>Modrinth lists it for this exact Minecraft version and for Fabric, it's a full release (or a beta,
 *       if the installed copy is already a beta, as Catharsis is), and it's newer than the loaded copy;</li>
 *   <li>it has been public for at least {@link AutoUpdater#MIN_RELEASE_AGE_MS} (12 h);</li>
 *   <li>the jar is downloaded over HTTPS from cdn.modrinth.com only (every redirect checked), and is under 32 MB;</li>
 *   <li>its SHA-512 matches the hash Modrinth publishes for that file;</li>
 *   <li>the jar's fabric.mod.json has the expected mod id, a newer version, and its requirements
 *       (Minecraft, Fabric Loader, Java and other mods) are met by this game, counting the other library
 *       updates being installed alongside it.</li>
 * </ol>
 * Where the library sits in the mods folder (Fabric API, usually), the new jar replaces it when the game closes,
 * using the same swap as SB-Rat's own update. Where it's bundled inside SB-Rat, the new jar is added to the mods
 * folder and Fabric picks the newer copy on the next start. Anything else (installed by a launcher outside the
 * mods folder, or already present twice) is left alone. Players can turn this off in settings.
 */
public final class LibraryUpdater {
	/** One library: its Fabric mod id, its Modrinth project slug, and the name shown in chat. */
	public record Library(String modId, String slug, String name) {}

	public static final List<Library> LIBRARIES = List.of(
			new Library("fabric-api", "fabric-api", "Fabric API"),
			new Library("fabric-language-kotlin", "fabric-language-kotlin", "Fabric Language Kotlin"),
			new Library("catharsis", "catharsis", "Catharsis"));

	private static final int MAX_JAR_BYTES = 32 * 1024 * 1024;
	private static final Pattern FILE_NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\\.jar$");
	private static final Pattern HEX128 = Pattern.compile("^[0-9a-f]{128}$");

	/** A Modrinth file picked for download, after the version listing has been checked. */
	public record Candidate(Library library, String versionNumber, Version version, String fileName, URI url,
							String sha512, long size) {}

	/** What a downloaded jar says about itself. */
	public record JarInfo(String id, Version version, Map<String, List<String>> depends, Set<String> nestedIds) {}

	private record Verified(Candidate candidate, byte[] jar, JarInfo info) {}

	private static final AtomicBoolean busy = new AtomicBoolean();
	private static final Set<String> staged = java.util.concurrent.ConcurrentHashMap.newKeySet();

	private LibraryUpdater() {}

	/** Once per session (and from the manual update check): look for, verify and stage library updates. */
	public static void check(boolean announce) {
		try {
			start(announce);
		} catch (RuntimeException e) {
			// Runs from the tick loop: never let a surprise here take the game down.
			busy.set(false);
			SkyTools.LOGGER.warn("Library update check failed: {}", e.toString());
		}
	}

	private static void start(boolean announce) {
		if (!SkyToolsConfig.get().misc.autoUpdateLibraries || !AutoUpdater.supported()) {
			if (announce && !SkyToolsConfig.get().misc.autoUpdateLibraries) {
				Notify.chatLater(Component.literal("Library updates are off, so Fabric API and friends weren't checked. You can turn them back on in Settings › Misc.").withStyle(ChatFormatting.GRAY));
			}
			return;
		}
		if (!busy.compareAndSet(false, true)) return;
		String mc = minecraftVersion();
		long now = System.currentTimeMillis();
		List<CompletableFuture<Optional<Verified>>> work = new ArrayList<>();
		AtomicBoolean failed = new AtomicBoolean();
		for (Library lib : LIBRARIES) {
			if (staged.contains(lib.modId())) continue;
			Optional<ModContainer> loaded = FabricLoader.getInstance().getModContainer(lib.modId());
			if (loaded.isEmpty()) continue;
			Version current = loaded.get().getMetadata().getVersion();
			work.add(Http.get(versionsUri(lib, mc))
					.thenCompose(body -> {
						Candidate c = pick(lib, JsonParser.parseString(body).getAsJsonArray(), current, mc, now);
						if (c == null) return CompletableFuture.completedFuture(Optional.<Verified>empty());
						return verify(c, current).thenApply(v -> Optional.of(v));
					})
					.exceptionally(e -> {
						Throwable cause = e.getCause() != null ? e.getCause() : e;
						failed.set(true);
						SkyTools.LOGGER.warn("Library update check for {} failed: {}", lib.name(), cause.toString());
						return Optional.empty();
					}));
		}
		CompletableFuture.allOf(work.toArray(CompletableFuture[]::new))
				.thenRun(() -> {
					List<Verified> found = new ArrayList<>();
					for (var f : work) f.join().ifPresent(found::add);
					List<Verified> ok = compatible(found);
					List<String> installed = new ArrayList<>();
					for (Verified v : ok) {
						if (stage(v)) installed.add(v.candidate().library().name() + " " + v.info().version().getFriendlyString());
					}
					if (!installed.isEmpty()) {
						Notify.chatLater(Component.literal("Downloaded and checked some library updates: ").withStyle(ChatFormatting.GREEN)
								.append(Component.literal(String.join(", ", installed) + ". ").withStyle(ChatFormatting.WHITE))
								.append(Component.literal("They kick in next time you start Minecraft.").withStyle(ChatFormatting.GRAY)));
					} else if (announce && failed.get()) {
						Notify.chatLater(Component.literal("Couldn't check all of SB-Rat's libraries just now. Try again in a bit.").withStyle(ChatFormatting.GRAY));
					} else if (announce && !found.isEmpty()) {
						List<String> newer = found.stream().map(v -> v.candidate().library().name() + " " + v.info().version().getFriendlyString()).toList();
						Notify.chatLater(Component.literal("There's a newer " + String.join(" and ", newer) + ", but SB-Rat can't install it for you here.").withStyle(ChatFormatting.GRAY));
					} else if (announce && !staged.isEmpty()) {
						Notify.chatLater(Component.literal("Library updates are already downloaded. They kick in next time you start Minecraft.").withStyle(ChatFormatting.GRAY));
					} else if (announce) {
						Notify.chatLater(Component.literal("Fabric API and SB-Rat's libraries are all up to date for Minecraft " + mc + ".")
								.withStyle(ChatFormatting.GREEN));
					}
				})
				.whenComplete((a, b) -> busy.set(false));
	}

	/** The Minecraft version this game runs, as Modrinth spells it (e.g. "26.2"). */
	public static String minecraftVersion() {
		return FabricLoader.getInstance().getModContainer("minecraft")
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
	}

	static URI versionsUri(Library lib, String mc) {
		String loaders = URLEncoder.encode("[\"fabric\"]", StandardCharsets.UTF_8);
		String games = URLEncoder.encode("[\"" + mc + "\"]", StandardCharsets.UTF_8);
		return URI.create("https://api.modrinth.com/v2/project/" + lib.slug() + "/version?loaders=" + loaders + "&game_versions=" + games);
	}

	/**
	 * Picks the newest acceptable version from a Modrinth version listing, or null if none is newer than
	 * {@code current}. Public for the self-test.
	 */
	public static Candidate pick(Library lib, JsonArray versions, Version current, String mc, long now) {
		boolean allowBeta = current instanceof SemanticVersion sv && sv.getPrereleaseKey().isPresent();
		Candidate best = null;
		for (JsonElement el : versions) {
			if (!el.isJsonObject()) continue;
			JsonObject v = el.getAsJsonObject();
			String type = str(v, "version_type");
			if (!"release".equals(type) && !(allowBeta && "beta".equals(type))) continue;
			String status = str(v, "status");
			if (status != null && !status.equals("listed")) continue;
			if (!contains(v, "game_versions", mc) || !contains(v, "loaders", "fabric")) continue;
			long published;
			try {
				published = Instant.parse(str(v, "date_published")).toEpochMilli();
			} catch (RuntimeException e) {
				continue;
			}
			if (now - published < AutoUpdater.MIN_RELEASE_AGE_MS) continue;
			String number = str(v, "version_number");
			Version parsed;
			try {
				parsed = Version.parse(number);
			} catch (VersionParsingException | RuntimeException e) {
				continue;
			}
			if (parsed.compareTo(current) <= 0 || (best != null && parsed.compareTo(best.version()) <= 0)) continue;
			JsonObject file = primaryFile(v);
			if (file == null) continue;
			String name = str(file, "filename");
			URI url;
			try {
				url = URI.create(str(file, "url"));
			} catch (RuntimeException e) {
				continue;
			}
			JsonObject hashes = file.has("hashes") && file.get("hashes").isJsonObject() ? file.getAsJsonObject("hashes") : null;
			String sha512 = hashes == null ? null : str(hashes, "sha512");
			JsonElement size = file.get("size");
			if (name == null || !FILE_NAME.matcher(name).matches() || name.startsWith("sbrat-")
					|| !Http.isModrinthFileHost(url) || sha512 == null || !HEX128.matcher(sha512.toLowerCase(Locale.ROOT)).matches()
					|| size == null || !size.isJsonPrimitive() || size.getAsLong() <= 0 || size.getAsLong() > MAX_JAR_BYTES) {
				continue;
			}
			best = new Candidate(lib, number, parsed, name, url, sha512.toLowerCase(Locale.ROOT), size.getAsLong());
		}
		return best;
	}

	/** Downloads the file and checks its hash and identity; completes only if every check passes. */
	private static CompletableFuture<Verified> verify(Candidate c, Version current) {
		return Http.downloadModrinthFile(c.url(), MAX_JAR_BYTES).thenApply(jar -> {
			if (jar.length != c.size()) throw new IllegalStateException(c.library().name() + ": size mismatch");
			if (!sha512(jar).equals(c.sha512())) throw new IllegalStateException(c.library().name() + ": checksum mismatch");
			JarInfo info = readJar(jar);
			if (!c.library().modId().equals(info.id())) throw new IllegalStateException(c.library().name() + ": wrong mod id " + info.id());
			if (info.version().compareTo(current) <= 0) throw new IllegalStateException(c.library().name() + ": not newer");
			return new Verified(c, jar, info);
		});
	}

	/** Reads id, version, requirements and nested mod ids from a mod jar's fabric.mod.json. Public for the self-test. */
	public static JarInfo readJar(byte[] jar) {
		JsonObject meta = modJson(jar);
		if (meta == null) throw new IllegalStateException("not a mod jar");
		String id = str(meta, "id");
		Version version;
		try {
			version = Version.parse(str(meta, "version"));
		} catch (VersionParsingException | RuntimeException e) {
			throw new IllegalStateException("jar has no valid version");
		}
		Map<String, List<String>> depends = new LinkedHashMap<>();
		if (meta.has("depends") && meta.get("depends").isJsonObject()) {
			for (var e : meta.getAsJsonObject("depends").entrySet()) {
				List<String> ranges = new ArrayList<>();
				if (e.getValue().isJsonArray()) {
					for (JsonElement r : e.getValue().getAsJsonArray()) if (r.isJsonPrimitive()) ranges.add(r.getAsString());
				} else if (e.getValue().isJsonPrimitive()) {
					ranges.add(e.getValue().getAsString());
				}
				depends.put(e.getKey(), ranges);
			}
		}
		Set<String> nested = new HashSet<>();
		if (meta.has("jars") && meta.get("jars").isJsonArray()) {
			Set<String> files = new HashSet<>();
			for (JsonElement j : meta.getAsJsonArray("jars")) {
				if (j.isJsonObject() && str(j.getAsJsonObject(), "file") != null) files.add(str(j.getAsJsonObject(), "file"));
			}
			try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
				ZipEntry e;
				while ((e = zip.getNextEntry()) != null) {
					if (!files.contains(e.getName())) continue;
					JsonObject inner = modJson(zip.readNBytes(MAX_JAR_BYTES));
					if (inner == null) continue;
					if (str(inner, "id") != null) nested.add(str(inner, "id"));
					if (inner.has("provides") && inner.get("provides").isJsonArray()) {
						for (JsonElement p : inner.getAsJsonArray("provides")) if (p.isJsonPrimitive()) nested.add(p.getAsString());
					}
				}
			} catch (IOException ignored) {
				// nested jars are only used to skip requirement checks; unreadable ones just aren't counted
			}
		}
		return new JarInfo(id, version, depends, nested);
	}

	/**
	 * True if every requirement in {@code info} is met, looking each mod up with {@code active} (the version
	 * that will be loaded next start), except mods the jar brings along itself. Public for the self-test.
	 */
	public static boolean requirementsMet(JarInfo info, java.util.function.Function<String, Optional<Version>> active) {
		for (var dep : info.depends().entrySet()) {
			if (info.nestedIds().contains(dep.getKey())) continue;
			Optional<Version> have = active.apply(dep.getKey());
			if (have.isEmpty()) return false;
			if (dep.getValue().isEmpty()) continue;
			boolean any = false;
			for (String range : dep.getValue()) {
				try {
					if (VersionPredicate.parse(range).test(have.get())) {
						any = true;
						break;
					}
				} catch (VersionParsingException e) {
					// unreadable range: doesn't count as met
				}
			}
			if (!any) return false;
		}
		return true;
	}

	/** Drops updates whose requirements aren't met, counting the other updates that stay, until nothing changes. */
	private static List<Verified> compatible(List<Verified> found) {
		List<Verified> keep = new ArrayList<>(found);
		boolean changed = true;
		while (changed) {
			changed = false;
			Map<String, Version> next = new HashMap<>();
			for (Verified v : keep) next.put(v.info().id(), v.info().version());
			for (Verified v : List.copyOf(keep)) {
				boolean ok = requirementsMet(v.info(), id -> next.containsKey(id) ? Optional.of(next.get(id))
						: FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getVersion()));
				if (!ok) {
					SkyTools.LOGGER.warn("Library update {} {} skipped: its requirements aren't met by this game",
							v.candidate().library().name(), v.info().version().getFriendlyString());
					keep.remove(v);
					changed = true;
				}
			}
		}
		return keep;
	}

	/** Saves a verified library where Fabric will pick it up next start. True if something was staged. */
	private static boolean stage(Verified v) {
		Library lib = v.candidate().library();
		Optional<Path> own = AutoUpdater.ownJar();
		Optional<ModContainer> loaded = FabricLoader.getInstance().getModContainer(lib.modId());
		if (own.isEmpty() || loaded.isEmpty()) return false;
		Path mods = own.get().getParent();
		Path finalJar = mods.resolve(v.candidate().fileName());
		if (Files.exists(finalJar)) {
			SkyTools.LOGGER.warn("Library update: {} already exists; not staging", finalJar);
			return false;
		}
		ModOrigin origin = loaded.get().getOrigin();
		try {
			if (origin.getKind() == ModOrigin.Kind.PATH) {
				// Installed as its own jar: replace it when the game closes, but only inside this mods folder.
				List<Path> paths = origin.getPaths();
				if (paths.size() != 1) return false;
				Path oldJar = paths.get(0).toAbsolutePath();
				Path pending = mods.resolve(v.candidate().fileName() + FinishUpdate.PENDING_SUFFIX);
				if (!Files.isRegularFile(oldJar) || !mods.equals(oldJar.getParent()) || !FinishUpdate.safeLibrary(oldJar, pending, finalJar)) {
					SkyTools.LOGGER.warn("Library update: {} isn't a plain jar in the mods folder; not touching it", oldJar);
					return false;
				}
				write(pending, v.jar());
				AutoUpdater.queueSwap(oldJar, pending, finalJar);
			} else if (origin.getKind() == ModOrigin.Kind.NESTED) {
				// Bundled inside another jar (SB-Rat): add the newer copy; Fabric loads the newest one.
				if (!topLevelJarsWithId(mods, lib.modId()).isEmpty()) {
					SkyTools.LOGGER.warn("Library update: another {} jar is already in the mods folder; not adding one", lib.modId());
					return false;
				}
				write(finalJar, v.jar());
			} else {
				return false;
			}
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Library update: could not save {}: {}", lib.name(), e.toString());
			return false;
		}
		staged.add(lib.modId());
		return true;
	}

	private static void write(Path target, byte[] data) throws IOException {
		Path tmp = target.resolveSibling(target.getFileName() + (target.toString().endsWith(FinishUpdate.PENDING_SUFFIX) ? "" : FinishUpdate.PENDING_SUFFIX) + ".part");
		Files.write(tmp, data);
		Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Jars directly in the mods folder whose fabric.mod.json has this id. */
	private static List<Path> topLevelJarsWithId(Path mods, String modId) throws IOException {
		List<Path> out = new ArrayList<>();
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(mods, "*.jar")) {
			for (Path p : ds) {
				try (ZipFile zip = new ZipFile(p.toFile())) {
					ZipEntry e = zip.getEntry("fabric.mod.json");
					if (e == null) continue;
					try (var in = zip.getInputStream(e)) {
						JsonObject meta = JsonParser.parseString(new String(in.readNBytes(256 * 1024), StandardCharsets.UTF_8)).getAsJsonObject();
						if (modId.equals(str(meta, "id"))) out.add(p);
					}
				} catch (IOException | RuntimeException ignored) {
					// not a readable mod jar
				}
			}
		}
		return out;
	}

	private static JsonObject modJson(byte[] jar) {
		JsonObject meta = null;
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			ZipEntry e;
			while ((e = zip.getNextEntry()) != null) {
				if (!e.getName().equals("fabric.mod.json")) continue;
				if (meta != null) return null; // two copies: we might check one while Fabric loads the other
				meta = JsonParser.parseString(new String(zip.readNBytes(256 * 1024), StandardCharsets.UTF_8)).getAsJsonObject();
			}
		} catch (IOException | RuntimeException ignored) {
			return null;
		}
		return meta;
	}

	private static JsonObject primaryFile(JsonObject version) {
		if (!version.has("files") || !version.get("files").isJsonArray()) return null;
		JsonArray files = version.getAsJsonArray("files");
		JsonObject primary = null;
		for (JsonElement f : files) {
			if (!f.isJsonObject()) continue;
			JsonElement p = f.getAsJsonObject().get("primary");
			if (p != null && p.isJsonPrimitive() && p.getAsBoolean()) {
				if (primary != null) return null; // two primaries: refuse
				primary = f.getAsJsonObject();
			}
		}
		if (primary == null && files.size() == 1 && files.get(0).isJsonObject()) primary = files.get(0).getAsJsonObject();
		return primary;
	}

	private static boolean contains(JsonObject o, String key, String value) {
		if (!o.has(key) || !o.get(key).isJsonArray()) return false;
		for (JsonElement e : o.getAsJsonArray(key)) if (e.isJsonPrimitive() && value.equals(e.getAsString())) return true;
		return false;
	}

	static String sha512(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}
}
